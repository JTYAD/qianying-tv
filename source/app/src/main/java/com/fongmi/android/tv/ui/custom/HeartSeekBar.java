package com.fongmi.android.tv.ui.custom;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import androidx.annotation.Nullable;

/**
 * 「横线穿过小爱心」的滑动调节条：一条细横线（已选区高亮）+ 线上跑的 22dp 小爱心。
 * 按住爱心左右滑动（或直接点/滑到横线上任意位置）即可调值，拖动时爱心略微放大并震动反馈。
 */
public class HeartSeekBar extends View {

    public interface OnValueChanged {

        void onValueChanged(float value);
    }

    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint active = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path heart = new Path();
    private final int touchSlop;
    private final float density;

    private float min, max, step = 1f, value;
    /** 2.3.6：遥控器左右键「短按一次」的步长（0 = 沿用默认 5% 量程）；时间偏移滑杆传 1 秒。 */
    private float keyStep;
    private float heartX, downX;
    private boolean dragging;
    private OnValueChanged listener;
    private final Paint focusRing = new Paint(Paint.ANTI_ALIAS_FLAG);

    public HeartSeekBar(Context context) {
        this(context, null);
    }

    public HeartSeekBar(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        density = getResources().getDisplayMetrics().density;
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        track.setStyle(Paint.Style.STROKE);
        track.setStrokeCap(Paint.Cap.ROUND);
        track.setStrokeWidth(3f * density);
        track.setColor(0x66FFFFFF);
        active.setStyle(Paint.Style.STROKE);
        active.setStrokeCap(Paint.Cap.ROUND);
        active.setStrokeWidth(3f * density);
        active.setColor(0xFFFF8FB1);
        fill.setStyle(Paint.Style.FILL);
        glow.setStyle(Paint.Style.FILL);
        focusRing.setStyle(Paint.Style.STROKE);
        focusRing.setStrokeWidth(2f * density);
        focusRing.setColor(0xEEFFFFFF);
        setClickable(true);
        setFocusable(true);
        setFocusableInTouchMode(false);
    }

    @Override
    protected void drawableStateChanged() {
        super.drawableStateChanged();
        invalidate();
    }

    @Override
    public boolean isFocused() {
        return super.isFocused();
    }

    /** 2.3.6：设遥控器左右键短按步长（0 = 自动 5% 量程）。时间偏移滑杆用 1 秒微调。 */
    public void setKeyStep(float keyStep) {
        this.keyStep = Math.max(0f, keyStep);
    }

    /** 遥控器：左右键（或确认键 +1 步）调值；上下键交给系统换焦点。长按时按键重复事件带 repeatCount，按倍数加速。 */
    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
            stepBy(keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : -1, keyDelta(event.getRepeatCount()));
        } else if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER) {
            stepBy(1, keyDelta(0));
        } else {
            return super.onKeyDown(keyCode, event);
        }
        return true;
    }

    /** 按键步长：设了 keyStep 时短按 1×、长按 2×（repeat≥4）/ 5×（repeat≥10）；没设时走 5% 量程。 */
    private float keyDelta(int repeatCount) {
        if (keyStep > 0) {
            float mult = repeatCount >= 10 ? 5f : repeatCount >= 4 ? 2f : 1f;
            return keyStep * mult;
        }
        float span = max - min;
        return Math.max(step, span * 0.05f);
    }

    /** 一次按键按 delta 步进（clamp 到量程并按 step 对齐），长按连续走。 */
    private void stepBy(int direction, float delta) {
        float next = clamp(value + direction * delta);
        if (next == value) return;
        value = next;
        if (listener != null) listener.onValueChanged(value);
        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        invalidate();
    }

    /** 焦点态：横线整条变亮 + 爱心放大，告诉遥控器用户当前选中了这一条。 */
    private boolean focused() {
        return isFocused() || isSelected();
    }

    public void setRange(float min, float max, float step) {
        this.min = min;
        this.max = max;
        this.step = Math.max(step, 0.0001f);
        this.value = clamp(this.value);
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
        int height = Math.round(30 * density);
        int width = MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.UNSPECIFIED ? Math.round(240 * density) : MeasureSpec.getSize(widthMeasureSpec);
        setMeasuredDimension(width, resolveSize(height, heightMeasureSpec));
    }

    private float padding() {
        // 爱心半径 + 一点余量，保证贴到两端时爱心不出界
        return 12f * density;
    }

    private float fraction() {
        if (max <= min) return 0f;
        return (value - min) / (max - min);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        float cy = h / 2f;
        float pad = padding();
        float startX = pad, endX = Math.max(pad + 1, w - pad);
        float usable = endX - startX;
        heartX = startX + usable * Math.max(0f, Math.min(1f, fraction()));
        boolean focus = focused();
        float scale = dragging ? 1.16f : (focus ? 1.12f : 1f);
        float size = 22f * density * scale;

        // 轨道横线（贯穿爱心）；焦点态整条提亮 + 外圈描白
        if (focus) canvas.drawLine(startX, cy, endX, cy, focusRing);
        canvas.drawLine(startX, cy, endX, cy, focus ? active : track);
        canvas.drawLine(startX, cy, heartX, cy, active);
        if (focus) canvas.drawCircle(heartX, cy, size * 0.72f, focusRing);

        // 柔光 + 爱心
        glow.setShader(new RadialGradient(heartX, cy, size * 0.8f,
                dragging ? 0x66FF6B9D : 0x33FF6B9D, Color.TRANSPARENT, Shader.TileMode.CLAMP));
        canvas.drawCircle(heartX, cy, size * 0.8f, glow);
        buildHeart(heartX, cy, size);
        fill.setShader(null);
        fill.setColor(dragging ? 0xFFFF5C8A : 0xFFFF8FB1);
        canvas.drawPath(heart, fill);
        fill.setColor(0x66FFFFFF);
        canvas.drawCircle(heartX - size * 0.13f, cy - size * 0.12f, size * 0.07f, fill);
    }

    /** 两个半圆瓣 + 尖底的标准爱心，以 (cx, cy) 为中心、高约 size。 */
    private void buildHeart(float cx, float cy, float size) {
        heart.reset();
        float r = size * 0.26f;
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

    private void updateByTouch(float x) {
        float pad = padding();
        float usable = Math.max(1f, getWidth() - pad * 2);
        float fraction = (x - pad) / usable;
        fraction = Math.max(0f, Math.min(1f, fraction));
        float next = clamp(min + (max - min) * fraction);
        if (next != value) {
            value = next;
            if (listener != null) listener.onValueChanged(value);
            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = event.getX();
                // 按在爱心附近就直接进入拖动；点横线其它位置也能直接跳过去调值
                dragging = Math.abs(downX - heartX) <= 16 * density;
                if (!dragging) {
                    dragging = true;
                    updateByTouch(downX);
                    invalidate();
                }
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            case MotionEvent.ACTION_MOVE:
                if (dragging) {
                    updateByTouch(event.getX());
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
                dragging = false;
                invalidate();
                return true;
        }
        return super.onTouchEvent(event);
    }
}
