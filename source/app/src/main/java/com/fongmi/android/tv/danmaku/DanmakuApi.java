package com.fongmi.android.tv.danmaku;

import android.text.TextUtils;

import com.fongmi.android.tv.api.config.VodConfig;
import com.fongmi.android.tv.bean.Danmaku;
import com.fongmi.android.tv.setting.DanmakuSetting;
import com.github.catvod.net.OkHttp;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * 弹幕来源查询（内置自动策略，界面不再提供类型选择）：
 *  - 优先用搜索接口（GET/POST，返回 [{name,url}]，用户可在设置里填）
 *  - 拿不到结果时自动回落弹弹Play v2（/api/v2/search/episodes + /api/v2/comment）
 */
public final class DanmakuApi {

    private static final MediaType JSON = MediaType.parse("application/json; charset=utf-8");
    private static final MediaType FORM = MediaType.parse("application/x-www-form-urlencoded");

    private DanmakuApi() {
    }

    /**
     * 搜索弹幕来源：
     *  - 自动采集开（DanmakuSetting.isAuto()）：先按用户填写的搜索接口逐个试，再用内置弹弹Play v2 兜底；
     *  - 自动采集关：只用用户填写的搜索接口（按列表顺序），没有接口就返回空。
     * 返回的 Danmaku 里 name 是名称、url 是弹幕文件地址。
     */
    public static List<Danmaku> search(String name, String episode) throws IOException {
        if (TextUtils.isEmpty(name)) return new ArrayList<>();
        // 集数备注不能整句当集数丢给接口：TV 首次 READY 时 history 往往还没到，episode 为空；
        // 手机 history 先到，episode 是「更新至12集」这类备注整句，接口按 episode 一筛就全没了
        // → 同一个视频表现为 TV 有弹幕、手机「没有找到当前视频的弹幕源」。
        // 上游写法：片名/集数先繁转简再丢给接口（手机系统是繁体时标题常是繁体，接口多半只认简体）
        try {
            String s = com.github.catvod.utils.Trans.t2s(name);
            if (!TextUtils.isEmpty(s)) name = s;
        } catch (Throwable ignored) {
        }
        String ep = cleanEpisode(episode);
        try {
            String s = com.github.catvod.utils.Trans.t2s(ep);
            if (s != null) ep = s;
        } catch (Throwable ignored) {
        }
        // 顺序与 TV 端实际生效的行为对齐：TV 首次 STATE_READY 时 history 常还没到，episode 是空串，
        // 相当于「只按片名搜」——能搜到。手机端 history 先到，带集数去搜被接口筛空。
        // 所以这里先只按片名搜，搜不到再带集数试一次。
        List<Danmaku> items = searchOnce(name, "");
        if (items.isEmpty() && !ep.isEmpty()) items = searchOnce(name, ep);
        return items;
    }

    /** 只留「第1集」「12」这种干净集数；更新至xx集 / 已完结 / HD 等整句备注一律当空。 */
    private static String cleanEpisode(String episode) {
        if (TextUtils.isEmpty(episode)) return "";
        String ep = episode.trim();
        if (ep.isEmpty() || ep.length() > 6) return "";
        if (ep.matches(".*(更新|完结|共|全集|集数|正片|预告|花絮|HD|TC|TS|BD).*")) return "";
        return ep;
    }

    private static List<Danmaku> searchOnce(String name, String episode) {
        List<Danmaku> items = new ArrayList<>();
        List<String> apis = collectApis();
        for (String api : apis) {
            try {
                items.addAll(searchGeneric(api, name, episode));
            } catch (Exception ignored) {
            }
            if (!items.isEmpty()) break;
        }
        if (items.isEmpty() && DanmakuSetting.isAuto()) {
            try {
                items.addAll(searchDandan(name, episode));
            } catch (Exception ignored) {
            }
        }
        return items;
    }

    /**
     * 所有候选搜索接口：用户填写的接口列表 + 旧单条接口 + 配置（vod config）里的 danmaku 字段，按序去重。
     * 以前是「用户接口列表非空就不用配置里的 danmaku」——一旦设备上残留了一个失效的旧接口，
     * 配置里那个本来可用的接口就永远轮不到，表现就是「TV 有弹幕、手机没有」。
     */
    private static List<String> collectApis() {
        List<String> apis = new ArrayList<>();
        for (DanmakuSetting.ApiItem item : DanmakuSetting.getApiList()) addApi(apis, item.url);
        addApi(apis, DanmakuSetting.getApi());
        try {
            addApi(apis, VodConfig.get().getConfig().getDanmaku());
        } catch (Exception ignored) {
        }
        return apis;
    }

    private static void addApi(List<String> apis, String url) {
        if (TextUtils.isEmpty(url)) return;
        String value = url.trim();
        // 输入框的示例占位地址（example.com）不算真实接口，别让它挡住后面可用的
        if (value.isEmpty() || value.contains("example.com")) return;
        if (!apis.contains(value)) apis.add(value);
    }

    /** 检测用：只用这一条用户填写的搜索接口查一次，异常直接抛给调用方显示原因。 */
    public static List<Danmaku> searchApi(String api, String name, String episode) throws IOException {
        if (TextUtils.isEmpty(api)) return new ArrayList<>();
        return searchGeneric(api, name, episode);
    }

    /** 通用搜索接口：网址带 {name}/{episode} 时用 GET，否则 POST 表单；返回 [{name,url}]。 */
    private static List<Danmaku> searchGeneric(String api, String name, String episode) throws IOException {
        List<Danmaku> items = new ArrayList<>();
        OkHttpClient client = OkHttp.client(false, 20000);
        Request request;
        String n = encode(name);
        String e = encode(episode == null ? "" : episode);
        if (api.contains("{name}") || api.contains("{episode}")) {
            String url = api.replace("{name}", n).replace("{episode}", e);
            request = new Request.Builder().url(url).get().build();
        } else {
            RequestBody body = RequestBody.create("name=" + n + "&episode=" + e, FORM);
            request = new Request.Builder().url(api).post(body).build();
        }
        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful()) return items;
            String text = response.body() == null ? "" : response.body().string();
            items.addAll(parseList(text));
        }
        return items;
    }

    /** 解析搜索响应：[{name,url}] 或 {data:[...]}。 */
    private static List<Danmaku> parseList(String text) {
        List<Danmaku> items = new ArrayList<>();
        if (TextUtils.isEmpty(text)) return items;
        try {
            String trimmed = text.trim();
            JSONArray array = trimmed.startsWith("[") ? new JSONArray(trimmed) : new JSONObject(trimmed).optJSONArray("data");
            if (array == null) return items;
            for (int i = 0; i < array.length(); i++) {
                JSONObject o = array.optJSONObject(i);
                if (o == null) continue;
                String url = o.optString("url", o.optString("link", ""));
                String name = o.optString("name", o.optString("title", url));
                if (!TextUtils.isEmpty(url)) items.add(Danmaku.from(name, url));
            }
        } catch (Exception ignored) {
        }
        return items;
    }

    /** 弹弹Play v2：/api/v2/search/episodes -> 取第一季第一集 -> /api/v2/comment/{episodeId}。 */
    private static List<Danmaku> searchDandan(String name, String episode) throws IOException {
        List<Danmaku> items = new ArrayList<>();
        OkHttpClient client = OkHttp.client(false, 20000);
        String id = DanmakuSetting.getDandanAppId();
        String secret = DanmakuSetting.getDandanSecret();
        Request request = new Request.Builder().url("https://api.dandanplay.net/api/v2/search/episodes?anime=" + encode(name))
                .header("X-AppId", id).header("X-Signature", sign(id, secret)).get().build();
        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful()) return items;
            String text = response.body() == null ? "" : response.body().string();
            try {
                JSONArray animes = new JSONObject(text).optJSONArray("animes");
                if (animes == null) return items;
                for (int i = 0; i < animes.length(); i++) {
                    JSONObject anime = animes.optJSONObject(i);
                    if (anime == null) continue;
                    String animeTitle = anime.optString("animeTitle", "");
                    JSONArray eps = anime.optJSONArray("episodes");
                    if (eps == null) continue;
                    for (int j = 0; j < eps.length(); j++) {
                        JSONObject ep = eps.optJSONObject(j);
                        if (ep == null) continue;
                        String epTitle = ep.optString("episodeTitle", "");
                        String epId = ep.optString("episodeId", "");
                        if (TextUtils.isEmpty(epId)) continue;
                        String label = animeTitle + (TextUtils.isEmpty(epTitle) ? "" : " " + epTitle);
                        items.add(Danmaku.from(label, "dandanplay://" + epId));
                    }
                }
            } catch (Exception ignored) {
            }
        }
        return items;
    }

    /** 下载并解析弹幕内容（支持 dandanplay://episodeId 与 http）。 */
    public static List<DanmakuItem> load(String url) throws IOException {
        if (TextUtils.isEmpty(url)) return new ArrayList<>();
        if (url.startsWith("dandanplay://")) return loadDandan(url.substring("dandanplay://".length()));
        String text = OkHttp.string(url);
        return DanmakuParser.parse(text);
    }

    private static List<DanmakuItem> loadDandan(String episodeId) throws IOException {
        OkHttpClient client = OkHttp.client(false, 20000);
        String id = DanmakuSetting.getDandanAppId();
        String secret = DanmakuSetting.getDandanSecret();
        Request request = new Request.Builder().url("https://api.dandanplay.net/api/v2/comment/" + episodeId + "?withRelated=true")
                .header("X-AppId", id).header("X-Signature", sign(id, secret)).get().build();
        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful()) return new ArrayList<>();
            String text = response.body() == null ? "" : response.body().string();
            return DanmakuParser.parse(text);
        }
    }

    private static String sign(String appId, String secret) {
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            long ts = System.currentTimeMillis() / 1000;
            byte[] digest = md.digest((appId + ts + secret).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    private static String encode(String value) {
        try {
            return URLEncoder.encode(value == null ? "" : value, "UTF-8");
        } catch (Exception e) {
            return "";
        }
    }

    private static String escape(String value) {
        return value == null ? "" : value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
