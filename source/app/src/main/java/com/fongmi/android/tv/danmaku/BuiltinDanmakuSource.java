package com.fongmi.android.tv.danmaku;

import android.text.TextUtils;
import android.util.LruCache;

import java.util.ArrayList;
import java.util.List;

/**
 * 内置弹幕采集器（Tier 2）：不填接口、零密钥、零部署，播放时自动从公版渠道采集。
 * 目前接入的是 B 站公版（{@link BiliPublicSource}：search → pagelist 精确集号 → list.so XML）；
 * 结果缓存 10 分钟（同一部片切集/重进秒出）。
 */
public final class BuiltinDanmakuSource {

    private static final long CACHE_TTL = 10 * 60 * 1000L;

    private static final class Entry {
        final List<DanmakuItem> items;
        final long expiresAt;

        Entry(List<DanmakuItem> items, long expiresAt) {
            this.items = items;
            this.expiresAt = expiresAt;
        }
    }

    private static final LruCache<String, Entry> CACHE = new LruCache<>(48);

    private BuiltinDanmakuSource() {
    }

    /** deadlineMs：0 = 不限（按 15 秒算）。命中 10 分钟缓存时秒回。 */
    public static List<DanmakuItem> load(String name, String episode, long deadlineMs) {
        if (TextUtils.isEmpty(name)) return new ArrayList<>();
        String key = name + "|" + (episode == null ? "" : episode);
        Entry cached = CACHE.get(key);
        if (cached != null && cached.expiresAt > System.currentTimeMillis()) return new ArrayList<>(cached.items);
        long deadline = deadlineMs > 0 ? deadlineMs : System.currentTimeMillis() + 15000L;
        if (System.currentTimeMillis() >= deadline) return new ArrayList<>();
        List<DanmakuItem> items = BiliPublicSource.load(name, episode, deadline);
        // 空结果也短缓存 45 秒：失败后 key 已清空会重试，避免 READY/detail 连续触发时反复打公版接口
        long ttl = items.isEmpty() ? 45_000L : CACHE_TTL;
        CACHE.put(key, new Entry(new ArrayList<>(items), System.currentTimeMillis() + ttl));
        return items;
    }
}
