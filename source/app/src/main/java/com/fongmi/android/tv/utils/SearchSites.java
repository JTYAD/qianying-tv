package com.fongmi.android.tv.utils;

import com.fongmi.android.tv.api.config.VodConfig;
import com.fongmi.android.tv.bean.Site;

import java.util.ArrayList;
import java.util.List;

/**
 * 搜索结果页要用到的站点列表。
 * 规则（2.4.5 起）：可搜索的站点里，PY 接口站点（api 是 .py / 本地 py 源 key）排到最前，点播源等其余站点排后面，
 * 各自保持配置里的原顺序（只调整 py 的位置，不改其它站点的相对次序）。
 */
public final class SearchSites {

    private SearchSites() {
    }

    public static List<Site> searchable() {
        List<Site> sites = new ArrayList<>();
        List<Site> py = new ArrayList<>();
        for (Site site : VodConfig.get().getSites()) {
            if (!site.isSearchable()) continue;
            if (isPy(site)) py.add(site);
            else sites.add(site);
        }
        // 2.4.5：PY 站点排前面，点播源（及其它站点）排后面
        py.addAll(sites);
        return py;
    }

    /** 是否 PY 接口站点：本地 py 源（pylocal_ / pyprivate_）或 api 指向 .py 文件的 jar 源。 */
    public static boolean isPy(Site site) {
        if (site == null) return false;
        if (PySourceManager.isLocalPy(site)) return true;
        String api = site.getApi();
        return api != null && api.contains(".py");
    }
}
