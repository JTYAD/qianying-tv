package com.fongmi.android.tv.setting;

import android.text.TextUtils;

import com.fongmi.android.tv.App;
import java.util.ArrayList;
import java.util.List;

import com.github.catvod.utils.Prefers;

/** 弹幕设置：开关、颜色、字号/行距/透明度/速度/区域/帧率/跟随倍速、搜索接口与服务类型。 */
public class DanmakuSetting {

    public static final int COLOR_DEFAULT = 0;
    public static final int COLOR_RANDOM = 1;
    public static final int COLOR_FIXED = 2;
    public static final int COLOR_GRADIENT = 3;

    /** 可选颜色：白、黄、青、粉、紫、淡紫、青绿、橙、红。 */
    public static final int[] COLORS = {0xFFFFFFFF, 0xFFFFE94D, 0xFF4DD8FF, 0xFFFF87B2, 0xFF9E8CFF, 0xFFD9CCFF, 0xFF3ED6C4, 0xFFFFA64D, 0xFFFF6B6B};
    public static final int[] FPS = {30, 60, 90, 120};

    public static boolean isEnabled() {
        return Prefers.getBoolean("danmaku_enabled", true);
    }

    public static void putEnabled(boolean enabled) {
        Prefers.put("danmaku_enabled", enabled);
    }

    public static boolean isAuto() {
        return Prefers.getBoolean("danmaku_auto", true);
    }

    public static void putAuto(boolean auto) {
        Prefers.put("danmaku_auto", auto);
    }

    public static boolean isSpiderFirst() {
        return Prefers.getBoolean("danmaku_spider_first", false);
    }

    public static void putSpiderFirst(boolean first) {
        Prefers.put("danmaku_spider_first", first);
    }

    /** 单条搜索接口地址（旧字段，保留兼容；新代码用 apiList）。 */
    public static String getApi() {
        return Prefers.getString("danmaku_api", "");
    }

    public static void putApi(String url) {
        Prefers.put("danmaku_api", url == null ? "" : url.trim());
    }

    /** 自定义接口名称（显示用，可留空）。 */
    public static String getName() {
        return Prefers.getString("danmaku_api_name", "");
    }

    public static void putName(String name) {
        Prefers.put("danmaku_api_name", name == null ? "" : name.trim());
    }

    /** 多接口列表：每行「名称|地址」，存在 Prefers 的 danmaku_api_list 里。 */
    public static List<ApiItem> getApiList() {
        List<ApiItem> list = new ArrayList<>();
        String raw = Prefers.getString("danmaku_api_list", "");
        if (TextUtils.isEmpty(raw)) {
            // 首次升级：把旧单条接口迁进列表
            String legacy = getApi();
            if (!TextUtils.isEmpty(legacy)) {
                list.add(new ApiItem(getName(), legacy));
                saveApiList(list);
            }
            return list;
        }
        for (String line : raw.split("\n")) {
            if (TextUtils.isEmpty(line) || !line.contains("|")) continue;
            int idx = line.indexOf('|');
            list.add(new ApiItem(normalizeName(line.substring(0, idx)), line.substring(idx + 1)));
        }
        return list;
    }

    public static void saveApiList(List<ApiItem> list) {
        StringBuilder sb = new StringBuilder();
        for (ApiItem item : list) {
            if (item == null || TextUtils.isEmpty(item.url)) continue;
            if (sb.length() > 0) sb.append("\n");
            String name = item.name == null ? "" : item.name.replace("|", " ").replace("\n", " ");
            sb.append(name).append('|').append(item.url.replace("\n", " "));
        }
        Prefers.put("danmaku_api_list", sb.toString());
    }

    /** 接口列表变化的监听（手机网页推送后，打开着的弹幕设置面板要能立刻刷新出来）。 */
    private static final List<Runnable> LISTENERS = new java.util.concurrent.CopyOnWriteArrayList<>();

    public static void addListener(Runnable listener) {
        if (listener != null && !LISTENERS.contains(listener)) LISTENERS.add(listener);
    }

    public static void removeListener(Runnable listener) {
        LISTENERS.remove(listener);
    }

    private static void notifyApiChanged() {
        for (Runnable listener : LISTENERS) App.post(listener);
    }

    public static void addApi(String name, String url) {
        if (TextUtils.isEmpty(url)) return;
        List<ApiItem> list = getApiList();
        list.add(new ApiItem(TextUtils.isEmpty(name) ? "" : name.trim(), url.trim()));
        saveApiList(list);
        notifyApiChanged();
    }

    /**
     * 自动编号名（「接口 1」「接口 2」…）不落盘保存，一律留空，显示时按当前顺序重新编号 ——
     * 以前把自动名存下来，删一条再加一条就会出现两个「接口 2」。
     */
    private static String normalizeName(String name) {
        if (name == null) return "";
        String value = name.trim();
        if (value.matches("接口\\s*\\d*")) return "";
        return value;
    }

    public static void removeApi(int index) {
        List<ApiItem> list = getApiList();
        if (index < 0 || index >= list.size()) return;
        list.remove(index);
        saveApiList(list);
    }

    public static class ApiItem {

        public String name;
        public String url;

        public ApiItem(String name, String url) {
            this.name = name;
            this.url = url;
        }
    }

    public static String getDandanAppId() {
        return Prefers.getString("danmaku_dandan_id", "dandanplay");
    }

    public static String getDandanSecret() {
        return Prefers.getString("danmaku_dandan_secret", "dandanplay");
    }

    public static int getColorMode() {
        return Math.clamp(Prefers.getInt("danmaku_color_mode", 0), 0, 3);
    }

    public static void putColorMode(int mode) {
        Prefers.put("danmaku_color_mode", Math.clamp(mode, 0, 3));
    }

    public static int getColor() {
        return Prefers.getInt("danmaku_color", 0xFFFFFFFF);
    }

    public static void putColor(int color) {
        Prefers.put("danmaku_color", color);
    }

    public static int getTextSize() {
        return Math.clamp(Prefers.getInt("danmaku_text_size", 18), 10, 40);
    }

    public static void putTextSize(int size) {
        Prefers.put("danmaku_text_size", Math.clamp(size, 10, 40));
    }

    public static float getLineSpacing() {
        return Math.clamp(Prefers.getFloat("danmaku_line_spacing", 1.0f), 0.8f, 2.0f);
    }

    public static void putLineSpacing(float spacing) {
        Prefers.put("danmaku_line_spacing", (double) Math.clamp(spacing, 0.8f, 2.0f));
    }

    public static int getAlpha() {
        return Math.clamp(Prefers.getInt("danmaku_alpha", 100), 10, 100);
    }

    public static void putAlpha(int alpha) {
        Prefers.put("danmaku_alpha", Math.clamp(alpha, 10, 100));
    }

    public static float getSpeed() {
        return Math.clamp(Prefers.getFloat("danmaku_speed", 0.7f), 0.3f, 2.0f);
    }

    public static void putSpeed(float speed) {
        Prefers.put("danmaku_speed", (double) Math.clamp(speed, 0.3f, 2.0f));
    }

    public static int getArea() {
        return Math.clamp(Prefers.getInt("danmaku_area", 50), 10, 100);
    }

    public static void putArea(int area) {
        Prefers.put("danmaku_area", Math.clamp(area, 10, 100));
    }

    public static int getFps() {
        return Math.clamp(Prefers.getInt("danmaku_fps", 60), 15, 120);
    }

    public static void putFps(int fps) {
        Prefers.put("danmaku_fps", Math.clamp(fps, 15, 120));
    }

    public static boolean isFollowSpeed() {
        return Prefers.getBoolean("danmaku_follow_speed", true);
    }

    public static void putFollowSpeed(boolean follow) {
        Prefers.put("danmaku_follow_speed", follow);
    }

    /** 最近一次自动加载弹幕用的片名/集数：弹幕设置面板「检测」时拿真实片名去试接口，比写死的样例更准。 */
    public static void putLastQuery(String name, String episode) {
        Prefers.put("danmaku_last_name", name == null ? "" : name);
        Prefers.put("danmaku_last_episode", episode == null ? "" : episode);
    }

    public static String getLastName() {
        return Prefers.getString("danmaku_last_name", "");
    }

    public static String getLastEpisode() {
        return Prefers.getString("danmaku_last_episode", "");
    }

    public static void reset() {
        putColorMode(0);
        putColor(0xFFFFFFFF);
        putTextSize(18);
        putLineSpacing(1.0f);
        putAlpha(100);
        putSpeed(0.7f);
        putArea(50);
        putFps(60);
        putFollowSpeed(true);
    }

    public static String colorModeName() {
        return switch (getColorMode()) {
            case COLOR_RANDOM -> "随机";
            case COLOR_FIXED -> "固定颜色";
            case COLOR_GRADIENT -> "渐变色";
            default -> "默认";
        };
    }

    /** 简短描述：自动开 → 自动采集；关 → 用填写的 N 个搜索接口。 */
    public static String apiLabel() {
        if (isAuto()) return "自动采集（搜索接口 + 弹弹Play）";
        int count = getApiList().size();
        return count == 0 ? "未设置搜索接口" : "搜索接口 × " + count;
    }
}
