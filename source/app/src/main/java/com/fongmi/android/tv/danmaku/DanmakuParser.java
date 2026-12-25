package com.fongmi.android.tv.danmaku;

import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;

/**
 * 弹幕解析：兼容多种协议
 *  - B 站 XML（bili.xml，事实上的通用交换格式）：<d p="时间,类型,字号,颜色,时间戳,池,用户Hash,ID">文本</d>
 *  - 弹弹Play / DPlayer / ArtPlayer / 通用 JSON：字段名各家不同，按常见别名映射
 *  - 逐行 TXT：[秒,模式,字号,颜色]文本
 *  - B 站新版分段二进制（seg.so，protobuf）：按 6 分钟一包，字段 progress(ms)/mode/fontsize/color/content
 */
public final class DanmakuParser {

    private static final Pattern XML_D = Pattern.compile("<d\\s+p=\"([^\"]+)\">(.*?)</d>", Pattern.DOTALL);
    private static final Pattern TXT_LINE = Pattern.compile("^\\[([^\\]]+)\\]\\s*(.+)$");

    private DanmakuParser() {
    }

    /** 文本弹幕入口（XML / JSON / TXT）。 */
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

    /**
     * 字节入口：先按二进制试（B 站 seg.so protobuf，含 gzip 包裹），解不出来再当 UTF-8 文本走 parse()。
     * 下载到的弹幕可能是 XML/JSON 文本，也可能是 protobuf 二进制，这里统一兜住。
     */
    public static List<DanmakuItem> parseBytes(byte[] data) {
        if (data == null || data.length == 0) return new ArrayList<>();
        byte[] raw = data;
        if (data.length > 2 && (data[0] & 0xFF) == 0x1F && (data[1] & 0xFF) == 0x8B) {
            try {
                raw = gunzip(data);
            } catch (Exception ignored) {
                raw = data;
            }
        }
        List<DanmakuItem> items = parseSeg(raw);
        if (!items.isEmpty()) {
            Collections.sort(items);
            return items;
        }
        return parse(new String(raw, StandardCharsets.UTF_8));
    }

    /** B 站 XML：<d p="秒,模式,字号,颜色,时间戳,池,用户Hash,ID">文本</d>（前 4 个字段必用，其余忽略）。 */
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
                int color = parseColor(params[3].trim());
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
                int color = parseColor(params[3].trim());
                String text = m.group(2).trim();
                if (!text.isEmpty()) items.add(new DanmakuItem(time, text, mode, color, size));
            } catch (Exception ignored) {
            }
        }
        return items;
    }

    /**
     * JSON 弹幕：弹弹Play（{"comments":[{p,m}]} 或 {cid,p,m} 数组）、DPlayer / ArtPlayer（{time,type,color,author,text}）、
     * 通用 [{time,mode,color,text}]、{data:[...]} / {data:{comments:[...]}} / {list:[...]} 都吃。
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
                if (!TextUtils.isEmpty(p) && !TextUtils.isEmpty(m) && p.contains(",")) {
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
                double t = o.optDouble("time", o.optDouble("t", o.optDouble("progress", 0)));
                // 弹弹Play v2 的 time 是秒；B 站接口 progress 是毫秒；这里按量级区分
                long time = t > 100000 ? (long) t : (long) (t * 1000);
                int mode = o.optInt("mode", o.optInt("type", 1));
                int color = parseColor(o.optString("color", o.optString("c", "16777215")));
                float size = (float) o.optDouble("size", o.optDouble("fontsize", o.optDouble("s", 25)));
                String text = o.optString("text", "");
                if (TextUtils.isEmpty(text)) text = o.optString("content", "");
                if (TextUtils.isEmpty(text)) text = o.optString("msg", "");
                if (TextUtils.isEmpty(text)) text = o.optString("body", "");
                if (TextUtils.isEmpty(text)) text = o.optString("m", "");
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

    // ---------------------------------------------------------------- B 站分段二进制（seg.so / protobuf）

    /**
     * B 站新版弹幕接口（seg.so）返回的 protobuf：
     *   message DmSegMobileReply { repeated DanmakuElem elems = 1; }
     *   message DanmakuElem { int64 id = 1; int32 progress = 2; int32 mode = 3; int32 fontsize = 4;
     *                         uint32 color = 5; string midHash = 6; string content = 7; ... }
     * 每包 6 分钟，progress 为毫秒。这里手写 wire-format 解析，不依赖生成的 proto 类。
     */
    private static List<DanmakuItem> parseSeg(byte[] data) {
        List<DanmakuItem> items = new ArrayList<>();
        try {
            int pos = 0, len = data.length;
            while (pos < len) {
                long[] tag = readVarint(data, pos);
                if (tag == null) break;
                pos = (int) tag[1];
                int field = (int) (tag[0] >>> 3);
                int wire = (int) (tag[0] & 7);
                if (field == 1 && wire == 2) {
                    long[] size = readVarint(data, pos);
                    if (size == null) break;
                    int start = (int) size[1];
                    int end = start + (int) size[0];
                    if (end > len) break;
                    DanmakuItem item = parseElem(data, start, end);
                    if (item != null) items.add(item);
                    pos = end;
                } else {
                    pos = skipField(data, pos, wire);
                    if (pos < 0) break;
                }
            }
        } catch (Exception ignored) {
            items.clear();
        }
        return items;
    }

    private static DanmakuItem parseElem(byte[] data, int start, int end) {
        long progress = -1;
        int mode = 1;
        int fontsize = 25;
        int color = 0xFFFFFF;
        String content = null;
        int pos = start;
        while (pos < end) {
            long[] tag = readVarint(data, pos);
            if (tag == null) break;
            pos = (int) tag[1];
            int field = (int) (tag[0] >>> 3);
            int wire = (int) (tag[0] & 7);
            if (wire == 0) {
                long[] value = readVarint(data, pos);
                if (value == null) break;
                pos = (int) value[1];
                if (field == 2) progress = value[0];
                else if (field == 3) mode = (int) value[0];
                else if (field == 4) fontsize = (int) value[0];
                else if (field == 5) color = (int) value[0];
            } else if (wire == 2) {
                long[] size = readVarint(data, pos);
                if (size == null) break;
                int s = (int) size[1];
                int e = s + (int) size[0];
                if (e > end) break;
                if (field == 7) content = new String(data, s, e - s, StandardCharsets.UTF_8);
                pos = e;
            } else if (wire == 5) {
                pos += 4;
            } else if (wire == 1) {
                pos += 8;
            } else {
                break;
            }
        }
        if (content == null || content.isEmpty() || progress < 0) return null;
        return new DanmakuItem(progress, unescape(content), mode, color, fontsize);
    }

    /** 读 varint：返回 {值, 新位置}；读不到返回 null。 */
    private static long[] readVarint(byte[] data, int pos) {
        long result = 0;
        int shift = 0;
        while (pos < data.length && shift < 64) {
            int b = data[pos++] & 0xFF;
            result |= (long) (b & 0x7F) << shift;
            if ((b & 0x80) == 0) return new long[]{result, pos};
            shift += 7;
        }
        return null;
    }

    private static int skipField(byte[] data, int pos, int wire) {
        if (wire == 0) {
            long[] v = readVarint(data, pos);
            return v == null ? -1 : (int) v[1];
        }
        if (wire == 1) return pos + 8 <= data.length ? pos + 8 : -1;
        if (wire == 5) return pos + 4 <= data.length ? pos + 4 : -1;
        if (wire == 2) {
            long[] size = readVarint(data, pos);
            if (size == null) return -1;
            int end = (int) size[1] + (int) size[0];
            return end <= data.length ? end : -1;
        }
        return -1;
    }

    private static byte[] gunzip(byte[] data) throws IOException {
        try (GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(data));
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) > 0) out.write(buffer, 0, read);
            return out.toByteArray();
        }
    }

    private static int parseColor(String value) {
        if (TextUtils.isEmpty(value)) return 0xFFFFFF;
        try {
            String v = value.trim();
            if (v.startsWith("#")) return (int) Long.parseLong(v.substring(1), 16);
            if (v.startsWith("0x") || v.startsWith("0X")) return (int) Long.parseLong(v.substring(2), 16);
            return (int) Long.parseLong(v);
        } catch (Exception e) {
            return 0xFFFFFF;
        }
    }

    private static String unescape(String s) {
        return s.replace("&amp;", "&").replace("&quot;", "\"").replace("&gt;", ">").replace("&lt;", "<").replace("&#39;", "'");
    }
}
