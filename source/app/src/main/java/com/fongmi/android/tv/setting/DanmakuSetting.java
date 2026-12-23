package com.fongmi.android.tv.setting;

import android.text.TextUtils;

import com.github.catvod.utils.Prefers;

/** 弹幕设置：开关、颜色、字号/行距/透明度/速度/区域/帧率/跟随倍速、搜索接口与服务类型。 */
public class DanmakuSetting {

    public static final int SERVICE_AUTO = 0;
    public static final int SERVICE_SEARCH_API = 1;
    public static final int SERVICE_DANDANPLAY = 2;
    public static final int SERVICE_LOGVAR = 3;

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

    /** 搜索接口（支持 {name}/{episode} 占位符；留空则用配置里的 danmaku）。 */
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

    public static int getService() {
        return Math.clamp(Prefers.getInt("danmaku_service", 0), 0, 3);
    }

    public static void putService(int service) {
        Prefers.put("danmaku_service", Math.clamp(service, 0, 3));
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

    public static String serviceName(int service) {
        return switch (service) {
            case SERVICE_SEARCH_API -> "搜索接口";
            case SERVICE_DANDANPLAY -> "弹弹Play v2";
            case SERVICE_LOGVAR -> "LogVar 兼容";
            default -> "自动";
        };
    }

    public static String apiLabel() {
        String name = getName();
        if (!TextUtils.isEmpty(name)) return name;
        String api = getApi();
        return TextUtils.isEmpty(api) ? serviceName(getService()) : api;
    }
}
