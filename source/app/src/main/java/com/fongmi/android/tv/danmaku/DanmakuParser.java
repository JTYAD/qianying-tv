package com.fongmi.android.tv.danmaku;

import android.text.TextUtils;

import com.github.catvod.utils.Json;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 弹幕文件解析：支持 B 站 XML、逐行 TXT、弹弹Play / 通用 JSON。 */
public final class DanmakuParser {

    private static final Pattern XML_D = Pattern.compile("<d\\s+p=\"([^\"]+)\">(.*?)</d>", Pattern.DOTALL);
    private static final Pattern TXT_LINE = Pattern.compile("^\\[([^\\]]+)\\]\\s*(.+)$");

    private DanmakuParser() {
    }

    public static List<DanmakuItem> parse(String content) {
        if (TextUtils.isEmpty(content)) return new ArrayList<>();
        String text = content.trim();
        List<DanmakuItem> items;
        if (text.startsWith("{") || text.startsWith("[")) items = parseJson(text);
        else if (text.contains("<d p=")) items = parseXml(text);
        else items = parseText(text);
        Collections.sort(items);
        return items;
    }

    /** B 站 XML：<d p="秒,模式,字号,颜色,...,">文本</d>。 */
    private static List<DanmakuItem> parseXml(String content) {
        List<DanmakuItem> items = new ArrayList<>();
        Matcher m = XML_D.matcher(content);
        while (m.find()) {
            String[] params = m.group(1).split(",");
            if (params.length < 4) continue;
            try {
                long time = (long) (Double.parseDouble(params[0]) * 1000);
                int mode = (int) Double.parseDouble(params[1]);
                float size = Float.parseFloat(params[2]);
                int color = (int) Long.parseLong(params[3].trim());
                String text = unescape(m.group(2));
                if (!text.isEmpty()) items.add(new DanmakuItem(time, text, mode, color, size));
            } catch (Exception ignored) {
            }
        }
        return items;
    }

    /** 逐行 TXT：[秒,模式,字号,颜色]文本。 */
    private static List<DanmakuItem> parseText(String content) {
        List<DanmakuItem> items = new ArrayList<>();
        for (String line : content.split("\n")) {
            Matcher m = TXT_LINE.matcher(line.trim());
            if (!m.find()) continue;
            String[] params = m.group(1).split(",");
            if (params.length < 4) continue;
            try {
                long time = (long) (Double.parseDouble(params[0]) * 1000);
                int mode = (int) Double.parseDouble(params[1]);
                float size = Float.parseFloat(params[2]);
                int color = (int) Long.parseLong(params[3].trim());
                String text = m.group(2).trim();
                if (!text.isEmpty()) items.add(new DanmakuItem(time, text, mode, color, size));
            } catch (Exception ignored) {
            }
        }
        return items;
    }

    /**
     * JSON 弹幕：弹弹Play（{"comments":[{p,m}]} 或 {cid,p,m} 数组）、通用 [{time,mode,color,text}]、
     * {data:[...]} / {data:{comments:[...]}} / {list:[...]} 都吃。
     */
    private static List<DanmakuItem> parseJson(String content) {
        List<DanmakuItem> items = new ArrayList<>();
        try {
            JSONArray array = findArray(content);
            if (array == null) return items;
            for (int i = 0; i < array.length(); i++) {
                JSONObject o = array.optJSONObject(i);
                if (o == null) continue;
                // 弹弹Play 官方格式：{"cid":…,"p":"秒,模式,字号,颜色,…","m":"文本"}
                String p = o.optString("p", "");
                String m = o.optString("m", "");
                if (!TextUtils.isEmpty(p) && !TextUtils.isEmpty(m)) {
                    String[] params = p.split(",");
                    if (params.length >= 4) {
                        try {
                            long time = (long) (Double.parseDouble(params[0]) * 1000);
                            int mode = (int) Double.parseDouble(params[1]);
                            float size = Float.parseFloat(params[2]);
                            int color = parseColor(params[3].trim());
                            items.add(new DanmakuItem(time, unescape(m), mode, color, size));
                            continue;
                        } catch (Exception ignored) {
                        }
                    }
                }
                double t = o.optDouble("time", o.optDouble("t", 0));
                // 弹弹Play v2 的 time 是秒；本工程其它接口可能是毫秒
                long time = t > 100000 ? (long) t : (long) (t * 1000);
                int mode = o.optInt("mode", 1);
                int color = parseColor(o.optString("color", o.optString("c", "16777215")));
                float size = (float) o.optDouble("size", o.optDouble("s", 25));
                String text = o.optString("text", o.optString("content", o.optString("msg", "")));
                if (TextUtils.isEmpty(text)) text = o.optString("m", "");
                if (TextUtils.isEmpty(text)) text = o.optString("body", "");
                if (!TextUtils.isEmpty(text)) items.add(new DanmakuItem(time, unescape(text), mode, color, size));
            }
        } catch (Exception ignored) {
        }
        return items;
    }

    /** 从任意常见包裹结构里把弹幕数组找出来。 */
    private static JSONArray findArray(String content) {
        try {
            String trimmed = content.trim();
            if (trimmed.startsWith("[")) return new JSONArray(trimmed);
            JSONObject root = new JSONObject(trimmed);
            JSONArray array = root.optJSONArray("comments");
            if (array == null) array = root.optJSONArray("data");
            if (array == null) array = root.optJSONArray("danmaku");
            if (array == null) array = root.optJSONArray("danmakus");
            if (array == null) array = root.optJSONArray("list");
            if (array == null) array = root.optJSONArray("result");
            if (array == null) array = root.optJSONArray("items");
            if (array == null) {
                JSONObject data = root.optJSONObject("data");
                if (data != null) {
                    array = data.optJSONArray("comments");
                    if (array == null) array = data.optJSONArray("list");
                    if (array == null) array = data.optJSONArray("danmaku");
                    if (array == null) array = data.optJSONArray("data");
                }
            }
            return array;
        } catch (Exception e) {
            return null;
        }
    }

    private static int parseColor(String value) {
        if (TextUtils.isEmpty(value)) return 0xFFFFFF;
        try {
            if (value.startsWith("#")) return (int) Long.parseLong(value.substring(1), 16);
            return (int) Long.parseLong(value.trim());
        } catch (Exception e) {
            return 0xFFFFFF;
        }
    }

    private static String unescape(String s) {
        return s.replace("&amp;", "&").replace("&quot;", "\"").replace("&gt;", ">").replace("&lt;", "<").replace("&#39;", "'");
    }
}
