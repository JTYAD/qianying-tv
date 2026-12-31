package com.fongmi.android.tv.ui.dialog;

import android.app.Dialog;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;
import android.widget.ListView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.FragmentManager;

/**
 * 弹幕设置用的数值单选弹窗（帧率 / 加载超时）：
 * 复用「添加弹幕接口」的玻璃样式弹窗（GlassAlertBuilder 单选项列表），无标题、点选即写入并关闭；
 * TV 打开后聚焦当前档位，上下键切换、OK 确认。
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

    @Override
    public void onStart() {
        super.onStart();
        // 尺寸收小：默认 Material 单选列表弹窗在半屏宽（413dp），这里固定 240dp 宽、高度自适应
        Dialog dialog = getDialog();
        if (dialog != null && dialog.getWindow() != null) {
            dialog.getWindow().setLayout(com.fongmi.android.tv.utils.ResUtil.dp2px(240), WindowManager.LayoutParams.WRAP_CONTENT);
        }
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        AlertDialog dialog = new GlassAlertBuilder(requireActivity())
                .setSingleChoiceItems(items, checked, (d, which) -> {
                    if (callback != null) callback.onPicked(which);
                    d.dismiss();
                })
                .create();
        dialog.setOnShowListener(d -> {
            ListView list = dialog.getListView();
            if (list == null) return;
            list.post(() -> {
                if (list.getChildCount() <= 0) return;
                View child = list.getChildAt(Math.max(0, Math.min(checked, list.getChildCount() - 1) - list.getFirstVisiblePosition()));
                if (child != null) child.requestFocus();
            });
        });
        return dialog;
    }
}
