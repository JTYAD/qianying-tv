package com.fongmi.android.tv.ui.dialog;

import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.DialogFragment;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.VersionUpdater;
import com.fongmi.android.tv.utils.ResUtil;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.List;

/** 「发现新版本」卡片：显示新版本号 + 更新内容，底部两个选项：忽略 / 下载新版本。 */
public class VersionUpdateDialog extends DialogFragment {

    public interface Callback {

        void onIgnore();

        void onDownload();
    }

    private static final String ARG_VERSION = "version";
    private static final String ARG_NOTES = "notes";

    private Callback callback;
    private TextView actionButton, ignoreButton, desc, status;

    public static VersionUpdateDialog create(String version, List<String> notes, Callback callback) {
        VersionUpdateDialog dialog = new VersionUpdateDialog();
        Bundle args = new Bundle();
        args.putString(ARG_VERSION, version);
        StringBuilder sb = new StringBuilder();
        for (String note : notes) sb.append("• ").append(note).append('\n');
        args.putString(ARG_NOTES, sb.toString().trim());
        dialog.setArguments(args);
        dialog.callback = callback;
        return dialog;
    }

    public void setProgress(int percent) {
        if (status == null) return;
        status.setVisibility(View.VISIBLE);
        // 状态行显示「正在下载 45%」；按钮只显示「正在下载」（不带 %d%%）
        status.setText(getString(R.string.version_downloading, percent));
        if (actionButton != null) {
            actionButton.setText(R.string.version_downloading_btn);
            actionButton.setEnabled(false);
        }
    }

    public void setReady() {
        if (status != null) status.setText(R.string.version_install);
        if (actionButton != null) {
            actionButton.setText(R.string.version_install);
            actionButton.setEnabled(true);
        }
    }

    public void setFailed(String msg) {
        if (status != null) {
            status.setVisibility(View.VISIBLE);
            status.setText(getString(R.string.version_download_failed, msg == null ? "" : msg));
        }
        if (actionButton != null) {
            actionButton.setText(R.string.version_download);
            actionButton.setEnabled(true);
        }
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        String version = requireArguments().getString(ARG_VERSION, "");
        String notes = requireArguments().getString(ARG_NOTES, "");
        int pad = ResUtil.dp2px(20);

        LinearLayout root = new LinearLayout(requireActivity());
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundResource(R.drawable.shape_danmaku_frost);
        com.fongmi.android.tv.ui.GlassUi.enhance(root);
        root.setPadding(pad, pad, pad, ResUtil.dp2px(14));

        TextView title = new TextView(requireActivity());
        title.setText(getString(R.string.update_version, version));
        title.setTextColor(Color.WHITE);
        title.setTextSize(17);
        root.addView(title);

        desc = new TextView(requireActivity());
        desc.setText(notes);
        desc.setTextColor(0xCCFFFFFF);
        desc.setTextSize(13);
        desc.setLineSpacing(ResUtil.dp2px(4), 1f);
        // 更新说明可能很长（整段 CHANGELOG）：包进 ScrollView 并限制最大高度，TV 遥控器也能滚
        android.widget.ScrollView scroll = new android.widget.ScrollView(requireActivity());
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(desc);
        LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dp.topMargin = ResUtil.dp2px(10);
        scroll.setLayoutParams(dp);
        int maxHeight = (int) (getResources().getDisplayMetrics().heightPixels * 0.45f);
        scroll.setMinimumHeight(0);
        root.addView(scroll, dp);
        scroll.post(() -> {
            if (scroll.getHeight() > maxHeight) {
                ViewGroup.LayoutParams lp = scroll.getLayoutParams();
                lp.height = maxHeight;
                scroll.setLayoutParams(lp);
            }
        });

        status = new TextView(requireActivity());
        status.setTextColor(0x99FFFFFF);
        status.setTextSize(12);
        status.setVisibility(View.GONE);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sp.topMargin = ResUtil.dp2px(8);
        root.addView(status, sp);

        LinearLayout buttons = new LinearLayout(requireActivity());
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bp.topMargin = ResUtil.dp2px(14);
        root.addView(buttons, bp);

        ignoreButton = new TextView(requireActivity());
        ignoreButton.setText(R.string.version_ignore);
        ignoreButton.setTextColor(Color.WHITE);
        ignoreButton.setTextSize(14);
        ignoreButton.setGravity(android.view.Gravity.CENTER);
        ignoreButton.setBackgroundResource(R.drawable.selector_dialog_button);
        ignoreButton.setFocusable(true);
        ignoreButton.setFocusableInTouchMode(true);
        ignoreButton.setClickable(true);
        ignoreButton.setPadding(0, ResUtil.dp2px(10), 0, ResUtil.dp2px(10));
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        ip.setMargins(0, 0, ResUtil.dp2px(8), 0);
        buttons.addView(ignoreButton, ip);

        actionButton = new TextView(requireActivity());
        actionButton.setText(R.string.version_download);
        actionButton.setTextColor(0xFFFF8FB1);
        actionButton.setTextSize(14);
        actionButton.setGravity(android.view.Gravity.CENTER);
        actionButton.setBackgroundResource(R.drawable.selector_dialog_button);
        actionButton.setFocusable(true);
        actionButton.setFocusableInTouchMode(true);
        actionButton.setClickable(true);
        actionButton.setPadding(0, ResUtil.dp2px(10), 0, ResUtil.dp2px(10));
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        buttons.addView(actionButton, ap);

        ignoreButton.setOnClickListener(v -> {
            if (callback != null) callback.onIgnore();
            dismissAllowingStateLoss();
        });
        actionButton.setOnClickListener(v -> {
            if (callback != null) callback.onDownload();
            setProgress(0);
        });

        Dialog dialog = new GlassAlertBuilder(requireActivity()).setView(root).create();
        if (dialog.getWindow() != null) dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        dialog.setOnShowListener(d -> {
            if (actionButton != null) actionButton.requestFocus();
        });
        return dialog;
    }

    @Override
    public void onStart() {
        super.onStart();
        Dialog dialog = getDialog();
        if (dialog == null) return;
        Window window = dialog.getWindow();
        if (window == null) return;
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        int width = Math.min(ResUtil.dp2px(340), (int) (getResources().getDisplayMetrics().widthPixels * 0.86f));
        window.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) window.setBackgroundBlurRadius(ResUtil.dp2px(20));
    }

    @Override
    public void onDestroyView() {
        actionButton = null;
        ignoreButton = null;
        desc = null;
        status = null;
        super.onDestroyView();
    }
}
