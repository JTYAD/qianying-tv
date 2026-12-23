package com.fongmi.android.tv.ui.dialog;

import android.app.Dialog;
import android.os.Bundle;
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
        return new MaterialAlertDialogBuilder(requireActivity())
                .setView(binding.getRoot())
                .create();
    }
}
