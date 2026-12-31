package com.fongmi.android.tv.ui.dialog;

import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.LinearLayoutCompat;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.FragmentManager;

import com.google.android.material.textview.MaterialTextView;

/**
 * 弹幕设置用的数值单选弹窗（帧率 / 加载超时）：纯代码浅色圆角卡片（#F0F0F2 / 24dp 圆角 / 19sp 大数字），
 * 选中项 #ADC2E9 蓝块 + #1A5FD6 蓝字，项间缩进细线，无标题；点选即写入并关闭。
 * TV：打开即聚焦当前档位，上下键切换、OK 确认。此弹窗独立于设置面板，不改变设置面板的磨砂背景。
 */
public final class DanmakuValuePicker extends DialogFragment {

    public interface Callback {

        void onPicked(int index);
    }

    private String[] items = new String[0];
    private int checked;
    private Callback callback;

    public static DanmakuValuePicker show(FragmentManager manager, String[] items, int checked, Callback callback) {
        DanmakuValuePicker picker = new DanmakuValuePicker();
        picker.items = items == null ? new String[0] : items;
        picker.checked = Math.max(0, Math.min(picker.items.length - 1, checked));
        picker.callback = callback;
        try {
            picker.show(manager, "danmaku_value_picker");
        } catch (Exception ignored) {
        }
        return picker;
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        Context context = requireActivity();
        float density = context.getResources().getDisplayMetrics().density;

        LinearLayoutCompat root = new LinearLayoutCompat(context);
        root.setOrientation(LinearLayoutCompat.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFFF0F0F2);
        bg.setCornerRadius(24f * density);
        root.setBackground(bg);
        int padV = Math.round(8f * density);
        root.setPadding(0, padV, 0, padV);

        MaterialTextView[] rows = new MaterialTextView[items.length];
        for (int i = 0; i < items.length; i++) {
            if (i > 0) root.addView(buildDivider(context, density));
            final int index = i;
            MaterialTextView row = new MaterialTextView(context);
            row.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            row.setGravity(Gravity.CENTER);
            row.setIncludeFontPadding(false);
            row.setText(items[i]);
            row.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 19);
            row.setTextColor(ColorStateList.valueOf(i == checked ? 0xFF1A5FD6 : 0xFF2B2F3A));
            row.setPadding(0, Math.round(16f * density), 0, Math.round(16f * density));
            row.setBackground(buildRowBackground(i == checked, density));
            row.setFocusable(true);
            row.setClickable(true);
            row.setOnClickListener(v -> pick(index));
            rows[i] = row;
            root.addView(row);
        }

        Dialog dialog = new Dialog(context);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(root);
        dialog.setCanceledOnTouchOutside(true);
        if (dialog.getWindow() != null) dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        dialog.setOnShowListener(d -> {
            Window window = dialog.getWindow();
            if (window != null) {
                WindowManager.LayoutParams params = window.getAttributes();
                params.width = Math.round(260f * density);
                params.height = WindowManager.LayoutParams.WRAP_CONTENT;
                params.gravity = Gravity.CENTER;
                window.setAttributes(params);
                window.setLayout(params.width, params.height);
            }
            if (rows.length > 0) {
                final MaterialTextView focus = rows[Math.max(0, Math.min(rows.length - 1, checked))];
                focus.post(focus::requestFocus);
            }
        });
        return dialog;
    }

    private void pick(int index) {
        if (callback != null) callback.onPicked(index);
        try {
            dismissAllowingStateLoss();
        } catch (Exception ignored) {
        }
    }

    private View buildDivider(Context context, float density) {
        View divider = new View(context);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Math.round(0.5f * density)));
        lp.setMarginStart(Math.round(20f * density));
        lp.setMarginEnd(Math.round(20f * density));
        divider.setLayoutParams(lp);
        divider.setBackgroundColor(0x1F000000);
        return divider;
    }

    private StateListDrawable buildRowBackground(boolean selected, float density) {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_focused}, fill(0xFFDCE5F7, density));
        states.addState(new int[]{}, selected ? fill(0xFFADC2E9, density) : fill(0x00000000, density));
        return states;
    }

    private GradientDrawable fill(int color, float density) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(14f * density);
        return shape;
    }
}
