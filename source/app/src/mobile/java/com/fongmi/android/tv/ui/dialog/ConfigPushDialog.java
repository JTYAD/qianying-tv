package com.fongmi.android.tv.ui.dialog;

import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.Constant;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.api.config.LiveConfig;
import com.fongmi.android.tv.api.config.VodConfig;
import com.fongmi.android.tv.bean.Config;
import com.fongmi.android.tv.bean.Device;
import com.fongmi.android.tv.impl.Callback;
import com.fongmi.android.tv.setting.DanmakuSetting;
import com.fongmi.android.tv.utils.Notify;
import com.fongmi.android.tv.utils.PySourceManager;
import com.github.catvod.net.OkHttp;
import com.github.catvod.utils.Task;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import okhttp3.Call;
import okhttp3.FormBody;
import okhttp3.OkHttpClient;
import okhttp3.Response;

/**
 * 手机端「一键推送同步到 TV」：先选要推的内容（点播源含地址列表 / PY 源（普通组）/ 弹幕接口 / 壁纸接口列表），
 * 再选同网段的 TV（复用 DeviceDialog 的扫描列表），POST /action?do=sync&mode=1&type=config，
 * TV 端会弹确认框，用户点确定后才写入各自列表。
 */
public class ConfigPushDialog extends DeviceDialog {

    private static final long MAX_PY = 2 * 1024 * 1024;

    private final OkHttpClient client = OkHttp.client(Constant.TIMEOUT_SYNC);
    private boolean pushVod;
    private boolean pushLive;
    private boolean pushPy;
    private boolean pushDanmaku;
    private boolean pushWall;

    /** 第一步：多选推送内容，点确定再进入设备列表。 */
    public static void pick(FragmentActivity activity) {
        if (activity == null || activity.isFinishing()) return;
        String[] items = {
                activity.getString(R.string.push_pick_vod),
                activity.getString(R.string.push_pick_live),
                activity.getString(R.string.push_pick_py),
                activity.getString(R.string.push_pick_danmaku),
                activity.getString(R.string.push_pick_wall)
        };
        boolean[] checked = {true, true, true, true, true};
        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.push_title)
                .setMultiChoiceItems(items, checked, (dialog, which, isChecked) -> checked[which] = isChecked)
                .setNegativeButton(R.string.dialog_negative, null)
                .setPositiveButton(R.string.dialog_positive, (dialog, which) -> {
                    if (!checked[0] && !checked[1] && !checked[2] && !checked[3] && !checked[4]) {
                        Notify.show(R.string.push_nothing);
                        return;
                    }
                    create(checked[0], checked[1], checked[2], checked[3], checked[4]).open(activity);
                })
                .show();
    }

    public static ConfigPushDialog create(boolean vod, boolean live, boolean py, boolean danmaku, boolean wall) {
        ConfigPushDialog dialog = new ConfigPushDialog();
        dialog.pushVod = vod;
        dialog.pushLive = live;
        dialog.pushPy = py;
        dialog.pushDanmaku = danmaku;
        dialog.pushWall = wall;
        return dialog;
    }

    public void open(FragmentActivity activity) {
        for (Fragment f : activity.getSupportFragmentManager().getFragments()) if (f instanceof ConfigPushDialog) return;
        show(activity.getSupportFragmentManager(), ConfigPushDialog.class.getSimpleName());
    }

    @Override
    protected void initView() {
        super.initView();
        binding.title.setText(R.string.push_title);
    }

    @Override
    public void onItemClick(Device device) {
        send(device);
    }

    @Override
    public boolean onLongClick(Device device) {
        return false;
    }

    private void send(Device item) {
        if (!accepts(item)) return;
        int id = beginOperation(item, R.string.push_pending);
        if (id == 0) return;
        String url = item.getIp() + "/action?do=sync&mode=1&type=config";
        Task.executeSerial(() -> OkHttp.newCall(client, url, buildBody()).enqueue(getCallback(id)));
    }

    private FormBody buildBody() {
        FormBody.Builder body = new FormBody.Builder().add("device", Device.get().toString());
        if (pushVod) body.add("configs", App.gson().toJson(vodConfigs()));
        if (pushLive) body.add("lives", App.gson().toJson(liveConfigs()));
        if (pushWall) body.add("walls", App.gson().toJson(configs(2)));
        if (pushPy) body.add("py", pyJson());
        if (pushDanmaku) body.add("danmaku", danmakuJson());
        return body.build();
    }

    private List<Config> vodConfigs() {
        List<Config> list = configs(0);
        Config current = VodConfig.get().getConfig();
        if (current != null && !TextUtils.isEmpty(current.getUrl())) {
            boolean exists = false;
            for (Config item : list) if (current.getUrl().equals(item.getUrl())) exists = true;
            if (!exists) list.add(copy(current));
        }
        return list;
    }

    private List<Config> liveConfigs() {
        List<Config> list = configs(1);
        Config current = LiveConfig.get().getConfig();
        if (current != null && !TextUtils.isEmpty(current.getUrl())) {
            boolean exists = false;
            for (Config item : list) if (current.getUrl().equals(item.getUrl())) exists = true;
            if (!exists) list.add(copy(current));
        }
        return list;
    }

    private List<Config> configs(int type) {
        List<Config> list = new ArrayList<>();
        try {
            for (Config item : Config.getAll(type)) if (item != null && !TextUtils.isEmpty(item.getUrl())) list.add(copy(item));
        } catch (Exception ignored) {
        }
        return list;
    }

    /** 只带地址 / 自定义名 / logo / home / parse；不带 json 缓存，让 TV 自己重新拉配置。 */
    private Config copy(Config item) {
        Config copy = new Config();
        copy.setType(item.getType());
        copy.setUrl(item.getUrl());
        copy.setName(item.getName());
        copy.setLogo(item.getLogo());
        copy.setHome(item.getHome());
        copy.setParse(item.getParse());
        copy.setTime(item.getTime());
        return copy;
    }

    /** 手写 JSON 字段（不用 Gson 反射字段名）：release 包 R8 会把两端内部类的字段名改成不同的短名，靠反射两端就对不上。 */
    private String pyJson() {
        JsonArray arr = new JsonArray();
        for (PyFile item : pyFiles()) {
            JsonObject o = new JsonObject();
            o.addProperty("name", item.name);
            o.addProperty("code", item.code);
            arr.add(o);
        }
        return arr.toString();
    }

    private String danmakuJson() {
        JsonArray arr = new JsonArray();
        for (DanmakuSetting.ApiItem item : DanmakuSetting.getApiList()) {
            if (item == null || TextUtils.isEmpty(item.url)) continue;
            JsonObject o = new JsonObject();
            o.addProperty("name", item.name == null ? "" : item.name);
            o.addProperty("url", item.url);
            arr.add(o);
        }
        return arr.toString();
    }

    private List<PyFile> pyFiles() {
        List<PyFile> list = new ArrayList<>();
        try {
            for (File file : PySourceManager.list()) {
                if (file == null || !file.isFile() || file.length() <= 0 || file.length() > MAX_PY) continue;
                String code = read(file);
                if (TextUtils.isEmpty(code)) continue;
                PyFile item = new PyFile();
                item.name = file.getName();
                item.code = code;
                list.add(item);
            }
        } catch (Exception ignored) {
        }
        return list;
    }

    private static String read(File file) {
        try (FileInputStream in = new FileInputStream(file); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = in.read(buffer)) > 0) out.write(buffer, 0, count);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "";
        }
    }

    private Callback getCallback(int id) {
        return new Callback() {
            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) {
                try (Response res = response) {
                    boolean accepted = res.isSuccessful() && res.body() != null && res.body().string().equals("OK");
                    App.post(() -> onResult(id, accepted));
                } catch (IOException e) {
                    onFailure(call, e);
                }
            }

            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                App.post(() -> onFail(id, e));
            }
        };
    }

    private void onResult(int id, boolean accepted) {
        if (!completeOperation(id)) return;
        if (accepted) {
            Notify.show(R.string.push_sent);
            dismiss();
        } else {
            Notify.show(R.string.device_offline);
        }
    }

    private void onFail(int id, IOException error) {
        if (completeOperation(id)) Notify.show(error.getMessage());
    }

    public static class PyFile {
        public String name;
        public String code;
    }
}
