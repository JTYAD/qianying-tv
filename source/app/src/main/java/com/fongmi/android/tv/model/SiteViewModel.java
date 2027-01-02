package com.fongmi.android.tv.model;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.Constant;
import com.fongmi.android.tv.api.SiteApi;
import com.fongmi.android.tv.api.config.VodConfig;
import com.fongmi.android.tv.bean.Result;
import com.fongmi.android.tv.bean.Site;
import com.fongmi.android.tv.event.RefreshEvent;
import com.fongmi.android.tv.utils.Notify;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;

public class SiteViewModel extends ViewModel {

    private final MutableLiveData<Result> result;
    private final MutableLiveData<Result> search;
    private final MutableLiveData<Result> action;
    /** 2.5.1（TASK-07）：已「结束」的站点 key（成功 / 失败 / 超时），搜索页据此把没结果的站点页签隐藏掉。 */
    private final MutableLiveData<Set<String>> finishedSites;

    private final ViewModelTaskRunner<TaskType> tasks;
    private final ViewModelSearchRunner searches;
    private boolean loadingHome;

    public SiteViewModel() {
        result = new MutableLiveData<>();
        search = new MutableLiveData<>();
        action = new MutableLiveData<>();
        finishedSites = new MutableLiveData<>();
        tasks = new ViewModelTaskRunner<>(TaskType.class, App::post);
        searches = new ViewModelSearchRunner();
    }

    public LiveData<Result> getResult() {
        return result;
    }

    public LiveData<Result> getSearch() {
        return search;
    }

    public LiveData<Result> getAction() {
        return action;
    }

    /** 2.5.1：站点完成信号（只增不减的集合快照，每次 setValue 新 Set 对象保证观察者收到）。 */
    public LiveData<Set<String>> getFinishedSites() {
        return finishedSites;
    }

    public SiteViewModel init() {
        search.setValue(null);
        result.setValue(null);
        action.setValue(null);
        return this;
    }

    public void homeContent() {
        loadingHome = true;
        loadHomeContent(VodConfig.get().getHome(), false);
    }

    public void refreshHomeContent(Site site) {
        if (!site.isEmpty()) loadHomeContent(site, true);
    }

    private void loadHomeContent(Site site, boolean notifyCategories) {
        if (!notifyCategories && tryCachedHome(site, false)) return;
        tasks.execute(TaskType.RESULT, Constant.TIMEOUT_VOD, () -> SiteApi.homeContent(site), value -> onHomeContent(site.getKey(), value, notifyCategories), this::handleHomeError);
    }

    /** 首页内容短时缓存：同一站点 15 秒内重复进入首页直接用上次结果，不再重新请求（切回来不卡）。 */
    private static final String CACHE_SITE = "home_cache_site";
    private static final String CACHE_TIME = "home_cache_time";
    private static final String CACHE_BODY = "home_cache_body";

    private boolean tryCachedHome(Site site, boolean notifyCategories) {
        if (site == null || site.isEmpty()) return false;
        String cachedSite = com.github.catvod.utils.Prefers.getString(CACHE_SITE, "");
        if (!site.getKey().equals(cachedSite)) return false;
        long time = com.github.catvod.utils.Prefers.getLong(CACHE_TIME, 0);
        if (System.currentTimeMillis() - time > 15_000) return false;
        String json = com.github.catvod.utils.Prefers.getString(CACHE_BODY, "");
        if (json.isEmpty()) return false;
        try {
            Result value = Result.fromJson(json);
            if (value.getList().isEmpty() && value.getTypes().isEmpty()) return false;
            loadingHome = false;
            onHomeContent(site.getKey(), value, notifyCategories);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private void cacheHome(String json) {
        if (json == null || json.isEmpty() || json.length() > 512 * 1024) return;
        com.github.catvod.utils.Prefers.put(CACHE_TIME, System.currentTimeMillis());
        com.github.catvod.utils.Prefers.put(CACHE_BODY, json);
    }

    private void onHomeContent(String siteKey, Result value, boolean notifyCategories) {
        boolean success = value.getCode() == 0;
        if (!loadingHome && !success) return;
        loadingHome = false;
        if (success) {
            com.github.catvod.utils.Prefers.put(CACHE_SITE, siteKey);
            cacheHome(value.toString());
        }
        result.setValue(value);
        if (notifyCategories && success) RefreshEvent.homeContentLoaded(siteKey, value);
    }

    private void handleHomeError(Throwable error) {
        MutableLiveData<Result> output = loadingHome ? result : null;
        loadingHome = false;
        handleError(TaskType.RESULT, output, error);
    }

    public void categoryContent(String key, String tid, String page, boolean filter, HashMap<String, String> extend) {
        execute(TaskType.RESULT, result, () -> SiteApi.categoryContent(key, tid, page, filter, extend));
    }

    public void action(String key, String act) {
        execute(TaskType.ACTION, action, () -> SiteApi.action(key, act));
    }

    public void detailContent(String key, String id) {
        execute(TaskType.RESULT, result, () -> SiteApi.detailContent(key, id));
    }

    public void searchContent(Site site, String keyword, boolean quick, String page) {
        execute(TaskType.RESULT, result, new SearchTask(site, keyword, quick, page));
    }

    public void searchContent(List<Site> sites, String keyword, boolean quick) {
        // 2.4.6：多站点搜索的结果改成一个一个 setValue 发出去 —— postValue 在并发回调里会被合并（只留最后一个），
        // 几个站点几乎同时返回时，前面的结果就丢了（站点页空白）
        finishedSites.setValue(Collections.emptySet());
        searches.start(sites, site -> new SearchTask(site, keyword, quick, "1"),
                result -> App.post(() -> search.setValue(result)),
                site -> App.post(() -> {
                    Set<String> current = new HashSet<>();
                    Set<String> old = finishedSites.getValue();
                    if (old != null) current.addAll(old);
                    current.add(site.getKey());
                    finishedSites.setValue(current);
                }));
    }

    private void execute(TaskType type, MutableLiveData<Result> liveData, Callable<Result> callable) {
        tasks.execute(type, Constant.TIMEOUT_VOD, callable, liveData::setValue, error -> handleError(type, liveData, error));
    }

    private void handleError(TaskType type, MutableLiveData<Result> liveData, Throwable error) {
        String message = Notify.getError(error);
        if (liveData != null) liveData.setValue(message == null ? Result.empty() : Result.error(message));
        if (type == TaskType.RESULT && message != null) Notify.show(message);
        error.printStackTrace();
    }

    public void stopSearch() {
        searches.stop();
    }

    @Override
    protected void onCleared() {
        stopSearch();
        tasks.cancelAll();
        finishedSites.setValue(Collections.emptySet());
    }

    private record SearchTask(Site site, String keyword, boolean quick, String page) implements Callable<Result> {

        @Override
        public Result call() throws Exception {
            if (quick && !site.isQuickSearch()) return Result.empty();
            return SiteApi.searchContent(site, keyword, quick, page);
        }
    }

    private enum TaskType {RESULT, ACTION}
}
