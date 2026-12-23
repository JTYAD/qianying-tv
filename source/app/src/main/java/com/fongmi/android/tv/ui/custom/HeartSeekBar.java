package com.fongmi.android.tv.ui.custom;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import androidx.annotation.Nullable;

/**
 * 迷你「小爱心」滑动调节钮：替代占位的长滑块。
 * 按住小爱心左右滑动即可调值（长按约 0.3s 后进入拖动，拖动时爱心略微放大并高亮）；
 * 横向 1dp 对应固定行程，拖得越远变化越快，整个控件只占 26dp。
 */
public class HeartSeekBar extends View {

    public interface OnValueChanged {

        void onValueChanged(float value);
    }

    private static final float TRAVEL_DP = 120f; // 从最小值到最大值需要的横向行程

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path heart = new Path();
    private final int touchSlop;
    private final float density;

    private float min, max, step = 1f, value;
    private float downX, startValue;
    private boolean dragging, longPressed;
    private int longPressId;
    private OnValueChanged listener;
    private final Runnable longPress = new Runnable() {
        @Override
        public void run() {
            longPressed = true;
            dragging = true;
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            invalidate();
        }
    };

    public HeartSeekBar(Context context) {
        this(context, null);
    }

    public HeartSeekBar(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        density = getResources().getDisplayMetrics().density;
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        fill.setStyle(Paint.Style.FILL);
        glow.setStyle(Paint.Style.FILL);
        setClickable(true);
        setFocusable(true);
    }

    public void setRange(float min, float max, float step) {
        this.min = min;
        this.max = max;
        this.step = Math.max(step, 0.0001f);
        invalidate();
    }

    public void setValue(float value) {
        this.value = clamp(value);
        invalidate();
    }

    public float getValue() {
        return value;
    }

    public void setOnValueChanged(OnValueChanged listener) {
        this.listener = listener;
    }

    private float clamp(float v) {
        if (v < min) v = min;
        if (v > max) v = max;
        return Math.round(v / step) * step;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int size = Math.round(26 * density);
        setMeasuredDimension(resolveSize(size, widthMeasureSpec), resolveSize(size, heightMeasureSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        float scale = (dragging ? 1.18f : 1f);
        float cx = w / 2f, cy = h / 2f;
        float size = Math.min(w, h) * 0.82f * scale;

        // 柔光底
        glow.setShader(new RadialGradient(cx, cy, size * 0.85f,
                dragging ? 0x66FF6B9D : 0x33FF6B9D, Color.TRANSPARENT, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, size * 0.85f, glow);

        buildHeart(cx, cy, size);
        fill.setShader(null);
        fill.setColor(dragging ? 0xFFFF5C8A : 0xFFFF8FB1);
        canvas.drawPath(heart, fill);
        // 左上高光小点
        fill.setColor(0x66FFFFFF);
        canvas.drawCircle(cx - size * 0.16f, cy - size * 0.12f, size * 0.08f, fill);
    }

    /** 用两个半圆 + 尖底画一颗标准爱心，整体以 (cx, cy) 为中心，高约 size。 */
    private void buildHeart(float cx, float cy, float size) {
        heart.reset();
        float r = size * 0.26f;      // 两个瓣的半径
        float top = cy - size * 0.30f;
        float leftX = cx - r;
        float rightX = cx + r;
        float bottomY = cy + size * 0.46f;

        heart.moveTo(cx, bottomY);
        heart.cubicTo(cx - size * 0.52f, cy + size * 0.06f, cx - size * 0.46f, top - r * 0.35f, leftX, top);
        heart.cubicTo(cx - size * 0.10f, top - r * 0.95f, cx, top - r * 0.35f, cx, top + r * 0.35f);
        heart.cubicTo(cx, top - r * 0.35f, cx + size * 0.10f, top - r * 0.95f, rightX, top);
        heart.cubicTo(cx + size * 0.46f, top - r * 0.35f, cx + size * 0.52f, cy + size * 0.06f, cx, bottomY);
        heart.close();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = event.getX();
                startValue = value;
                dragging = false;
                longPressed = false;
                postDelayed(longPress, 300);
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            case MotionEvent.ACTION_MOVE:
                float dx = event.getX() - downX;
                if (!dragging && Math.abs(dx) > touchSlop) {
                    // 直接横向滑动也算数（不必等长按），先按住再滑更顺手
                    dragging = true;
                    removeCallbacks(longPress);
                }
                if (dragging) {
                    float span = max - min;
                    float delta = dx / (TRAVEL_DP * density) * span;
                    float next = clamp(startValue + delta);
                    if (next != value) {
                        value = next;
                        if (listener != null) listener.onValueChanged(value);
                        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    }
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                removeCallbacks(longPress);
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
                if (!dragging && !longPressed) {
                    // 单击：小幅 +1 步，方便点按微调
                    float next = clamp(value + step);
                    if (next != value) {
                        value = next;
                        if (listener != null) listener.onValueChanged(value);
                    }
                }
                dragging = false;
                longPressed = false;
                invalidate();
                return true;
        }
        return super.onTouchEvent(event);
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(longPress);
        super.onDetachedFromWindow();
    }
}
