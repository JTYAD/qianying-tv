package com.fongmi.android.tv.player.mpv;

import android.net.Uri;

import com.fongmi.android.tv.setting.OutputSetting;
import com.github.catvod.utils.Path;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/** mpv.conf 读写；路径走 Path.mpv()（应用私有目录下的 mpv 文件夹）。 */
public final class MpvConfigFile {

    private static final String MPV_CONF = "mpv.conf";

    private MpvConfigFile() {
    }

    public static String read() {
        return Path.read(Path.mpv(MPV_CONF));
    }

    public static String read(Uri uri) throws IOException {
        try (InputStream input = Path.open(uri, "Unable to open mpv.conf")) {
            InputStreamReader reader = new InputStreamReader(input, StandardCharsets.UTF_8.newDecoder());
            StringBuilder content = new StringBuilder();
            char[] buffer = new char[8192];
            int count;
            while ((count = reader.read(buffer)) != -1) content.append(buffer, 0, count);
            return content.toString();
        }
    }

    public static boolean write(String content) {
        try {
            Path.writeAtomically(Path.mpv(MPV_CONF), content.getBytes(StandardCharsets.UTF_8));
            return true;
        } catch (IOException | SecurityException e) {
            return false;
        }
    }

    /** 一行里取 key=value 的 value（去掉首尾空白与行尾注释）；没有该 key 返回 null。 */
    public static String value(String content, String key) {
        if (content == null || content.isEmpty()) return null;
        for (String raw : content.split("\\r?\\n")) {
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            // 允许 --key=value 与 key=value 两种写法
            String body = line.startsWith("--") ? line.substring(2) : line;
            int eq = body.indexOf('=');
            if (eq <= 0) continue;
            String k = body.substring(0, eq).trim();
            if (!k.equalsIgnoreCase(key)) continue;
            String v = body.substring(eq + 1).trim();
            int hash = v.indexOf(" #");
            if (hash >= 0) v = v.substring(0, hash).trim();
            String q = "\"";
            if (v.length() >= 2 && v.startsWith(q) && v.endsWith(q)) v = v.substring(1, v.length() - 1);
            String s = "'";
            if (v.length() >= 2 && v.startsWith(s) && v.endsWith(s)) v = v.substring(1, v.length() - 1);
            return v;
        }
        return null;
    }

    /** 把输出设置对应的 mpv 选项写到新实例上（用户 mpv.conf 里的同名项优先级更低，会被这里覆盖）。 */
    public static void applyOutputOptions(MpvPlayer player) {
        if (player == null) return;
        String conf = read();
        // 用户 mpv.conf 先整份喂给 mpv（key=value 逐项），随后用 UI 上的开关覆盖关键项
        if (conf != null && !conf.isEmpty()) player.applyConfigText(conf);
        boolean gpuNext = OutputSetting.isMpvGpuNext();
        boolean vulkan = OutputSetting.isMpvVulkan();
        if (gpuNext) player.setOption("vo", "gpu-next");
        if (vulkan) {
            player.setOption("gpu-api", "vulkan");
        }
        if (OutputSetting.isAudioPassThrough()) {
            player.setOption("audio-spdif", "ac3,eac3,dts,dts-hd,truehd");
        }
    }

    public static File file() {
        return Path.mpv(MPV_CONF);
    }
}
