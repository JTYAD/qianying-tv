package com.fongmi.chaquo;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.res.AssetManager;
import android.os.Build;
import android.system.ErrnoException;
import android.system.Os;

import androidx.annotation.NonNull;

import com.chaquo.python.Python;
import com.chaquo.python.android.AndroidPlatform;
import com.chaquo.python.internal.Common;
import com.github.catvod.Runtime;
import com.github.catvod.utils.Path;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * 内嵌 Python：运行时全部打进宿主 APK 的 assets/python/&lt;abi&gt;/chaquopy 下，
 * 原生库打进 lib/&lt;abi&gt;/，随软件一起安装，不再需要单独安装 Python 模块 APK。
 */
public final class Platform extends Python.Platform {

    private static final String ASSET_ROOT = "python";
    private static final String SNAPSHOT_ROOT = "assets/" + Common.ASSET_DIR;
    private static final String SNAPSHOT_BUILD = SNAPSHOT_ROOT + "/build.json";
    private static final String PYTHON_VERSION = "3.10";

    private final SharedPreferences preferences;
    private final JSONObject assetHashes;
    private final JSONObject buildJson;
    private final AssetManager assets;
    private final Context context;
    private final Context importerContext;
    private final String abi;

    private Platform() {
        context = Runtime.context();
        preferences = context.getSharedPreferences(Common.ASSET_DIR, Context.MODE_PRIVATE);
        try {
            abi = selectAbi();
            buildJson = readBuild();
            loadNativeLibraries(buildJson.getString("python_version"));
            if (!buildJson.getString("python_version").equals(PYTHON_VERSION)) throw new IOException("Unsupported Python version");
            assetHashes = buildJson.getJSONObject("assets");
            writeBuild(buildJson);
            extractAssets();
            assets = getRuntimeAssets(Path.files());
            importerContext = createImporterContext();
        } catch (IOException | JSONException e) {
            throw new InitException("Python 初始化失败：" + (e.getMessage() == null ? e.toString() : e.getMessage()), e);
        }
        setImporterAbi(abi);
    }

    /** 初始化失败时把原因带出来（Notify.getPythonError 会读取本包内异常的消息）。 */
    public static final class InitException extends RuntimeException {

        public InitException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    /** 从宿主 APK 的 assets/python 目录里挑一个本机可用的 ABI。 */
    private String selectAbi() throws IOException {
        for (String candidate : Build.SUPPORTED_ABIS) {
            try (InputStream ignored = context.getAssets().open(assetPath(candidate, Common.ASSET_BUILD_JSON))) {
                return candidate;
            } catch (IOException ignored) {
            }
        }
        throw new IOException("No embedded Python runtime for this device ABI");
    }

    private static String assetPath(String abi, String name) {
        return ASSET_ROOT + "/" + abi + "/" + Common.ASSET_DIR + "/" + name;
    }

    private JSONObject readBuild() throws IOException, JSONException {
        try (InputStream input = context.getAssets().open(assetPath(abi, Common.ASSET_BUILD_JSON))) {
            return new JSONObject(Path.readOrThrow(input));
        }
    }

    private void writeBuild(JSONObject json) throws IOException {
        File target = Path.files(Common.ASSET_DIR + "/" + Common.ASSET_BUILD_JSON);
        byte[] content = json.toString().getBytes(StandardCharsets.UTF_8);
        if (target.isFile() && Arrays.equals(Path.readToByte(target), content)) return;
        Path.writeAtomically(target, content);
    }

    private static void loadNativeLibraries(String version) {
        // 先预加载 OpenSSL 与 SQLite，保证它们一定在查找路径里
        for (String suffix : Arrays.asList("chaquopy", "python")) {
            System.loadLibrary("crypto_" + suffix);
            System.loadLibrary("ssl_" + suffix);
            System.loadLibrary("sqlite3_" + suffix);
        }
        System.loadLibrary("python" + version);
        System.loadLibrary("python" + version.substring(0, version.indexOf('.')));
        System.loadLibrary("chaquopy_java");
    }

    private Context createImporterContext() {
        return new ContextWrapper(context) {
            @Override
            public AssetManager getAssets() {
                return assets;
            }
        };
    }

    public static Platform create() {
        return new Platform();
    }

    @NonNull
    public Context getApplication() {
        return context;
    }

    @Override
    @NonNull
    public String getPath() {
        String[] pathAssets = {Common.assetZip(Common.ASSET_STDLIB, Common.ABI_COMMON), Common.assetZip(Common.ASSET_BOOTSTRAP), Common.ASSET_BOOTSTRAP_NATIVE + "/" + abi};
        File assetDir = Path.files(Common.ASSET_DIR);
        StringBuilder path = new StringBuilder();
        for (String asset : pathAssets) {
            if (path.length() > 0) path.append(File.pathSeparatorChar);
            path.append(new File(assetDir, asset).getAbsolutePath());
        }
        return path.toString();
    }

    @Override
    public void onStart(@NonNull Python py) {
        String[] appPath = {Common.ASSET_APP, Common.ASSET_REQUIREMENTS, Common.ASSET_STDLIB + "-" + abi};
        py.getModule("java.android").callAttr("initialize", importerContext, buildJson, appPath);
    }

    /** 把 build.json 里登记的每份 Python 资产从宿主 APK 解到 files/chaquopy 下（哈希没变就跳过）。 */
    private void extractAssets() throws IOException, JSONException {
        SharedPreferences.Editor editor = preferences.edit();
        boolean changed = false;
        for (java.util.Iterator<String> keys = assetHashes.keys(); keys.hasNext(); ) {
            String name = keys.next();
            if (extractAsset(editor, name)) changed = true;
        }
        if (changed) editor.apply();
    }

    private boolean extractAsset(SharedPreferences.Editor editor, String path) throws IOException {
        File outFile = Path.files(Common.ASSET_DIR + "/" + path);
        String preferenceKey = "asset." + path;
        String newHash = assetHashes.optString(path, "");
        if (outFile.isFile() && preferences.getString(preferenceKey, "").equals(newHash)) return false;
        try (InputStream input = context.getAssets().open(assetPath(abi, path))) {
            Path.writeAtomically(outFile, input);
        }
        editor.putString(preferenceKey, newHash);
        if (path.endsWith(".so") && outFile.canWrite() && !outFile.setReadOnly()) throw new IOException("Unable to protect native library: " + path);
        return true;
    }

    private AssetManager getRuntimeAssets(File directory) throws IOException, JSONException {
        File snapshot = new File(directory, "assets-" + assetHashes.getString("app.imy") + ".apk");
        File source = new File(directory, Common.ASSET_DIR);
        byte[] build = buildJson.toString().getBytes(StandardCharsets.UTF_8);
        if (!isSnapshotReady(snapshot, source, assetHashes, build)) writeSnapshot(snapshot, source, build);
        pruneSnapshots(directory, snapshot);
        return openSnapshot(snapshot);
    }

    private static boolean isSnapshotReady(File snapshot, File source, JSONObject hashes, byte[] build) throws IOException {
        if (!snapshot.isFile()) return false;
        try (ZipFile zip = new ZipFile(snapshot)) {
            if (!matchesSnapshotBuild(zip, build)) return false;
            for (java.util.Iterator<String> keys = hashes.keys(); keys.hasNext(); ) {
                String name = keys.next();
                File file = new File(source, name);
                if (!file.isFile() || !matchesSnapshotEntry(zip.getEntry(SNAPSHOT_ROOT + "/" + name), file.length())) return false;
            }
            return true;
        } catch (ZipException e) {
            return false;
        }
    }

    private static boolean matchesSnapshotBuild(ZipFile zip, byte[] build) throws IOException {
        ZipEntry manifest = zip.getEntry(SNAPSHOT_BUILD);
        return matchesSnapshotEntry(manifest, build.length) && Arrays.equals(build, Path.readToByte(zip.getInputStream(manifest)));
    }

    private static boolean matchesSnapshotEntry(ZipEntry entry, long size) {
        return entry != null && !entry.isDirectory() && entry.getMethod() == ZipEntry.STORED && entry.getSize() == size;
    }

    private void pruneSnapshots(File directory, File snapshot) throws IOException {
        File[] snapshots = directory.listFiles();
        if (snapshots != null) for (File file : snapshots) if (file.isFile() && file.getName().matches("assets-[0-9a-f]{40}\\.apk") && !file.equals(snapshot) && !file.delete() && file.exists()) throw new IOException("Unable to remove old Python asset snapshot");
    }

    private AssetManager openSnapshot(File snapshot) throws IOException {
        try {
            if ((Os.stat(snapshot.getPath()).st_mode & 0222) != 0) throw new IOException("Python asset snapshot is writable");
            ApplicationInfo info = new ApplicationInfo(context.getApplicationInfo());
            info.sourceDir = info.publicSourceDir = snapshot.getPath();
            info.splitSourceDirs = info.splitPublicSourceDirs = null;
            return context.getPackageManager().getResourcesForApplication(info).getAssets();
        } catch (ErrnoException | PackageManager.NameNotFoundException e) {
            throw new IOException("Unable to open Python asset snapshot", e);
        }
    }

    private void writeSnapshot(File snapshot, File source, byte[] build) throws IOException {
        File temporary = File.createTempFile("assets-", ".tmp", snapshot.getParentFile());
        try (FileOutputStream output = new FileOutputStream(temporary); ZipOutputStream zip = new ZipOutputStream(output)) {
            Os.chmod(temporary.getPath(), 0400);
            addDirectory(zip, source, SNAPSHOT_ROOT);
            addEntry(zip, SNAPSHOT_BUILD, build);
            zip.finish();
            output.getFD().sync();
            Os.rename(temporary.getPath(), snapshot.getPath());
        } catch (ErrnoException e) {
            throw new IOException("Unable to prepare Python asset snapshot", e);
        } finally {
            if (!temporary.delete() && temporary.exists()) throw new IOException("Unable to remove Python asset staging file");
        }
    }

    private void addDirectory(ZipOutputStream zip, File directory, String path) throws IOException {
        File[] files = directory.listFiles();
        if (files == null) throw new IOException("Missing Python assets: " + directory);
        Arrays.sort(files);
        for (File file : files) addAssetFile(zip, file, path + "/" + file.getName());
    }

    private void addAssetFile(ZipOutputStream zip, File file, String path) throws IOException {
        if (file.isDirectory()) {
            addDirectory(zip, file, path);
        } else if (!path.equals(SNAPSHOT_BUILD)) {
            try (InputStream input = new java.io.FileInputStream(file)) {
                addEntry(zip, path, Path.readToByte(input));
            }
        }
    }

    private void addEntry(ZipOutputStream zip, String path, byte[] bytes) throws IOException {
        CRC32 crc = new CRC32();
        crc.update(bytes);
        ZipEntry entry = new ZipEntry(path);
        entry.setMethod(ZipEntry.STORED);
        entry.setSize(bytes.length);
        entry.setCrc(crc.getValue());
        entry.setTime(0);
        zip.putNextEntry(entry);
        zip.write(bytes);
        zip.closeEntry();
    }

    @SuppressWarnings("deprecation")
    private static void setImporterAbi(String abi) {
        AndroidPlatform.ABI = abi;
    }
}
