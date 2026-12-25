package com.fongmi.nodejs;

import android.content.Context;

import com.github.catvod.Runtime;
import com.github.catvod.utils.Path;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * 内嵌 Node.js：libnode.so / libnodebridge.so / bootstrap.js 随宿主 APK 一起安装
 * （模块 jniLibs + assets 直接打进 app），不再需要单独安装 runtime-nodejs 模块 APK。
 * 对应原来 RuntimeModule.NODEJS 的 require / load / readAsset 三件事。
 *
 * 注意：release 包 extractNativeLibs=false，原生库留在 APK 里、不落盘，
 * 所以「是否可用」是按 APK zip 条目判断（不是看 nativeLibraryDir 下有没有文件）。
 */
public final class NodeEmbedded {

    private static final Object LOCK = new Object();
    private static boolean loaded;
    private static Boolean bundled;

    private NodeEmbedded() {
    }

    /**
     * 等价于原 RuntimeModule.NODEJS.require()：确认 libnode 随 APK 打包了即可。
     * 主进程不 dlopen libnode（只在 :nodejs 进程的 NodeService 里加载），省 40+MB 常驻内存。
     */
    public static void require() {
        if (isBundled()) return;
        throw new IllegalStateException("Node.js runtime is not bundled in this APK");
    }

    private static boolean isBundled() {
        synchronized (LOCK) {
            if (bundled != null) return bundled;
            Context context = Runtime.context();
            if (context == null) return false;
            // 直接用 zip 判断：包里有 lib/<任意abi>/libnode.so 即可
            try (ZipFile apk = new ZipFile(context.getApplicationInfo().sourceDir)) {
                for (java.util.Enumeration<? extends ZipEntry> e = apk.entries(); e.hasMoreElements(); ) {
                    String name = e.nextElement().getName();
                    if (name.startsWith("lib/") && name.endsWith("/libnode.so")) {
                        bundled = Boolean.TRUE;
                        return true;
                    }
                }
            } catch (IOException ignored) {
            }
            bundled = Boolean.FALSE;
            return false;
        }
    }

    /** 依次加载 libc++_shared → libnode → libnodebridge（后两者依赖前者）。只在 :nodejs 进程调用。 */
    public static void load() {
        synchronized (LOCK) {
            if (loaded) return;
            System.loadLibrary("c++_shared");
            System.loadLibrary("node");
            System.loadLibrary("nodebridge");
            loaded = true;
        }
    }

    public static boolean isLoaded() {
        synchronized (LOCK) {
            return loaded;
        }
    }

    /** 供 bootstrap 回报的 runtimePath（仅诊断用）：指向 APK 里的 lib 目录。 */
    public static String libraryPath(Context context) {
        String abi = android.os.Build.SUPPORTED_ABIS != null && android.os.Build.SUPPORTED_ABIS.length > 0 ? android.os.Build.SUPPORTED_ABIS[0] : "arm64-v8a";
        return context.getApplicationInfo().sourceDir + "!/lib/" + abi + "/libnode.so";
    }

    /** 把 assets/nodejs/bootstrap.js 落到 files/nodejs/runtime/bootstrap-v1.js。 */
    public static File extractBootstrap(Context context) throws IOException {
        File target = new File(context.getFilesDir(), "nodejs/runtime/bootstrap-v1.js");
        String bootstrap;
        try (InputStream input = context.getAssets().open("nodejs/bootstrap.js")) {
            bootstrap = Path.readOrThrow(input);
        }
        if (bootstrap.isEmpty()) throw new IOException("Node.js bootstrap asset is empty");
        Path.writeAtomically(target, bootstrap.getBytes(StandardCharsets.UTF_8));
        return target;
    }
}
