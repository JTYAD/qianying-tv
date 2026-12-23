package com.fongmi.android.tv.danmaku;

/** 一条弹幕：时间(ms)、文本、显示模式(1 滚动 / 4 底部 / 5 顶部)、颜色、字号(相对值)。 */
public class DanmakuItem implements Comparable<DanmakuItem> {

    public static final int MODE_SCROLL = 1;
    public static final int MODE_BOTTOM = 4;
    public static final int MODE_TOP = 5;

    public final long time;
    public final String text;
    public final int mode;
    public final int color;
    public final float size;

    public DanmakuItem(long time, String text, int mode, int color, float size) {
        this.time = time;
        this.text = text == null ? "" : text;
        this.mode = mode <= 0 ? MODE_SCROLL : mode;
        this.color = color == 0 ? 0xFFFFFFFF : (0xFF000000 | color);
        this.size = size <= 0 ? 25f : size;
    }

    public boolean isScroll() {
        return mode == MODE_SCROLL || mode == 2 || mode == 3;
    }

    public boolean isTop() {
        return mode == MODE_TOP || mode == 6;
    }

    public boolean isBottom() {
        return mode == MODE_BOTTOM;
    }

    @Override
    public int compareTo(DanmakuItem other) {
        return Long.compare(time, other.time);
    }
}
