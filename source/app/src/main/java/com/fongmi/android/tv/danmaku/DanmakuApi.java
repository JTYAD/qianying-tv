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
        // 每次搜都汇总候选，最后统一去重：先只按片名（TV 首次 READY 时 episode 为空，实际就是这条），
        // 再带集数；片名带「No.1 / 热播#1」这种榜单前缀时再拿去掉前缀的名字搜一遍。
        List<Danmaku> items = new ArrayList<>();
        for (String keyword : nameVariants(name)) {
            addAll(items, searchOnce(keyword, ""));
            if (!ep.isEmpty()) addAll(items, searchOnce(keyword, ep));
        }
        return items;
    }

    /** 片名的几种搜索写法：原名、去掉「No.1 / 热播#1 / 1.」这类榜单前缀的名字。 */
    private static List<String> nameVariants(String name) {
        List<String> list = new ArrayList<>();
        if (TextUtils.isEmpty(name)) return list;
        list.add(name);
        String stripped = name.replaceFirst("^\\s*(No\\.\\s*\\d+|热播\\s*#?\\s*\\d+|#?\\s*\\d+|\\d+\\.)\\s*[:：.、\\-]?\\s*", "").trim();
        if (!stripped.isEmpty() && !stripped.equals(name)) list.add(stripped);
        return list;
    }

    private static void addAll(List<Danmaku> target, List<Danmaku> items) {
        if (items == null) return;
        for (Danmaku item : items) if (item != null && !item.isEmpty() && !target.contains(item)) target.add(item);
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
        String base = api;
        if (api.contains("{name}") || api.contains("{episode}")) {
            String url = api.replace("{name}", n).replace("{episode}", e);
            request = new Request.Builder().url(url).get().build();
        } else {
            RequestBody body = RequestBody.create("name=" + n + "&episode=" + e, FORM);
            request = new Request.Builder().url(api).post(body).build();
        }
        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful()) return items;
            base = response.request().url().toString();
            String text = response.body() == null ? "" : response.body().string();
            items.addAll(parseList(text, base));
        }
        return items;
    }

    /** 搜索接口返回的 url 可能是相对路径（/dm/xxx.xml），按搜索接口自身地址补全。 */
    private static String absolute(String url, String base) {
        if (TextUtils.isEmpty(url)) return "";
        String value = url.trim();
        if (value.startsWith("http://") || value.startsWith("https://") || value.contains("://")) return value;
        try {
            okhttp3.HttpUrl b = okhttp3.HttpUrl.parse(base);
            if (b == null) return value;
            okhttp3.HttpUrl r = b.resolve(value);
            return r == null ? value : r.toString();
        } catch (Exception e) {
            return value;
        }
    }

    /** 解析搜索响应：[{name,url}] 或 {data|list|danmaku|comments:[...]}（数组/对象两种都吃）。 */
    private static List<Danmaku> parseList(String text, String base) {
        List<Danmaku> items = new ArrayList<>();
        if (TextUtils.isEmpty(text)) return items;
        try {
            String trimmed = text.trim();
            JSONArray array = null;
            if (trimmed.startsWith("[")) {
                array = new JSONArray(trimmed);
            } else {
                JSONObject root = new JSONObject(trimmed);
                array = root.optJSONArray("data");
                if (array == null) array = root.optJSONArray("list");
                if (array == null) array = root.optJSONArray("danmaku");
                if (array == null) array = root.optJSONArray("danmakus");
                if (array == null) array = root.optJSONArray("comments");
                if (array == null) array = root.optJSONArray("result");
                if (array == null) {
                    JSONObject data = root.optJSONObject("data");
                    if (data != null) {
                        array = data.optJSONArray("list");
                        if (array == null) array = data.optJSONArray("data");
                        if (array == null) array = data.optJSONArray("comments");
                        if (array == null) array = data.optJSONArray("danmaku");
                    }
                }
            }
            if (array == null) return items;
            for (int i = 0; i < array.length(); i++) {
                Object raw = array.opt(i);
                if (raw instanceof String) {
                    String url = absolute((String) raw, base);
                    if (!TextUtils.isEmpty(url)) items.add(Danmaku.from(url, url));
                    continue;
                }
                JSONObject o = array.optJSONObject(i);
                if (o == null) continue;
                String url = o.optString("url", "");
                if (TextUtils.isEmpty(url)) url = o.optString("link", "");
                if (TextUtils.isEmpty(url)) url = o.optString("file", "");
                if (TextUtils.isEmpty(url)) url = o.optString("src", "");
                if (TextUtils.isEmpty(url)) url = o.optString("id", "");
                if (TextUtils.isEmpty(url) || !looksLikeUrl(url)) continue;
                String name = o.optString("name", o.optString("title", o.optString("label", url)));
                items.add(Danmaku.from(name, absolute(url, base)));
            }
        } catch (Exception ignored) {
        }
        return items;
    }

    /** 只接受 http(s) 或 dandanplay:// 这类能下弹幕的地址，别把纯数字 id 当地址。 */
    private static boolean looksLikeUrl(String value) {
        if (TextUtils.isEmpty(value)) return false;
        return value.startsWith("http://") || value.startsWith("https://") || value.startsWith("//")
                || value.startsWith("/") || value.startsWith("dandanplay://")
                || value.endsWith(".xml") || value.endsWith(".json") || value.endsWith(".txt");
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

    /**
     * 从搜索结果里挑出「真能下到弹幕」的那一条：逐条 load，返回第一个非空列表。
     * 之前只看 list.get(0)，只要第一条源返回空（占位地址、失效站、空弹幕）就永远 0 条。
     */
    public static List<DanmakuItem> pickAndLoad(List<Danmaku> candidates) {
        if (candidates == null) return new ArrayList<>();
        int tried = 0;
        for (Danmaku item : candidates) {
            if (item == null || item.isEmpty()) continue;
            if (tried++ >= 10) break;
            try {
                List<DanmakuItem> items = load(item.getUrl());
                if (items != null && !items.isEmpty()) return items;
            } catch (Exception ignored) {
            }
        }
        return new ArrayList<>();
    }

    /** 下载并解析弹幕内容（支持 dandanplay://episodeId 与 http；文本 XML/JSON/TXT 与二进制 seg 都吃）。 */
    public static List<DanmakuItem> load(String url) throws IOException {
        if (TextUtils.isEmpty(url)) return new ArrayList<>();
        if (url.startsWith("dandanplay://")) return loadDandan(url.substring("dandanplay://".length()));
        return DanmakuParser.parseBytes(fetchBytes(url));
    }

    /** 取弹幕原始字节（可能是 XML/JSON 文本，也可能是 B 站 seg.so 的 protobuf 二进制）。 */
    private static byte[] fetchBytes(String url) throws IOException {
        if (!url.startsWith("http")) throw new IOException("Unsupported danmaku url: " + url);
        OkHttpClient client = OkHttp.client(false, 20000);
        Request request = new Request.Builder().url(url).header("User-Agent", "Mozilla/5.0")
                .header("Referer", "https://www.bilibili.com/").get().build();
        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful()) throw new IOException("HTTP " + response.code() + " for " + url);
            return response.body() == null ? new byte[0] : response.body().bytes();
        }
    }

    private static List<DanmakuItem> loadDandan(String episodeId) throws IOException {
        OkHttpClient client = OkHttp.client(false, 20000);
        String id = DanmakuSetting.getDandanAppId();
        String secret = DanmakuSetting.getDandanSecret();
        Request request = new Request.Builder().url("https://api.dandanplay.net/api/v2/comment/" + episodeId + "?withRelated=true")
                .header("X-AppId", id).header("X-Signature", sign(id, secret)).get().build();
        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful()) return new ArrayList<>();
            byte[] data = response.body() == null ? new byte[0] : response.body().bytes();
            return DanmakuParser.parseBytes(data);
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
