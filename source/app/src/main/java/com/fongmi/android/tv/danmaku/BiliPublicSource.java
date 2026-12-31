package com.fongmi.android.tv.danmaku;

import android.text.TextUtils;
import android.util.LruCache;

import com.github.catvod.net.OkHttp;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.zip.Inflater;

import okhttp3.Request;
import okhttp3.Response;

/**
 * B 站公版免鉴权弹幕：search（先拿 buvid3 cookie）→ pagelist（按集号挑 cid）→ dm/list.so XML。
 * 不用任何 AppId/密钥，也不依赖自建服务器；失败时静默返回空，由上层继续兜底。
 */
public final class BiliPublicSource {

    private static final String UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36";
    private static final String REFERER = "https://www.bilibili.com/";
    /** buvid3 之类的匿名 cookie（没它搜索接口会 412 风控），6 小时刷新一次。 */
    private static volatile String cookie = "";
    private static volatile long cookieAt = 0L;
    private static final LruCache<String, String> BV_CACHE = new LruCache<>(32);

    private BiliPublicSource() {
    }

    /** 入口：片名 + 集数（可空）→ 弹幕列表；deadlineMs（0=不限）到点就收手。 */
    public static java.util.List<DanmakuItem> load(String name, String episode, long deadlineMs) {
        if (TextUtils.isEmpty(name)) return new ArrayList<>();
        long deadline = deadlineMs > 0 ? deadlineMs : System.currentTimeMillis() + 15000L;
        String digits = episodeDigits(episode);
        java.util.List<Candidate> candidates = search(name, digits, deadline);
        for (Candidate candidate : candidates) {
            if (System.currentTimeMillis() >= deadline) break;
            try {
                long cid = pickCid(candidate.bvid, digits, deadline);
                if (cid <= 0) continue;
                java.util.List<DanmakuItem> items = fetchDm(cid, deadline);
                if (!items.isEmpty()) return items;
            } catch (Exception ignored) {
            }
        }
        return new ArrayList<>();
    }

    // ---------------------------------------------------------------- 搜索

    private static final class Candidate {
        final String bvid;
        final String title;
        final int danmaku;
        final int score;

        Candidate(String bvid, String title, int danmaku, int score) {
            this.bvid = bvid;
            this.title = title;
            this.danmaku = danmaku;
            this.score = score;
        }
    }

    private static java.util.List<Candidate> search(String name, String digits, long deadline) {
        java.util.List<Candidate> list = new ArrayList<>();
        try {
            ensureCookie(deadline);
            String url = "https://api.bilibili.com/x/web-interface/search/type?search_type=video&keyword=" + encode(name) + "&page=1";
            JSONObject root = new JSONObject(getText(url, "https://search.bilibili.com/", remain(deadline, 8000)));
            if (root.optInt("code", -1) != 0) return list;
            JSONObject data = root.optJSONObject("data");
            JSONArray result = data == null ? null : data.optJSONArray("result");
            if (result == null) return list;
            String normalized = norm(name);
            for (int i = 0; i < result.length(); i++) {
                JSONObject o = result.optJSONObject(i);
                if (o == null) continue;
                String bvid = o.optString("bvid", "");
                if (TextUtils.isEmpty(bvid)) continue;
                String title = cleanTitle(o.optString("title", ""));
                int score = score(title, normalized, digits);
                if (score <= 0) continue;
                list.add(new Candidate(bvid, title, o.optInt("video_review", 0), score));
            }
        } catch (Exception ignored) {
        }
        Collections.sort(list, (a, b) -> a.score != b.score ? Integer.compare(b.score, a.score) : Integer.compare(b.danmaku, a.danmaku));
        if (list.size() > 4) list = new ArrayList<>(list.subList(0, 4));
        return list;
    }

    private static int score(String title, String normalizedName, String digits) {
        if (TextUtils.isEmpty(normalizedName)) return 0;
        String t = norm(title);
        int score;
        if (t.contains(normalizedName)) score = 12;
        else if (normalizedName.contains(t) && t.length() >= 2) score = 8;
        else if (normalizedName.length() >= 4 && t.contains(normalizedName.substring(0, 4))) score = 4;
        else return 0;
        if (!digits.isEmpty() && episodeHit(title, digits)) score += 3;
        return score;
    }

    private static String cleanTitle(String title) {
        if (title == null) return "";
        return title.replaceAll("<[^>]*>", "")
                .replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">")
                .trim();
    }

    private static String norm(String s) {
        if (s == null) return "";
        String lower = s.toLowerCase(java.util.Locale.ROOT);
        return lower.replaceAll("[^\\p{L}\\p{Nd}]", "");
    }

    // ---------------------------------------------------------------- 分 P / cid

    private static long pickCid(String bvid, String digits, long deadline) throws Exception {
        String key = bvid + "|" + digits;
        String cached = BV_CACHE.get(key);
        if (cached != null) return Long.parseLong(cached);
        JSONObject root = new JSONObject(getText("https://api.bilibili.com/x/player/pagelist?bvid=" + encode(bvid), REFERER, remain(deadline, 8000)));
        if (root.optInt("code", -1) != 0) return 0;
        JSONArray data = root.optJSONArray("data");
        if (data == null || data.length() == 0) return 0;
        long cid = 0;
        if (data.length() == 1) {
            cid = data.optJSONObject(0).optLong("cid", 0);
        } else if (!digits.isEmpty()) {
            for (int i = 0; i < data.length() && cid == 0; i++) {
                JSONObject p = data.optJSONObject(i);
                if (p == null) continue;
                String part = p.optString("part", "");
                // 分 P 标题里有「第N集 / 第N话 / EP N / 开头的 N」就算命中；再不行就按 page 序号
                if (episodeHit(part, digits) || p.optInt("page", 0) == Integer.parseInt(digits)) cid = p.optLong("cid", 0);
            }
        }
        if (cid == 0) {
            // 没给集号（或分 P 标题没写集数）→ 取第一个，多 P 合集按集号挑不到时也退到第 1 P
            int index = 0;
            try {
                int n = Integer.parseInt(digits);
                if (n >= 1 && n <= data.length()) index = n - 1;
            } catch (Exception ignored) {
            }
            cid = data.optJSONObject(index).optLong("cid", 0);
        }
        if (cid > 0) BV_CACHE.put(key, String.valueOf(cid));
        return cid;
    }

    private static String episodeDigits(String episode) {
        if (TextUtils.isEmpty(episode)) return "";
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("(\\d{1,4})").matcher(episode);
        if (!matcher.find()) return "";
        String digits = matcher.group(1);
        while (digits.length() > 1 && digits.startsWith("0")) digits = digits.substring(1);
        return digits;
    }

    /** 标题里是否有「第N集/第N话/EP N/P N/独立的数字 N」。 */
    private static boolean episodeHit(String title, String digits) {
        if (TextUtils.isEmpty(title) || TextUtils.isEmpty(digits)) return false;
        String t = title.toUpperCase(java.util.Locale.ROOT);
        return t.contains("第" + digits + "集") || t.contains("第" + digits + "话") || t.contains("第" + digits + "話")
                || t.matches(".*(?<![0-9])EP?0*" + digits + "(?![0-9]).*")
                || t.matches(".*(?<![0-9])P0*" + digits + "(?![0-9]).*")
                || t.matches(".*(?<![0-9])0*" + digits + "(?![0-9]).*");
    }

    // ---------------------------------------------------------------- 拉弹幕

    private static java.util.List<DanmakuItem> fetchDm(long cid, long deadline) throws IOException {
        long timeout = remain(deadline, 8000);
        byte[] data = getBytes("https://api.bilibili.com/x/v1/dm/list.so?oid=" + cid, REFERER, timeout);
        String xml = inflate(data);
        if (xml.contains("<d p=")) {
            java.util.List<DanmakuItem> items = DanmakuParser.parse(xml);
            if (!items.isEmpty()) return items;
        }
        return new ArrayList<>();
    }

    /** list.so 是 raw-deflate 压缩的 XML；已经是明文就直接当文本。 */
    private static String inflate(byte[] data) {
        if (data == null || data.length == 0) return "";
        if (data[0] == '<') return new String(data, StandardCharsets.UTF_8);
        Inflater inflater = new Inflater(true);
        try {
            inflater.setInput(data);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            while (!inflater.finished()) {
                int n = inflater.inflate(buffer);
                if (n == 0) {
                    if (inflater.needsInput() || inflater.needsDictionary()) break;
                } else out.write(buffer, 0, n);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "";
        } finally {
            inflater.end();
        }
    }

    // ---------------------------------------------------------------- 网络小工具

    /** 先访问一次 B 站首页拿匿名 cookie（buvid3）。 */
    private static void ensureCookie(long deadline) {
        if (!TextUtils.isEmpty(cookie) && System.currentTimeMillis() - cookieAt < 6 * 3600 * 1000L) return;
        try {
            okhttp3.OkHttpClient client = OkHttp.client(true, remain(deadline, 6000));
            Request request = new Request.Builder().url("https://www.bilibili.com/").header("User-Agent", UA).get().build();
            try (Response response = client.newCall(request).execute()) {
                StringBuilder sb = new StringBuilder();
                for (String header : response.headers("Set-Cookie")) {
                    String pair = header.split(";", 2)[0];
                    if (pair.startsWith("buvid3=") || pair.startsWith("b_nut=") || pair.startsWith("buvid4=")) {
                        if (sb.length() > 0) sb.append("; ");
                        sb.append(pair);
                    }
                }
                if (sb.indexOf("buvid3=") >= 0) {
                    cookie = sb.toString();
                    cookieAt = System.currentTimeMillis();
                }
            }
        } catch (Exception ignored) {
        }
    }

    private static String getText(String url, String referer, long timeout) throws IOException {
        return new String(getBytes(url, referer, timeout), StandardCharsets.UTF_8);
    }

    private static byte[] getBytes(String url, String referer, long timeout) throws IOException {
        okhttp3.OkHttpClient client = OkHttp.client(false, Math.max(3000, timeout));
        Request.Builder builder = new Request.Builder().url(url).header("User-Agent", UA);
        if (!TextUtils.isEmpty(referer)) builder.header("Referer", referer);
        if (!TextUtils.isEmpty(cookie) && url.contains("bilibili")) builder.header("Cookie", cookie);
        try (Response response = client.newCall(builder.build()).execute()) {
            if (!response.isSuccessful() || response.body() == null) throw new IOException("HTTP " + response.code());
            return response.body().bytes();
        }
    }

    private static long remain(long deadline, long cap) {
        long left = deadline - System.currentTimeMillis();
        if (left <= 0) return 2000;
        return Math.min(left, cap);
    }

    private static String encode(String value) {
        try {
            return URLEncoder.encode(value == null ? "" : value, "UTF-8");
        } catch (Exception e) {
            return "";
        }
    }
}
