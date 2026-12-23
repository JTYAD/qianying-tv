package com.fongmi.android.tv.danmaku;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;

import androidx.annotation.Nullable;

import com.fongmi.android.tv.setting.DanmakuSetting;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * 弹幕渲染层：盖在播放器上，按当前播放位置把弹幕画成滚动 / 顶部 / 底部三种。
 * 不依赖第三方库：所有条目自己排轨道、自己算 x 坐标。
 */
public class DanmakuView extends View {

    private static final int MAX_SCROLL_LINES = 12;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Random random = new Random();
    private final List<DanmakuItem> items = new ArrayList<>();
    private final List<Active> active = new ArrayList<>();
    private final List<Active> fixed = new ArrayList<>();
    private final List<DanmakuItem> pending = new ArrayList<>();
    private final Active[] tracks = new Active[MAX_SCROLL_LINES];
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            invalidate();
            handler.postDelayed(this, frameDelay());
        }
    };
    private int lineHeight;
    private long lastPositionMs;
    private long baseTimeMs;
    private int index;
    private float speedMultiplier = 1f;
    private boolean attached;

    public DanmakuView(Context context) {
        this(context, null);
    }

    public DanmakuView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        stroke.setStyle(Paint.Style.STROKE);
        setLayerType(LAYER_TYPE_HARDWARE, null);
        setBackgroundColor(Color.TRANSPARENT);
    }

    private int frameDelay() {
        int fps = DanmakuSetting.getFps();
        return Math.max(8, 1000 / Math.max(15, fps));
    }

    /** 载入弹幕：替换全部条目并回到开头。 */
    public void setItems(List<DanmakuItem> list) {
        items.clear();
        active.clear();
        fixed.clear();
        pending.clear();
        clearTracks();
        index = 0;
        if (list != null) items.addAll(list);
        invalidate();
    }

    public int getCount() {
        return items.size();
    }

    public void setSpeedMultiplier(float multiplier) {
        this.speedMultiplier = Math.max(0.1f, multiplier);
    }

    /** 跟随播放进度：位置跳变（拖动进度条）时清空并重新对齐。 */
    public void seek(long positionMs) {
        active.clear();
        fixed.clear();
        pending.clear();
        clearTracks();
        baseTimeMs = positionMs;
        lastPositionMs = positionMs;
        index = 0;
        while (index < items.size() && items.get(index).time < positionMs) index++;
        invalidate();
    }

    public void sync(long positionMs) {
        lastPositionMs = positionMs;
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        attached = true;
        handler.post(ticker);
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        attached = false;
        handler.removeCallbacks(ticker);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (!DanmakuSetting.isEnabled()) return;
        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0) return;
        int textSize = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, DanmakuSetting.getTextSize(), getResources().getDisplayMetrics());
        paint.setTextSize(textSize);
        stroke.setTextSize(textSize);
        stroke.setStrokeWidth(Math.max(2f, textSize / 10f));
        lineHeight = (int) (textSize * 1.35f * DanmakuSetting.getLineSpacing());
        // 显示区域：占屏幕高度百分比，至少保留一行；滚动弹幕只在这个区域内排轨道
        int topArea = Math.max(lineHeight, (int) (height * (DanmakuSetting.getArea() / 100f)));
        long now = System.currentTimeMillis();
        spawn(now);
        drawScroll(canvas, width, topArea);
        drawFixed(canvas, width, height, topArea);
    }

    private void clearTracks() {
        for (int i = 0; i < tracks.length; i++) tracks[i] = null;
    }

    /** 当前显示区域内可排的滚动轨道数（显示区域越小，轨道越少，弹幕不会越界）。 */
    private int trackCount(int topArea) {
        return Math.max(1, Math.min(MAX_SCROLL_LINES, topArea / Math.max(1, lineHeight)));
    }

    private void spawn(long now) {
        long position = lastPositionMs;
        if (baseTimeMs < 0) baseTimeMs = position;
        // 到时间的弹幕先进待发队列（每帧最多 6 条）
        int pulled = 0;
        while (index < items.size() && items.get(index).time <= position && pulled < 6) {
            pending.add(items.get(index++));
            pulled++;
        }
        while (pending.size() > 60) pending.remove(0);
        // 再按轨道空闲情况放出去；放不下的留在队列里等下一帧，绝不叠在一起
        Iterator<DanmakuItem> it = pending.iterator();
        while (it.hasNext()) {
            DanmakuItem item = it.next();
            if (item.isScroll()) {
                if (active.size() >= MAX_SCROLL_LINES || addScroll(item, now)) it.remove();
            } else {
                if (fixed.size() >= 4) break;
                addFixed(item, now);
                it.remove();
            }
        }
    }

    /** 找一条空闲轨道放滚动弹幕；没有空闲轨道返回 false（留待下一帧）。 */
    private boolean addScroll(DanmakuItem item, long now) {
        int width = getWidth();
        if (width <= 0) return false;
        int count = trackCount(Math.max(lineHeight, (int) (getHeight() * (DanmakuSetting.getArea() / 100f))));
        float gap = 28f * getResources().getDisplayMetrics().density;
        int track = -1;
        for (int i = 0; i < count; i++) {
            Active last = tracks[i];
            if (last == null) {
                track = i;
                break;
            }
            long elapsed = now - last.start;
            // 上一条已完全进屏（尾巴离开右边缘 + 间距）→ 这条轨道可用
            float tailX = last.x + last.width;
            if (elapsed > last.duration || tailX + gap <= width) {
                track = i;
                break;
            }
        }
        if (track < 0) return false;
        Active a = new Active();
        a.item = item;
        a.track = track;
        a.width = paint.measureText(item.text);
        a.x = width;
        a.y = lineHeight * track + lineHeight;
        a.start = now;
        a.color = resolveColor(item.color);
        a.gradient = DanmakuSetting.getColorMode() == DanmakuSetting.COLOR_GRADIENT;
        a.duration = scrollDuration(a);
        tracks[track] = a;
        active.add(a);
        return true;
    }

    private long scrollDuration(Active a) {
        float speed = DanmakuSetting.getSpeed() * (DanmakuSetting.isFollowSpeed() ? speedMultiplier : 1f);
        float base = Math.max(3f, 9f / Math.max(0.3f, speed));
        return (long) (base * 1000);
    }

    private void addFixed(DanmakuItem item, long now) {
        if (fixed.size() >= 4) return;
        Active a = new Active();
        a.item = item;
        a.pinned = true;
        a.start = now;
        a.color = resolveColor(item.color);
        a.duration = 5000;
        fixed.add(a);
    }

    private int resolveColor(int original) {
        int mode = DanmakuSetting.getColorMode();
        if (mode == DanmakuSetting.COLOR_DEFAULT) return original;
        if (mode == DanmakuSetting.COLOR_FIXED) return DanmakuSetting.getColor();
        if (mode == DanmakuSetting.COLOR_RANDOM) return DanmakuSetting.COLORS[random.nextInt(DanmakuSetting.COLORS.length)];
        return original; // 渐变色在绘制时处理
    }

    private void drawScroll(Canvas canvas, int width, int topArea) {
        long now = System.currentTimeMillis();
        Iterator<Active> it = active.iterator();
        while (it.hasNext()) {
            Active a = it.next();
            long elapsed = now - a.start;
            if (elapsed > a.duration) {
                if (a.track >= 0 && a.track < tracks.length && tracks[a.track] == a) tracks[a.track] = null;
                it.remove();
                continue;
            }
            float progress = (float) elapsed / a.duration;
            float x = width - (width + a.width) * progress;
            a.x = x;
            setupFill(a, x, a.width);
            paint.setAlpha(alpha());
            canvas.drawText(a.item.text, x, a.y, paint);
        }
    }

    private void drawFixed(Canvas canvas, int width, int height, int topArea) {
        long now = System.currentTimeMillis();
        int topLines = trackCount(topArea);
        int bottomLines = Math.max(1, (height - topArea) / Math.max(1, lineHeight));
        Iterator<Active> it = fixed.iterator();
        int topIndex = 0, bottomIndex = 0;
        while (it.hasNext()) {
            Active a = it.next();
            long elapsed = now - a.start;
            if (elapsed > a.duration) {
                it.remove();
                continue;
            }
            float textWidth = paint.measureText(a.item.text);
            float x = (width - textWidth) / 2f;
            float y;
            if (a.item.isTop()) {
                if (topIndex >= topLines) continue;
                y = lineHeight * topIndex + lineHeight;
                topIndex++;
            } else {
                if (bottomIndex >= bottomLines) continue;
                y = height - lineHeight * bottomIndex;
                bottomIndex++;
            }
            setupFill(a, x, textWidth);
            paint.setAlpha(alpha());
            canvas.drawText(a.item.text, x, y, paint);
        }
    }

    private void setupFill(Active a, float x, float textWidth) {
        if (DanmakuSetting.getColorMode() == DanmakuSetting.COLOR_GRADIENT) {
            int c1 = DanmakuSetting.COLORS[random.nextInt(DanmakuSetting.COLORS.length)];
            int c2 = DanmakuSetting.COLORS[random.nextInt(DanmakuSetting.COLORS.length)];
            paint.setShader(new LinearGradient(x, 0, x + textWidth, 0, c1, c2, Shader.TileMode.CLAMP));
        } else {
            paint.setShader(null);
            paint.setColor(a.color);
        }
        paint.setStrokeWidth(0);
        paint.setStyle(Paint.Style.FILL);
    }

    private int alpha() {
        return Math.round(255f * DanmakuSetting.getAlpha() / 100f);
    }

    private static class Active {

        private DanmakuItem item;
        private int color;
        private boolean gradient;
        private boolean pinned;
        private int track = -1;
        private float x;
        private float y;
        private float width;
        private long start;
        private long duration;
    }
}
