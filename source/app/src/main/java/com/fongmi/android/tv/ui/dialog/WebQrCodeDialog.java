package com.fongmi.android.tv.ui.dialog;

import android.app.Dialog;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentActivity;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.databinding.DialogWebQrcodeBinding;
import com.fongmi.android.tv.utils.QRCode;
import com.fongmi.android.tv.utils.ResUtil;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/**
 * TV 端「猫源配置中心 / 我的网盘」等网页类动作的二维码弹窗：
 * 同一个页面地址既生成二维码（手机扫码去手机网页端配网盘，配置写回同一个 Node 服务，电视端自动同步），
 * 也保留「在电视上打开」按钮走原来的 WebActivity。
 */
public class WebQrCodeDialog extends BaseAlertDialog {

    private static final String TAG = "web-qrcode";

    private DialogWebQrcodeBinding binding;
    private Runnable openAction;

    public static void show(FragmentActivity activity, String title, String url, Runnable openAction) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed() || activity.getSupportFragmentManager().isStateSaved()) return;
        if (activity.getSupportFragmentManager().findFragmentByTag(TAG) != null) return;
        WebQrCodeDialog dialog = new WebQrCodeDialog();
        Bundle args = new Bundle();
        args.putString("title", title == null ? "" : title);
        args.putString("url", url == null ? "" : url);
        dialog.setArguments(args);
        dialog.openAction = openAction;
        dialog.show(activity.getSupportFragmentManager(), TAG);
    }

    private String getUrl() {
        return requireArguments().getString("url", "");
    }

    @Override
    protected ViewBinding getBinding() {
        return binding = DialogWebQrcodeBinding.inflate(getLayoutInflater());
    }

    @Override
    protected MaterialAlertDialogBuilder getBuilder() {
        // 必须先 getBinding() 拿到视图再 setView（onCreateDialog 里 getBuilder() 早于 initView）
        return builder().setView(getBinding().getRoot());
    }

    @Override
    protected void initView() {
        String title = requireArguments().getString("title", "");
        String url = getUrl();
        if (!title.isEmpty()) binding.title.setText(title);
        else binding.title.setVisibility(android.view.View.GONE);
        binding.url.setText(url);
        // 2.1.2：二维码按屏幕高度自适应。TV 弹窗窗口高度有限，固定 220dp 的二维码常被裁掉一半 → 扫不了。
        float density = getResources().getDisplayMetrics().density;
        int screenH = (int) (ResUtil.getScreenHeight() / density);
        int screenW = (int) (ResUtil.getScreenWidth() / density);
        int qrDp = Math.min(QRCode.DEFAULT_SIZE, Math.min((int) (screenH * 0.38f), (int) (screenW * 0.22f)));
        qrDp = Math.max(qrDp, 110);
        int qrPx = ResUtil.dp2px(qrDp);
        android.view.ViewGroup.LayoutParams lp = binding.code.getLayoutParams();
        lp.width = qrPx;
        lp.height = qrPx;
        binding.code.setLayoutParams(lp);
        // 深色主题下用 themed（浅底深码），电视上更好扫
        binding.code.setImageBitmap(QRCode.getThemedBitmap(requireContext(), url, qrDp, 4));
    }

    @Override
    protected void initEvent() {
        binding.open.setOnClickListener(v -> {
            Runnable action = openAction;
            dismiss();
            if (action != null) action.run();
        });
        binding.close.setOnClickListener(v -> dismiss());
    }

    @Override
    public void onStart() {
        super.onStart();
        Dialog dialog = getDialog();
        if (dialog != null && dialog.getWindow() != null) {
            int width = Math.min(ResUtil.dp2px(420), (int) (ResUtil.getScreenWidth() * 0.5f));
            dialog.getWindow().setLayout(width, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        if (binding != null) binding.open.requestFocus();
    }
}
