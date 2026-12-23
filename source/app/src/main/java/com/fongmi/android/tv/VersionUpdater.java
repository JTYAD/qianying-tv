package com.fongmi.android.tv;

import android.text.TextUtils;

import androidx.fragment.app.FragmentActivity;

import com.fongmi.android.tv.ui.dialog.VersionUpdateDialog;
import com.fongmi.android.tv.utils.FileUtil;
import com.fongmi.android.tv.utils.Notify;
import com.fongmi.android.tv.utils.ResUtil;
import com.github.catvod.net.Download;
import com.github.catvod.net.OkHttp;
import com.github.catvod.utils.Path;
import com.github.catvod.utils.Prefers;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * 版本刷新：点设置页版本号 → 从 GitHub 仓库 JTYAD/qianying-tv 的 Releases 检查是否有新版本。
 * 有更新 → 弹「发现新版本」卡片（忽略 / 下载新版本）；无更新 → 提示已是最新版本。
 * 下载完成后直接调系统安装器。
 */
public final class VersionUpdater {

    public static final String REPO = "JTYAD/qianying-tv";
    private static final String API_LATEST = "https://api.github.com/repos/" + REPO + "/releases/latest";
    private static final String API_LIST = "https://api.github.com/repos/" + REPO + "/releases?per_page=10";
    private static final String IGNORED_KEY = "version_ignored";

    private static final VersionUpdater INSTANCE = new VersionUpdater();

    private boolean checking;
    private boolean downloading;
    private JSONObject release;
    private String newVersion;
    private String downloadUrl;
    private long downloadSize;
    private String digest;
    private File target;
    private Download download;
    private VersionUpdateDialog dialog;
    private int progress;

    private VersionUpdater() {
    }

    public static VersionUpdater get() {
        return INSTANCE;
    }

    /** 设置页版本号点击入口：检查更新并弹出结果。 */
    public void check(FragmentActivity activity) {
        if (activity == null) return;
        if (downloading && dialog != null) return;
        if (checking) {
            Notify.show(R.string.version_checking);
            return;
        }
        checking = true;
        Notify.show(R.string.version_checking);
        new Thread(() -> {
            try {
                JSONObject found = findNewerRelease();
                checking = false;
                if (found == null) {
                    App.post(() -> Notify.show(R.string.version_no_update));
                    return;
                }
                prepare(found);
                App.post(() -> showDialog(activity));
            } catch (Exception e) {
                checking = false;
                App.post(() -> Notify.show(e.getMessage() == null ? e.toString() : e.getMessage()));
            }
        }).start();
    }

    /** 拉 Releases，找比当前 versionName 新的最新一条（带本机对应 ABI 的 APK 附件）。 */
    private JSONObject findNewerRelease() throws Exception {
        JSONObject latest = null;
        String text = OkHttp.string(API_LATEST);
        if (!TextUtils.isEmpty(text) && text.trim().startsWith("{")) {
            latest = new JSONObject(text);
        }
        JSONArray array = new JSONArray();
        if (latest != null) array.put(latest);
        else {
            String listText = OkHttp.string(API_LIST);
            if (!TextUtils.isEmpty(listText) && listText.trim().startsWith("[")) array = new JSONArray(listText);
        }
        String current = BuildConfig.VERSION_NAME;
        JSONObject best = null;
        for (int i = 0; i < array.length(); i++) {
            JSONObject rel = array.optJSONObject(i);
            if (rel == null || rel.optBoolean("draft") || rel.optBoolean("prerelease")) continue;
            String tag = rel.optString("tag_name", "");
            if (TextUtils.isEmpty(tag) || !isNewer(tag, current)) continue;
            JSONObject asset = findAsset(rel);
            if (asset == null) continue;
            if (best == null || isNewer(tag, best.optString("tag_name", ""))) best = rel;
        }
        return best;
    }

    private JSONObject findAsset(JSONObject rel) {
        JSONArray assets = rel.optJSONArray("assets");
        if (assets == null) return null;
        String abi = com.github.catvod.utils.PackageAbi.get().replace('-', '_');
        String flavor = "leanback".equals(BuildConfig.FLAVOR) ? "tv" : "mobile";
        String suffix = "-" + flavor + "-" + abi + ".apk";
        for (int i = 0; i < assets.length(); i++) {
            JSONObject asset = assets.optJSONObject(i);
            if (asset == null) continue;
            String name = asset.optString("name", "");
            if (name.endsWith(suffix) && "uploaded".equals(asset.optString("state", "uploaded"))) return asset;
        }
        return null;
    }

    private static boolean isNewer(String candidate, String current) {
        int[] a = version(candidate), b = version(current);
        if (a == null || b == null) return false;
        for (int i = 0; i < Math.max(a.length, b.length); i++) {
            int x = i < a.length ? a[i] : 0, y = i < b.length ? b[i] : 0;
            if (x != y) return x > y;
        }
        return false;
    }

    private static int[] version(String tag) {
        if (tag == null) return null;
        String[] parts = (tag.startsWith("v") ? tag.substring(1) : tag).trim().split("\\.", -1);
        if (parts.length == 0 || parts.length > 4) return null;
        int[] out = new int[parts.length];
        try {
            for (int i = 0; i < parts.length; i++) {
                if (!parts[i].matches("[0-9]+")) return null;
                out[i] = Integer.parseInt(parts[i]);
            }
        } catch (NumberFormatException e) {
            return null;
        }
        return out;
    }

    private void prepare(JSONObject rel) {
        release = rel;
        newVersion = rel.optString("tag_name", "").replaceFirst("^v", "");
        JSONObject asset = findAsset(rel);
        if (asset == null) throw new IllegalStateException("No matching asset");
        downloadUrl = asset.optString("browser_download_url", "");
        downloadSize = asset.optLong("size", 0);
        String d = asset.isNull("digest") ? "" : asset.optString("digest", "");
        digest = d.startsWith("sha256:") ? d : "";
    }

    private void showDialog(FragmentActivity activity) {
        if (activity.isFinishing() || activity.isDestroyed() || activity.getSupportFragmentManager().isStateSaved()) return;
        if (dialog != null && dialog.isAdded()) return;
        List<String> notes = notes();
        dialog = VersionUpdateDialog.create(newVersion, notes, new VersionUpdateDialog.Callback() {
            @Override
            public void onIgnore() {
                Prefers.put(IGNORED_KEY, newVersion);
                dialog = null;
            }

            @Override
            public void onDownload() {
                startDownload();
            }
        });
        dialog.show(activity.getSupportFragmentManager(), "version_update");
    }

    private List<String> notes() {
        List<String> list = new ArrayList<>();
        String body = release == null ? "" : release.optString("body", "");
        for (String line : body.split("\\r?\\n")) {
            String text = line.trim();
            if (text.isEmpty()) continue;
            list.add(text.replaceFirst("^[-*]\\s*", ""));
        }
        return list;
    }

    public boolean isDownloading() {
        return downloading;
    }

    public int progress() {
        return progress;
    }

    private void startDownload() {
        if (downloading || TextUtils.isEmpty(downloadUrl)) return;
        downloading = true;
        progress = 0;
        new Thread(() -> {
            try {
                File dir = new File(Path.cache(), "version");
                if (!dir.exists()) dir.mkdirs();
                target = new File(dir, "QianyingTV-" + newVersion + "-" + BuildConfig.FLAVOR + ".apk");
                if (target.isFile() && downloadSize > 0 && target.length() != downloadSize) {
                    //noinspection ResultOfMethodCallIgnored
                    target.delete();
                }
                if (target.isFile() && target.length() == downloadSize && downloadSize > 0) {
                    onDownloaded(target);
                    return;
                }
                download = Download.create(downloadUrl, target);
                if (downloadSize > 0) download.size(downloadSize);
                download.start(new Download.Callback() {
                    @Override
                    public void progress(int p) {
                        progress = p;
                        App.post(() -> {
                            if (dialog != null) dialog.setProgress(p);
                        });
                    }

                    @Override
                    public void success(File file) {
                        App.post(() -> onDownloaded(file));
                    }

                    @Override
                    public void error(String msg) {
                        downloading = false;
                        App.post(() -> {
                            if (dialog != null) dialog.setFailed(msg);
                            Notify.show(ResUtil.getString(R.string.version_download_failed, msg == null ? "" : msg));
                        });
                    }
                });
            } catch (Exception e) {
                downloading = false;
                App.post(() -> Notify.show(e.getMessage() == null ? e.toString() : e.getMessage()));
            }
        }).start();
    }

    private void onDownloaded(File file) {
        downloading = false;
        progress = 100;
        if (dialog != null) dialog.setReady();
        try {
            FileUtil.openFile(file);
        } catch (Exception e) {
            Notify.show(e.getMessage() == null ? e.toString() : e.getMessage());
        }
    }

    public void detach() {
        dialog = null;
    }
}
