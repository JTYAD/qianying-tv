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
        float scale = getResources().getDisplayMetrics().scaledDensity;
        int textSize = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, DanmakuSetting.getTextSize(), getResources().getDisplayMetrics());
        paint.setTextSize(textSize);
        stroke.setTextSize(textSize);
        stroke.setStrokeWidth(Math.max(2f, textSize / 10f));
        lineHeight = (int) (textSize * 1.35f * DanmakuSetting.getLineSpacing());
        int topArea = Math.max(lineHeight, (int) (height * (DanmakuSetting.getArea() / 100f)));
        spawn(System.currentTimeMillis());
        drawScroll(canvas, width, topArea);
        drawFixed(canvas, width, height, topArea);
    }

    private void spawn(long now) {
        long position = lastPositionMs;
        if (baseTimeMs < 0) baseTimeMs = position;
        // 每一帧把已到时间的弹幕放出去（最多 4 条，避免瞬间刷屏）
        int spawned = 0;
        while (index < items.size() && items.get(index).time <= position && spawned < 4) {
            DanmakuItem item = items.get(index++);
            if (item.isScroll()) addScroll(item, now);
            else addFixed(item, now);
            spawned++;
        }
    }

    private void addScroll(DanmakuItem item, long now) {
        if (active.size() >= MAX_SCROLL_LINES) return;
        Active a = new Active();
        a.item = item;
        a.y = 0;
        a.x = getWidth();
        a.start = now;
        a.color = resolveColor(item.color);
        a.gradient = DanmakuSetting.getColorMode() == DanmakuSetting.COLOR_GRADIENT;
        a.duration = scrollDuration(a);
        active.add(a);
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
                it.remove();
                continue;
            }
            float progress = (float) elapsed / a.duration;
            String text = a.item.text;
            float textWidth = paint.measureText(text);
            float x = width - (width + textWidth) * progress;
            int line = pickLine(a);
            a.y = lineHeight * line + lineHeight;
            setupFill(a, x, textWidth);
            paint.setAlpha(alpha());
            canvas.drawText(text, x, a.y, paint);
        }
    }

    private int pickLine(Active a) {
        // 简单避让：按当前条目数取模，避免全挤在同一行
        int used = (int) (a.start % Math.max(1, MAX_SCROLL_LINES));
        return used;
    }

    private void drawFixed(Canvas canvas, int width, int height, int topArea) {
        long now = System.currentTimeMillis();
        Iterator<Active> it = fixed.iterator();
        int topIndex = 0, bottomIndex = 0;
        while (it.hasNext()) {
            Active a = it.next();
            long elapsed = now - a.start;
            if (elapsed > a.duration) {
                it.remove();
                continue;
            }
            String text = a.item.text;
            float textWidth = paint.measureText(text);
            float x = (width - textWidth) / 2f;
            float y;
            if (a.item.isTop()) {
                y = lineHeight * (topIndex + 1) + lineHeight;
                topIndex++;
            } else {
                y = height - lineHeight * (bottomIndex + 1);
                bottomIndex++;
            }
            setupFill(a, x, textWidth);
            paint.setAlpha(alpha());
            canvas.drawText(text, x, y, paint);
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
        private float x;
        private float y;
        private long start;
        private long duration;
    }
}
