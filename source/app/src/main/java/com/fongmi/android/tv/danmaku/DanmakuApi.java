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
 * 弹幕来源查询：支持
 *  - 搜索接口（GET/POST，返回 [{name,url}]）—— 沿用站点文档里的约定
 *  - 弹弹Play v2（弹弹play 的 /api/v2/search/episodes + /api/v2/comment）
 *  - LogVar 兼容（https://api.logvar.com 风格的搜索/弹幕接口）
 */
public final class DanmakuApi {

    private static final MediaType JSON = MediaType.parse("application/json; charset=utf-8");
    private static final MediaType FORM = MediaType.parse("application/x-www-form-urlencoded");

    private DanmakuApi() {
    }

    /** 按配置好的服务类型搜索弹幕来源。返回的 Danmaku 里 name 是名称、url 是弹幕文件地址。 */
    public static List<Danmaku> search(String name, String episode) throws IOException {
        if (TextUtils.isEmpty(name)) return new ArrayList<>();
        int service = DanmakuSetting.getService();
        if (service == DanmakuSetting.SERVICE_DANDANPLAY) return searchDandan(name, episode);
        if (service == DanmakuSetting.SERVICE_LOGVAR) return searchLogvar(name, episode);
        String api = resolveApi();
        if (TextUtils.isEmpty(api)) return new ArrayList<>();
        return searchGeneric(api, name, episode);
    }

    private static String resolveApi() {
        String api = DanmakuSetting.getApi();
        if (!TextUtils.isEmpty(api)) return api;
        return VodConfig.get().getConfig().getDanmaku();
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

    /** LogVar 兼容服务（搜索接口返回与通用接口相同的 [{name,url}] 结构）。 */
    private static List<Danmaku> searchLogvar(String name, String episode) throws IOException {
        String base = DanmakuSetting.getApi();
        if (TextUtils.isEmpty(base)) base = "https://api.logvar.com/api/v1/search";
        if (!base.contains("{name}")) base = base + (base.contains("?") ? "&" : "?") + "name={name}&episode={episode}";
        return searchGeneric(base, name, episode);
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
