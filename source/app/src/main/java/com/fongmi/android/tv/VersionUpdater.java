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
import java.io.FileInputStream;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * 版本刷新：点设置页版本号 → 从 GitHub 仓库 JTYAD/qianying-tv 的 Releases 检查是否有新版本。
 * 有更新 → 弹「发现新版本」卡片（忽略 / 下载新版本）；无更新 → 提示已是最新版本。
 *
 * 下载优化（国内直连 GitHub 慢、易失败）：
 *  - 多线程分片：Download.threads(4) + 独立 OkHttp 客户端（连接 15s / 读取 60s，比默认 30s 更耐抖）；
 *  - 镜像测速择优：直连 + 多个 GitHub 加速镜像并发探活（Range 0-0），选最快的那条；
 *  - 失败重试：某条线路失败自动换下一条（最多 3 条），支持断点续传（Download 自带 .part）；
 *  - 完整性校验：下完对 Release 附件的 sha256 digest 校验，不一致删掉重下。
 */
public final class VersionUpdater {

    public static final String REPO = "JTYAD/qianying-tv";
    private static final String API_LATEST = "https://api.github.com/repos/" + REPO + "/releases/latest";
    private static final String API_LIST = "https://api.github.com/repos/" + REPO + "/releases?per_page=10";
    private static final String IGNORED_KEY = "version_ignored";
    /** 后台静默检测到的新版本号（有值就在设置页版本行显示红点）。 */
    private static final String LATEST_KEY = "version_latest";
    /** GitHub 下载加速镜像前缀（拼在原地址前，取第一条可用的）。 */
    private static final String[] MIRRORS = {
            "https://ghfast.top/",
            "https://gh-proxy.com/",
            "https://ghproxy.net/",
            "https://mirror.ghproxy.com/",
    };
    private static final int THREADS = 4;
    private static final int MAX_ATTEMPTS = 3;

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
    private int attempt;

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
                    Prefers.put(LATEST_KEY, "");
                    App.post(() -> {
                        Notify.show(R.string.version_no_update);
                        notifyDot();
                    });
                    return;
                }
                prepare(found);
                Prefers.put(LATEST_KEY, newVersion);
                App.post(() -> {
                    showDialog(activity);
                    notifyDot();
                });
            } catch (Exception e) {
                checking = false;
                App.post(() -> Notify.show(e.getMessage() == null ? e.toString() : e.getMessage()));
            }
        }).start();
    }

    /** 拉 Releases（带重试），找比当前 versionName 新的最新一条（带本机对应 ABI 的 APK 附件）。 */
    private JSONObject findNewerRelease() throws Exception {
        JSONObject latest = null;
        for (int i = 0; i < 3 && latest == null; i++) {
            try {
                String text = apiText(API_LATEST);
                if (!TextUtils.isEmpty(text) && text.trim().startsWith("{")) latest = new JSONObject(text);
            } catch (Exception ignored) {
            }
        }
        JSONArray array = new JSONArray();
        if (latest != null) {
            array.put(latest);
        } else {
            for (int i = 0; i < 3 && array.length() == 0; i++) {
                try {
                    String listText = apiText(API_LIST);
                    if (!TextUtils.isEmpty(listText) && listText.trim().startsWith("[")) array = new JSONArray(listText);
                } catch (Exception ignored) {
                }
            }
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

    private String apiText(String url) throws Exception {
        OkHttpClient client = OkHttp.client().newBuilder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .build();
        Request request = new Request.Builder().url(url)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "QianyingTV")
                .build();
        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful() || response.body() == null) throw new IllegalStateException("HTTP " + response.code());
            return response.body().string();
        }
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
        digest = d.startsWith("sha256:") ? d.substring(7) : "";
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
                notifyDot();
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
        // 只要每段的概要行（CHANGELOG 里 **加粗** 的那一句）：整篇正文塞进弹窗会把「忽略 / 下载」按钮顶出屏幕
        for (String line : body.split("\r?\n")) {
            String text = line.trim();
            if (text.isEmpty() || text.contains("Full Changelog")) continue;
            boolean title = text.startsWith("**");
            text = cleanNote(text);
            if (text.isEmpty() || !title) continue;
            if (text.length() > 64) text = text.substring(0, 64) + "…";
            list.add(text);
            if (list.size() >= 6) break;
        }
        if (list.isEmpty()) {
            // 没有加粗概要行（老格式正文）：退回取前几行，同样截断
            for (String line : body.split("\r?\n")) {
                String text = cleanNote(line.trim());
                if (text.isEmpty() || text.contains("Full Changelog")) continue;
                if (text.length() > 64) text = text.substring(0, 64) + "…";
                list.add(text);
                if (list.size() >= 6) break;
            }
        }
        return list;
    }

    /** 去掉 markdown 记号（# 标题、- 列表、** 加粗、` 代码、行首残留的 *）。 */
    private static String cleanNote(String raw) {
        String text = raw.replace("**", "").replace("`", "").trim();
        text = text.replaceFirst("^#{1,6}\\s*", "");
        text = text.replaceFirst("^[-*+]\\s*", "");
        while (text.startsWith("*")) text = text.substring(1).trim();
        return text;
    }

    /** 静默检测：不弹提示，只更新「有新版本」标记，供设置页版本行红点用。 */
    public void checkSilently() {
        if (checking || downloading) return;
        if (System.currentTimeMillis() - lastSilent < 30 * 60 * 1000L) return;
        lastSilent = System.currentTimeMillis();
        new Thread(() -> {
            try {
                JSONObject found = findNewerRelease();
                if (found == null) {
                    if (!Prefers.getString(LATEST_KEY, "").isEmpty()) Prefers.put(LATEST_KEY, "");
                } else {
                    String tag = found.optString("tag_name", "").replaceFirst("^v", "");
                    if (!tag.isEmpty() && !tag.equals(Prefers.getString(LATEST_KEY, ""))) Prefers.put(LATEST_KEY, tag);
                }
                App.post(this::notifyDot);
            } catch (Exception ignored) {
            }
        }).start();
    }

    /** 后台检测到的新版本号（空串表示无新版）。忽略过的版本不算。 */
    public String getLatestVersion() {
        String tag = Prefers.getString(LATEST_KEY, "");
        if (TextUtils.isEmpty(tag)) return "";
        if (tag.equals(Prefers.getString(IGNORED_KEY, ""))) return "";
        return tag;
    }

    public boolean hasUpdate() {
        return !getLatestVersion().isEmpty();
    }

    private long lastSilent;

    /** 状态变化后通知界面刷新红点。 */
    private void notifyDot() {
        org.greenrobot.eventbus.EventBus.getDefault().post(new VersionDotEvent());
    }

    /** 简单事件：版本行红点该刷新了。 */
    public static class VersionDotEvent {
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
        attempt = 0;
        progress = 0;
        new Thread(() -> {
            try {
                File dir = new File(Path.cache(), "version");
                if (!dir.exists()) dir.mkdirs();
                target = new File(dir, "QianyingTV-" + newVersion + "-" + BuildConfig.FLAVOR + ".apk");
                // 上次下完但没装（或校验通过）的文件直接复用
                if (target.isFile() && downloadSize > 0 && target.length() == downloadSize && verify(target)) {
                    App.post(() -> onDownloaded(target));
                    return;
                }
                List<String> urls = pickUrls();
                startAttempt(urls);
            } catch (Exception e) {
                downloading = false;
                App.post(() -> Notify.show(e.getMessage() == null ? e.toString() : e.getMessage()));
            }
        }).start();
    }

    /** 直连 + 镜像并发探活，按响应时间排序；直连可用就排前面。 */
    private List<String> pickUrls() {
        List<String> candidates = new ArrayList<>();
        candidates.add(downloadUrl);
        for (String mirror : MIRRORS) candidates.add(mirror + downloadUrl);
        List<String> alive = Collections.synchronizedList(new ArrayList<>());
        List<Thread> probes = new ArrayList<>();
        OkHttpClient probeClient = OkHttp.client().newBuilder()
                .connectTimeout(5, TimeUnit.SECONDS)
                .readTimeout(6, TimeUnit.SECONDS)
                .build();
        for (String url : candidates) {
            Thread thread = new Thread(() -> {
                long start = System.nanoTime();
                Request request = new Request.Builder().url(url).header("Range", "bytes=0-0").header("User-Agent", "QianyingTV").build();
                try (Response response = probeClient.newCall(request).execute()) {
                    if (response.isSuccessful() || response.code() == 206) {
                        // 用耗时排序：越小越靠前（把耗时写进字符串前缀，后续再剥掉）
                        alive.add(String.format("%06d|%s", (System.nanoTime() - start) / 1_000_000L, url));
                    }
                } catch (Exception ignored) {
                }
            });
            probes.add(thread);
            thread.start();
        }
        for (Thread thread : probes) {
            try {
                thread.join(7000);
            } catch (InterruptedException ignored) {
            }
        }
        List<String> sorted = new ArrayList<>(alive);
        Collections.sort(sorted);
        List<String> out = new ArrayList<>();
        for (String item : sorted) {
            int idx = item.indexOf('|');
            if (idx > 0) out.add(item.substring(idx + 1));
        }
        // 一个都没探到（比如被中间网络拦了 HEAD）就把直连放第一、镜像兜底
        if (out.isEmpty()) out.addAll(candidates);
        return out;
    }

    private void startAttempt(List<String> urls) {
        if (attempt >= Math.min(MAX_ATTEMPTS, urls.size())) {
            downloading = false;
            App.post(() -> {
                if (dialog != null) dialog.setFailed(ResUtil.getString(R.string.version_download_failed, "all mirrors failed"));
                Notify.show(ResUtil.getString(R.string.version_download_failed, "all mirrors failed"));
            });
            return;
        }
        String url = urls.get(attempt);
        attempt++;
        if (target.isFile() && downloadSize > 0 && target.length() != downloadSize) {
            // 断点文件长度不对就清掉重来（Download 自己也有 .part 续传）
            //noinspection ResultOfMethodCallIgnored
            target.delete();
        }
        OkHttpClient client = OkHttp.client().newBuilder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .writeTimeout(60, TimeUnit.SECONDS)
                .build();
        download = Download.create(url, target);
        if (downloadSize > 0) download.size(downloadSize);
        download.factory(client);
        download.threads(THREADS);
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
                if (downloadSize > 0 && file.length() != downloadSize) {
                    //noinspection ResultOfMethodCallIgnored
                    file.delete();
                    App.post(() -> startAttempt(urls));
                    return;
                }
                if (!verify(file)) {
                    //noinspection ResultOfMethodCallIgnored
                    file.delete();
                    App.post(() -> startAttempt(urls));
                    return;
                }
                App.post(() -> onDownloaded(file));
            }

            @Override
            public void error(String msg) {
                App.post(() -> startAttempt(urls));
            }
        });
    }

    /** 对 Release 的 sha256 digest 校验（没有 digest 时跳过）。 */
    private boolean verify(File file) {
        if (TextUtils.isEmpty(digest) || file == null || !file.isFile()) return true;
        try (InputStream in = new FileInputStream(file)) {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = in.read(buffer)) > 0) md.update(buffer, 0, read);
            StringBuilder sb = new StringBuilder();
            for (byte b : md.digest()) sb.append(String.format("%02x", b));
            return digest.equalsIgnoreCase(sb.toString());
        } catch (Exception e) {
            return true;
        }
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
