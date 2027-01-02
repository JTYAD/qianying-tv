package com.fongmi.android.tv.browse;

import android.text.TextUtils;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.media3.common.MediaItem;

import com.fongmi.android.tv.api.config.VodConfig;
import com.fongmi.android.tv.utils.SearchSites;
import com.github.catvod.utils.Task;
import com.github.catvod.utils.Trans;
import com.google.common.collect.ImmutableList;
import com.google.common.util.concurrent.FutureCallback;
import com.google.common.util.concurrent.Futures;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.common.util.concurrent.MoreExecutors;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/**
 * 2.5.1（TV 搜索「先到先出」）：按完成顺序收集站点结果，首批 / 每批增量回调（BrowseLibrary 借此 notifySearchResultChanged 让 TV 分批刷新），
 * 提交顺序走 SearchSites.searchable()（PY 站优先、限前 15 站、单站 8s），同关键词 60s 缓存。
 */
final class BrowseSearch {

    private static final int CATALOG_LIMIT = 50;
    private static final int MAX_SEARCH_SITES = 15;
    private static final int FIRST_BATCH_COUNT = 2;
    private static final long FIRST_BATCH_SECONDS = 2;
    private static final long TOTAL_SECONDS = 8;
    private static final long SITE_TIMEOUT_SECONDS = 8;
    private static final long CACHE_TTL_MS = TimeUnit.SECONDS.toMillis(60);

    private static final Map<String, CacheEntry> results = new ConcurrentHashMap<>();
    private static final Map<String, MediaItem> items = new ConcurrentHashMap<>();
    private static final Set<ListenableFuture<?>> requests = ConcurrentHashMap.newKeySet();
    private static int generation;

    private record CacheEntry(long time, ImmutableList<MediaItem> items) {
    }

    static void clear() {
        synchronized (results) {
            generation++;
            requests.forEach(future -> future.cancel(true));
            requests.clear();
            items.clear();
            results.clear();
        }
    }

    @NonNull
    static ImmutableList<MediaItem> search(@NonNull String query) {
        return search(query, null);
    }

    @NonNull
    static ImmutableList<MediaItem> search(@NonNull String query, @Nullable Consumer<Integer> onUpdate) {
        String keyword = key(query);
        if (TextUtils.isEmpty(keyword) || Thread.currentThread().isInterrupted()) return ImmutableList.of();
        int current;
        synchronized (results) {
            current = generation;
        }
        CacheEntry cached = results.get(keyword);
        if (cached != null && System.currentTimeMillis() - cached.time < CACHE_TTL_MS) {
            if (onUpdate != null) onUpdate.accept(cached.items.size());
            return cached.items;
        }
        VodConfig.get().ensureLoaded();
        synchronized (results) {
            if (current != generation || Thread.currentThread().isInterrupted()) return ImmutableList.of();
        }
        List<ListenableFuture<List<MediaItem>>> futures = submitSearches(query);
        synchronized (results) {
            if (current == generation) requests.addAll(futures);
            else {
                futures.forEach(future -> future.cancel(true));
                return ImmutableList.of();
            }
        }

        List<MediaItem> found = new CopyOnWriteArrayList<>();
        AtomicInteger completed = new AtomicInteger();
        CountDownLatch firstReady = new CountDownLatch(1);
        Set<ListenableFuture<List<MediaItem>>> pending = ConcurrentHashMap.newKeySet();
        pending.addAll(futures);

        long start = System.nanoTime();
        long firstDeadline = start + TimeUnit.SECONDS.toNanos(FIRST_BATCH_SECONDS);
        long totalDeadline = start + TimeUnit.SECONDS.toNanos(TOTAL_SECONDS);

        for (ListenableFuture<List<MediaItem>> future : futures) {
            Futures.addCallback(future, new FutureCallback<List<MediaItem>>() {
                @Override
                public void onSuccess(List<MediaItem> result) {
                    if (result != null) found.addAll(result);
                    onFinished(future, current, keyword, found, pending, completed, firstReady, onUpdate);
                }

                @Override
                public void onFailure(@NonNull Throwable error) {
                    if (!(error instanceof CancellationException)) Log.w("BrowseSearch", "Unable to search media source", error);
                    onFinished(future, current, keyword, found, pending, completed, firstReady, onUpdate);
                }
            }, MoreExecutors.directExecutor());
        }

        // 等首批：至少 FIRST_BATCH_COUNT 个站返回，或 FIRST_BATCH_SECONDS 到点
        try {
            firstReady.await(Math.max(0, firstDeadline - System.nanoTime()), TimeUnit.NANOSECONDS);
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            return ImmutableList.of();
        }

        synchronized (results) {
            requests.removeAll(futures);
            if (current != generation || Thread.currentThread().isInterrupted()) return ImmutableList.of();
        }
        // 兜底发布：即使 0 个站点返回，也要通知一次（空列表）
        ImmutableList<MediaItem> first = publish(current, keyword, found, onUpdate);

        // 后台收尾：继续收集到 TOTAL_SECONDS，每完成一个站就增量刷新；到点取消未完成的
        long remain = Math.max(0, totalDeadline - System.nanoTime());
        Task.scheduler().schedule(() -> {
            synchronized (results) {
                if (current != generation) return;
                futures.forEach(future -> future.cancel(true));
                requests.removeAll(futures);
            }
            publish(current, keyword, found, onUpdate);
        }, remain, TimeUnit.NANOSECONDS);

        return first;
    }

    private static void onFinished(ListenableFuture<List<MediaItem>> future, int current, String keyword,
                                   List<MediaItem> found, Set<ListenableFuture<List<MediaItem>>> pending,
                                   AtomicInteger completed, CountDownLatch firstReady,
                                   @Nullable Consumer<Integer> onUpdate) {
        pending.remove(future);
        // 达到首批数量，或所有任务都已结束时立即放行（只配 1 个可搜站时不会白等 2 秒）
        if (completed.incrementAndGet() >= FIRST_BATCH_COUNT || pending.isEmpty()) firstReady.countDown();
        publish(current, keyword, found, onUpdate);
    }

    private static ImmutableList<MediaItem> publish(int current, String keyword, List<MediaItem> found,
                                                    @Nullable Consumer<Integer> onUpdate) {
        // CopyOnWriteArrayList 不支持 sort，必须拷贝成 ArrayList 再交给 selectResults
        ImmutableList<MediaItem> snapshot = selectResults(new ArrayList<>(found), keyword);
        synchronized (results) {
            if (current != generation) return ImmutableList.of();
            results.put(keyword, new CacheEntry(System.currentTimeMillis(), snapshot));
            snapshot.forEach(item -> items.put(item.mediaId, item));
        }
        if (onUpdate != null) onUpdate.accept(snapshot.size());
        return snapshot;
    }

    private static List<ListenableFuture<List<MediaItem>>> submitSearches(String query) {
        List<ListenableFuture<List<MediaItem>>> futures = new ArrayList<>();
        futures.add(Task.largeExecutor().submit(() -> LiveBrowse.search(key(query))));
        long siteTimeout = TimeUnit.SECONDS.toMillis(SITE_TIMEOUT_SECONDS);
        SearchSites.searchable().stream().limit(MAX_SEARCH_SITES).forEach(site ->
                futures.add(Task.submitLarge(() -> VodBrowse.search(site, query.trim()), siteTimeout)));
        return futures;
    }

    private static ImmutableList<MediaItem> selectResults(List<MediaItem> found, String keyword) {
        found.sort((a, b) -> score(b, keyword) - score(a, keyword));
        ImmutableList.Builder<MediaItem> selected = ImmutableList.builder();
        int live = 0, vod = 0;
        for (MediaItem item : found) if (item.mediaId.startsWith(LiveBrowse.LIVE_CH) ? live++ < CATALOG_LIMIT : vod++ < CATALOG_LIMIT) selected.add(item);
        return selected.build();
    }

    @NonNull
    static ImmutableList<MediaItem> getResults(@NonNull String query, int page, int pageSize) {
        CacheEntry entry = results.get(key(query));
        return BrowseTree.page(entry == null ? ImmutableList.<MediaItem>of() : entry.items, page, pageSize);
    }

    @Nullable
    static MediaItem getItem(@NonNull String mediaId) {
        return items.get(mediaId);
    }

    private static int score(MediaItem item, String keyword) {
        CharSequence title = item.mediaMetadata.title;
        String name = title == null ? "" : key(title.toString());
        return name.equals(keyword) ? 2 : name.contains(keyword) ? 1 : 0;
    }

    static String key(String query) {
        return Trans.t2s(query).trim().toLowerCase(Locale.ROOT);
    }
}
