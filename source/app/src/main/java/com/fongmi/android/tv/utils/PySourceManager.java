package com.fongmi.android.tv.utils;

import android.net.Uri;
import android.text.TextUtils;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.bean.Site;
import com.github.catvod.utils.Crypto;
import com.github.catvod.utils.Path;
import com.github.catvod.utils.Prefers;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * 本地 PY 源：导入的 .py 落到应用私有目录（files/py），同时保留一份在 TV/py 供用户直接管理；
 * 私有副本保证 Python 进程一定能读到（不依赖存储权限），并作为 CMS 站点注入到点播配置里。
 *
 * 分两个组：
 *  - 普通组：files/py（同步 TV/py）
 *  - 隐私组：files/py_private，只有「启用隐私分组」时才注入到首页站点列表
 */
public class PySourceManager {

    /** 普通组站点 key 前缀。 */
    public static final String KEY_PREFIX = "pylocal_";
    /** 隐私组站点 key 前缀。 */
    public static final String KEY_PRIVATE = "pyprivate_";
    private static final String EXT = ".py";
    private static final String PREF_ORDER = "py_source_order";
    private static final String PREF_ORDER_PRIVATE = "py_private_order";
    private static final String PREF_PRIVATE_ENABLED = "py_private_enabled";
    private static List<Site> cache;
    private static long cacheStamp = -1;

    private static File mkdir(File dir) {
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    /** 普通组私有目录：Python 真正读取的文件在这里。 */
    public static File dir() {
        return mkdir(new File(Path.files(), "py"));
    }

    /** 隐私组目录（不进 TV/py，只有应用自己能读）。 */
    public static File privateDir() {
        return mkdir(new File(Path.files(), "py_private"));
    }

    /** 对用户可见的目录：TV/py，方便直接拷文件进去。 */
    public static File visibleDir() {
        return mkdir(new File(Path.tv(), "py"));
    }

    /** 隐私分组总开关：开 → 隐私组源进入首页站点；关 → 不进入。 */
    public static boolean isPrivateEnabled() {
        return Prefers.getBoolean(PREF_PRIVATE_ENABLED, false);
    }

    public static void setPrivateEnabled(boolean enabled) {
        Prefers.put(PREF_PRIVATE_ENABLED, enabled);
        invalidate();
    }

    /** 普通组文件列表（按拖出来的顺序）。 */
    public static List<File> list() {
        syncVisible();
        return applyOrder(files(dir()), PREF_ORDER);
    }

    /** 隐私组文件列表（按拖出来的顺序）。 */
    public static List<File> listPrivate() {
        return applyOrder(files(privateDir()), PREF_ORDER_PRIVATE);
    }

    /** 某个文件是否属于隐私组。 */
    public static boolean isPrivate(File file) {
        return file != null && file.getParentFile() != null && file.getParentFile().equals(privateDir());
    }

    /** 按用户拖出来的顺序排（Prefers 里存文件名列表），没记录过的追加在后面。 */
    private static List<File> applyOrder(List<File> items, String prefKey) {
        String saved = Prefers.getString(prefKey);
        if (TextUtils.isEmpty(saved)) return items;
        List<String> order = new ArrayList<>(Arrays.asList(saved.split("\n")));
        List<File> sorted = new ArrayList<>();
        for (String name : order) {
            for (File file : items) {
                if (file.getName().equals(name)) {
                    sorted.add(file);
                    break;
                }
            }
        }
        for (File file : items) if (!sorted.contains(file)) sorted.add(file);
        return sorted;
    }

    /** 保存拖拽后的顺序（只在文件列表层面记录，不改文件名，站点 key 不受影响）。 */
    public static void saveOrder(List<File> items) {
        saveOrder(items, PREF_ORDER);
    }

    public static void saveOrder(List<File> items, String prefKey) {
        StringBuilder builder = new StringBuilder();
        for (File file : items) {
            if (builder.length() > 0) builder.append('\n');
            builder.append(file.getName());
        }
        Prefers.put(prefKey, builder.toString());
        invalidate();
    }

    public static String orderKey(boolean privateGroup) {
        return privateGroup ? PREF_ORDER_PRIVATE : PREF_ORDER;
    }

    private static List<File> files(File dir) {
        File[] files = dir.listFiles((d, name) -> name.toLowerCase(Locale.ROOT).endsWith(EXT) && !name.startsWith("."));
        if (files == null) return new ArrayList<>();
        Arrays.sort(files, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
        return new ArrayList<>(Arrays.asList(files));
    }

    /** 把用户在 TV/py 里放的手动文件同步进私有目录（内容相同则跳过）。 */
    private static void syncVisible() {
        for (File source : files(visibleDir())) {
            File target = new File(dir(), source.getName());
            if (target.isFile() && target.length() == source.length() && target.lastModified() >= source.lastModified()) continue;
            try {
                Path.writeAtomically(target, source);
                target.setLastModified(source.lastModified());
            } catch (IOException ignored) {
            }
        }
    }

    public static boolean isLocalPy(Site site) {
        if (site == null || site.getKey() == null) return false;
        return site.getKey().startsWith(KEY_PREFIX) || site.getKey().startsWith(KEY_PRIVATE);
    }

    /** 本地 py 源对应的 CMS 站点，按目录时间戳缓存。隐私组只有启用时才返回。 */
    public static synchronized List<Site> sites() {
        File pub = dir();
        File pri = privateDir();
        boolean enabled = isPrivateEnabled();
        long stamp = pub.lastModified() * 31 + pub.list().length + (enabled ? pri.lastModified() * 17 + pri.list().length : 0);
        if (cache != null && stamp == cacheStamp) return new ArrayList<>(cache);
        List<Site> items = new ArrayList<>();
        for (File file : list()) items.add(site(file));
        if (enabled) for (File file : listPrivate()) items.add(site(file));
        cache = items;
        cacheStamp = stamp;
        return new ArrayList<>(items);
    }

    public static void invalidate() {
        cache = null;
        cacheStamp = -1;
    }

    public static Site site(File file) {
        boolean priv = isPrivate(file);
        String name = file.getName();
        name = name.substring(0, name.length() - EXT.length());
        Site site = Site.get((priv ? KEY_PRIVATE : KEY_PREFIX) + Crypto.md5(name), name);
        site.setApi(file.getAbsolutePath());
        site.type(3);
        return site;
    }

    /** 导入选中的 .py 文件到普通组：写私有目录 + 可见目录各一份，返回私有副本。 */
    public static File importUri(Uri uri) throws IOException {
        return importUri(uri, false);
    }

    /** 导入选中的 .py 文件到指定组。隐私组只写私有目录，不落到 TV/py。 */
    public static File importUri(Uri uri, boolean privateGroup) throws IOException {
        String name = sanitize(FileUtil.getDisplayName(uri, "source.py"));
        if (privateGroup) {
            File target = new File(privateDir(), name);
            Path.writeAtomically(target, uri);
            invalidate();
            return target;
        }
        File privateFile = new File(dir(), name);
        Path.writeAtomically(privateFile, uri);
        try {
            Path.writeAtomically(new File(visibleDir(), name), privateFile);
        } catch (IOException ignored) {
            // 存储权限未给时只保留私有副本，播放不受影响
        }
        invalidate();
        return privateFile;
    }

    private static String sanitize(String name) {
        if (TextUtils.isEmpty(name)) name = "source.py";
        int separator = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        if (separator >= 0) name = name.substring(separator + 1);
        name = name.replace('\0', '_');
        if (!name.toLowerCase(Locale.ROOT).endsWith(EXT)) name = name + EXT;
        return name;
    }

    public static boolean remove(File file) {
        if (file == null) return false;
        boolean priv = isPrivate(file);
        boolean removed = file.exists() && file.delete();
        if (!priv) {
            File visible = new File(visibleDir(), file.getName());
            if (visible.exists() && !visible.equals(file)) visible.delete();
        }
        invalidate();
        return removed;
    }

    /** 站点列表变化后刷新 App 内的站点与首页。 */
    public static void apply() {
        invalidate();
        App.post(() -> com.fongmi.android.tv.api.config.VodConfig.get().refreshLocalPy());
    }
}
