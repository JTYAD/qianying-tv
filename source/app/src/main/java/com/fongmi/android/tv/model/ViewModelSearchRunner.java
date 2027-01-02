package com.fongmi.android.tv.model;

import com.fongmi.android.tv.Constant;
import com.fongmi.android.tv.bean.Result;
import com.fongmi.android.tv.bean.Site;
import com.github.catvod.utils.Task;
import com.google.common.util.concurrent.Futures;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.common.util.concurrent.MoreExecutors;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Function;

final class ViewModelSearchRunner {

    private final List<Future<?>> futures;
    private final AtomicInteger epoch;

    ViewModelSearchRunner() {
        futures = new CopyOnWriteArrayList<>();
        epoch = new AtomicInteger(0);
    }

    void start(List<Site> sites, Function<Site, Callable<Result>> taskFactory, Consumer<Result> onResult) {
        start(sites, taskFactory, onResult, null);
    }

    /**
     * 2.5.1（TASK-07）：新增 onFinish —— 该站结束（成功 / 失败 / 超时 / 取消）时回调，供搜索页隐藏「空结果 / 失败 / 超时」的站点页签。
     * 失败不额外补发 Result.empty()（VodFallbackPolicy 复用同一 runner，补发会把换源列表清空）。
     */
    void start(List<Site> sites, Function<Site, Callable<Result>> taskFactory,
               Consumer<Result> onResult, Consumer<Site> onFinish) {
        int current = nextEpoch();
        cancelFutures();
        sites.forEach(site -> execute(taskFactory.apply(site), current, site, onResult, onFinish));
    }

    void stop() {
        nextEpoch();
        cancelFutures();
    }

    private int nextEpoch() {
        return epoch.incrementAndGet();
    }

    private void cancelFutures() {
        futures.forEach(future -> future.cancel(true));
        futures.clear();
    }

    private void execute(Callable<Result> callable, int current, Site site,
                         Consumer<Result> onResult, Consumer<Site> onFinish) {
        ListenableFuture<Result> future = Task.submitLarge(callable, Constant.TIMEOUT_SEARCH);
        futures.add(future);
        Futures.addCallback(future, Task.callback(
                result -> {
                    if (epoch.get() == current && onResult != null) onResult.accept(result);
                }
        ), MoreExecutors.directExecutor());
        if (onFinish != null) future.addListener(() -> {
            if (epoch.get() == current) onFinish.accept(site);
        }, MoreExecutors.directExecutor());
    }
}
