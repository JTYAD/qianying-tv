package com.fongmi.android.tv.ui.dialog;

import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Window;
import android.view.WindowManager;
import android.view.LayoutInflater;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.DialogDanmakuMenuBinding;
import com.fongmi.android.tv.setting.DanmakuSetting;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/** 播放界面弹幕按钮点开的菜单：弹幕关闭/开启、重新加载弹幕、搜索弹幕、弹幕设置。 */
public class DanmakuMenuDialog extends DialogFragment {

    public interface Listener {

        void onToggleDanmaku();

        void onReloadDanmaku();

        void onSearchDanmaku();

        void onOpenDanmakuSetting();
    }

    private Listener listener;

    public static DanmakuMenuDialog create(Listener listener) {
        DanmakuMenuDialog dialog = new DanmakuMenuDialog();
        dialog.listener = listener;
        return dialog;
    }

    public void show(Fragment fragment) {
        show(fragment.getChildFragmentManager(), "danmaku_menu");
    }

    public void show(FragmentActivity activity) {
        show(activity.getSupportFragmentManager(), "danmaku_menu");
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        DialogDanmakuMenuBinding binding = DialogDanmakuMenuBinding.inflate(LayoutInflater.from(requireActivity()));
        binding.toggle.setText(DanmakuSetting.isEnabled() ? R.string.danmaku_toggle_off : R.string.danmaku_toggle_on);
        binding.toggle.setOnClickListener(view -> {
            if (listener != null) listener.onToggleDanmaku();
            dismiss();
        });
        binding.reload.setOnClickListener(view -> {
            if (listener != null) listener.onReloadDanmaku();
            dismiss();
        });
        binding.search.setOnClickListener(view -> {
            if (listener != null) listener.onSearchDanmaku();
            dismiss();
        });
        binding.setting.setOnClickListener(view -> {
            if (listener != null) listener.onOpenDanmakuSetting();
            dismiss();
        });
        // 2.3.6：行尾显示当前片名的时间偏移；点击直达设置面板并定位偏移滑杆（createForOffset）
        binding.offsetValue.setText(com.fongmi.android.tv.danmaku.DanmakuOffset.label(
                com.fongmi.android.tv.danmaku.DanmakuOffset.get(requireContext(), DanmakuSetting.getLastName())));
        binding.offset.setOnClickListener(view -> {
            DanmakuSettingDialog.createForOffset().show(getParentFragmentManager(), "danmaku_setting");
            dismiss();
        });
        binding.getRoot().setBackgroundResource(R.drawable.shape_danmaku_frost);
        com.fongmi.android.tv.ui.GlassUi.enhance(binding.getRoot());
        Dialog dialog = new GlassAlertBuilder(requireActivity())
                .setView(binding.getRoot())
                .create();
        if (dialog.getWindow() != null) dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        dialog.setOnShowListener(d -> {
            Window window = dialog.getWindow();
            if (window == null) return;
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            // 2.3.8：菜单收窄到 220dp（「时间偏移微调」行带 weight 会把 wrap_content 撑到整屏宽）
            window.setLayout(com.fongmi.android.tv.utils.ResUtil.dp2px(220), WindowManager.LayoutParams.WRAP_CONTENT);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) window.setBackgroundBlurRadius(com.fongmi.android.tv.utils.ResUtil.dp2px(20));
        });
        return dialog;
    }
}
