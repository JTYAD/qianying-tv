package com.fongmi.android.tv.danmaku;

import android.content.Context;
import android.text.TextUtils;

import com.github.catvod.utils.Prefers;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * 弹幕时间偏移（按片名记忆）：
 *  - 正值 = 弹幕延后（聚合站片头被剪短时常用 +45~+90 秒），负值 = 提前；
 *  - 范围 ±180 秒、步进 1 秒；
 *  - 存在 Prefers 的一行 JSON 数组里（[{"n":片名,"s":秒},...]），最多 100 部，超出淘汰最早的。
 */
public final class DanmakuOffset {

    private static final String PREF = "danmaku_offsets_json";
    private static final int MAX_TITLES = 100;
    public static final long LIMIT = 180;

    private DanmakuOffset() {
    }

    public static long get(Context context, String name) {
        return get(name);
    }

    public static long get(String name) {
        if (TextUtils.isEmpty(name)) return 0;
        for (Entry entry : read()) {
            if (name.equals(entry.name)) return entry.seconds;
        }
        return 0;
    }

    /** 保存某部片的偏移（0 = 删除记录）；时间值按 ±LIMIT 夹紧。 */
    public static void put(String name, long seconds) {
        if (TextUtils.isEmpty(name)) return;
        long value = Math.max(-LIMIT, Math.min(LIMIT, seconds));
        List<Entry> list = read();
        Entry exists = null;
        for (Entry entry : list) {
            if (name.equals(entry.name)) {
                exists = entry;
                break;
            }
        }
        if (exists != null) list.remove(exists);
        if (value != 0) list.add(new Entry(name, value));
        while (list.size() > MAX_TITLES) list.remove(0);
        write(list);
    }

    /**
     * 把原始弹幕按偏移平移：新时间 = 原时间 + seconds*1000；移成负时间的（片头之前）直接丢掉。
     * seconds=0 时原样返回（不复制，省内存）。
     */
    public static List<DanmakuItem> apply(List<DanmakuItem> items, long seconds) {
        if (items == null || items.isEmpty() || seconds == 0) return items == null ? new ArrayList<>() : items;
        long delta = seconds * 1000L;
        List<DanmakuItem> shifted = new ArrayList<>(items.size());
        for (DanmakuItem item : items) {
            long time = item.time + delta;
            if (time < 0) continue;
            shifted.add(new DanmakuItem(time, item.text, item.mode, item.color, item.size));
        }
        return shifted;
    }

    /** 面板/菜单上显示用文本：「+45 秒」「-30 秒」「0 秒」。 */
    public static String label(long seconds) {
        if (seconds == 0) return "0 秒";
        return (seconds > 0 ? "+" : "") + seconds + " 秒";
    }

    private static final class Entry {
        final String name;
        final long seconds;

        Entry(String name, long seconds) {
            this.name = name;
            this.seconds = seconds;
        }
    }

    private static List<Entry> read() {
        List<Entry> list = new ArrayList<>();
        String raw = Prefers.getString(PREF, "");
        if (TextUtils.isEmpty(raw)) return list;
        try {
            JSONArray array = new JSONArray(raw);
            for (int i = 0; i < array.length(); i++) {
                JSONObject o = array.optJSONObject(i);
                if (o == null) continue;
                String name = o.optString("n", "");
                long seconds = o.optLong("s", 0);
                if (!TextUtils.isEmpty(name) && seconds != 0) list.add(new Entry(name, Math.max(-LIMIT, Math.min(LIMIT, seconds))));
            }
        } catch (Exception ignored) {
        }
        return list;
    }

    private static void write(List<Entry> list) {
        JSONArray array = new JSONArray();
        for (Entry entry : list) {
            try {
                JSONObject o = new JSONObject();
                o.put("n", entry.name);
                o.put("s", entry.seconds);
                array.put(o);
            } catch (Exception ignored) {
            }
        }
        Prefers.put(PREF, array.toString());
    }
}
