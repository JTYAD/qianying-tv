package com.fongmi.android.tv.utils;

import com.fongmi.android.tv.ui.dialog.GlassAlertBuilder;
import android.Manifest;
import android.app.Notification;
import android.content.Context;
import android.content.pm.PackageManager;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.core.app.NotificationChannelCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.ViewProgressBinding;
import com.fongmi.android.tv.exception.ExtractException;
import com.fongmi.android.tv.exception.SpiderLoadException;
import com.github.catvod.utils.RuntimeModule;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

public class Notify {

    public static final String DEFAULT = "default";
    public static final int ID = 9527;
    private AlertDialog mDialog;
    private Toast mToast;

    private static class Loader {
        static volatile Notify INSTANCE = new Notify();
    }

    private static Notify get() {
        return Loader.INSTANCE;
    }

    public static void createChannel() {
        NotificationManagerCompat notifyMgr = NotificationManagerCompat.from(App.get());
        notifyMgr.createNotificationChannel(new NotificationChannelCompat.Builder(DEFAULT, NotificationManagerCompat.IMPORTANCE_LOW).setName("TV").build());
    }

    public static String getError(int resId, Throwable e) {
        String message = getError(e);
        if (message != null) return message;
        if (TextUtils.isEmpty(e.getMessage())) return ResUtil.getString(resId);
        return ResUtil.getString(resId) + "\n" + e.getMessage();
    }

    public static String getError(Throwable e) {
        RuntimeModule.MissingException missing = RuntimeModule.MissingException.find(e);
        if (missing != null) return getMissingModuleMessage(missing.module);
        String python = getPythonError(e);
        if (python != null) return python;
        for (Throwable current = e; current != null; current = current.getCause()) if (current instanceof ExtractException) return current.getMessage();
        for (Throwable current = e; current != null; current = current.getCause()) if (current instanceof SpiderLoadException) return ResUtil.getString(R.string.error_spider_load);
        return null;
    }

    /** Python 片源抛异常时把原始信息透出来，否则失败会被当成“没内容”静默掉。 */
    private static String getPythonError(Throwable e) {
        for (Throwable current = e; current != null; current = current.getCause()) {
            String name = current.getClass().getName();
            if (!name.startsWith("com.chaquo.") && !name.startsWith("com.fongmi.chaquo.")) continue;
            String message = current.getMessage();
            if (TextUtils.isEmpty(message)) continue;
            message = message.trim();
            return message.length() > 400 ? message.substring(0, 400) : message;
        }
        return null;
    }

    public static String getMissingModuleMessage(RuntimeModule module) {
        return ResUtil.getString(R.string.error_module_missing, getModuleTitle(module));
    }

    private static String getModuleTitle(RuntimeModule module) {
        return switch (module) {
            case THUNDER -> ResUtil.getString(R.string.module_thunder);
            case OCR -> ResUtil.getString(R.string.module_ocr);
            default -> module.title;
        };
    }

    public static void show(Notification notification) {
        if (ContextCompat.checkSelfPermission(App.get(), Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return;
        NotificationManagerCompat.from(App.get()).notify(ID, notification);
    }

    public static void show(int resId) {
        if (resId != 0) show(ResUtil.getString(resId));
    }

    public static void show(String text) {
        if (!TextUtils.isEmpty(text)) get().makeText(text);
    }

    public static void progress(Context context) {
        dismiss();
        get().create(context);
    }

    public static void dismiss() {
        try {
            if (get().mDialog != null) get().mDialog.dismiss();
        } catch (Exception ignored) {
        }
    }

    private void create(Context context) {
        ViewProgressBinding binding = ViewProgressBinding.inflate(LayoutInflater.from(context));
        mDialog = new GlassAlertBuilder(context).setView(binding.getRoot()).create();
        mDialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        mDialog.show();
    }

    private void makeText(String text) {
        if (mToast != null) mToast.cancel();
        mToast = Toast.makeText(App.get(), text, Toast.LENGTH_LONG);
        mToast.show();
    }
}
