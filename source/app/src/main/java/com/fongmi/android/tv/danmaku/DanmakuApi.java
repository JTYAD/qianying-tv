package com.fongmi.android.tv.danmaku;

import android.text.TextUtils;
import android.util.Base64;
import android.util.LruCache;

import com.fongmi.android.tv.api.config.VodConfig;
import com.fongmi.android.tv.bean.Danmaku;
import com.fongmi.android.tv.setting.DanmakuSetting;
import com.github.catvod.net.OkHttp;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletionService;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * 弹幕来源查询（内置自动策略，界面不再提供类型选择）：
 *  - 优先用搜索接口（GET/POST，返回 [{name,url}]，用户可在设置里填）
 *  - 拿不到结果时自动回落弹弹Play v2（/api/v2/search/episodes + /api/v2/comment）
 */
public final class DanmakuApi {

    private static final MediaType FORM = MediaType.parse("application/x-www-form-urlencoded");

    /** 弹幕搜索/下载并发池（全场共用；2.3.6 起 12 线程：多接口 × 多关键词并发竞速，daemon 不拖住进程退出）。 */
    private static final ExecutorService EXECUTOR = Executors.newFixedThreadPool(12, r -> {
        Thread thread = new Thread(r, "danmaku-net");
        thread.setDaemon(true);
        return thread;
    });

    // ---------------------------------------------------------------- 2.2.0 分层超时

    /** 单次请求默认超时（TASK-03）：由 DanmakuSetting.getTimeoutMs() 提供，默认 25s，可调 15–60s。 */
    public static final long TIMEOUT_MIN_MS = 15000;
    public static final long TIMEOUT_MAX_MS = 60000;
    /** 拿到第一个非空结果后只再等 3 秒收其他接口（不等最慢接口）。 */
    private static final long SEARCH_GRACE_MS = 3000;
    /** 自动加载（搜索 + 下载两阶段）共享的总预算，避免串起来等太久。 */
    public static final long TOTAL_BUDGET_MS = 45000;
    /** 「检测」统一 60s 超时，弱网不误判接口不可用。 */
    public static final long DETECT_TIMEOUT_MS = 60000;
    /** 2.3.6：零配置自动弹幕（Tier 1 用户接口/弹弹Play → Tier 2/3 内置采集器/B站公版）的全局硬截止。 */
    public static final long HARD_BUDGET_MS = 20000L;
    /** 单条弹幕内容响应体上限（TASK-07）。 */
    private static final int MAX_BODY_BYTES = 8 * 1024 * 1024;

    // ---------------------------------------------------------------- 2.2.0 缓存（TASK-02）

    private static final long SEARCH_CACHE_TTL_OK = 30 * 60 * 1000L;
    private static final long CACHE_TTL_EMPTY = 45 * 1000L;
    private static final long LOAD_CACHE_TTL_OK = 2 * 60 * 60 * 1000L;

    /** 带过期时间的缓存项：value 为内容；error 非空表示「上次失败」，在 TTL 内直接复用失败原因。 */
    private static final class CacheEntry<T> {
        final T value;
        final long expiresAt;
        final String error;

        CacheEntry(T value, long expiresAt) {
            this(value, expiresAt, null);
        }

        CacheEntry(T value, long expiresAt, String error) {
            this.value = value;
            this.expiresAt = expiresAt;
            this.error = error;
        }

        boolean expired() {
            return System.currentTimeMillis() > expiresAt;
        }
    }

    private static final LruCache<String, CacheEntry<List<Danmaku>>> SEARCH_CACHE = new LruCache<>(128);
    private static final LruCache<String, CacheEntry<List<DanmakuItem>>> LOAD_CACHE = new LruCache<>(64);

    // ---------------------------------------------------------------- 2.2.0 在途请求（TASK-02）

    /** 播放路径（自动加载 / 手动加载 / 搜索弹窗）的在途请求。 */
    private static final CopyOnWriteArrayList<Call> ACTIVE_CALLS = new CopyOnWriteArrayList<>();
    /** 「检测」在途请求：与播放路径分开，避免 cancelAll 误伤检测、或关对话框误伤播放（TASK-09）。 */
    private static final CopyOnWriteArrayList<Call> DETECT_CALLS = new CopyOnWriteArrayList<>();

    /** 按超时档位复用的 OkHttpClient（跟随重定向，TASK-02）。 */
    private static final ConcurrentHashMap<Long, OkHttpClient> CLIENTS = new ConcurrentHashMap<>();

    private DanmakuApi() {
    }

    /** 2.1.10：弹幕请求要跟随重定向（不少弹幕站 http → https 用 301）。2.2.0：按 timeout 复用同一实例。 */
    private static OkHttpClient netClient(long timeout) {
        OkHttpClient cached = CLIENTS.get(timeout);
        if (cached != null) return cached;
        OkHttpClient created = OkHttp.client(false, timeout).newBuilder()
                .followRedirects(true).followSslRedirects(true).build();
        OkHttpClient existing = CLIENTS.putIfAbsent(timeout, created);
        return existing != null ? existing : created;
    }

    private interface ResponseHandler<T> {
        T handle(Response response) throws IOException;
    }

    /** 统一发请求：注册 Call（按 detect 分到不同追踪列表）→ 执行 → finally 移除。 */
    private static <T> T call(Request request, long timeout, boolean detect, ResponseHandler<T> handler) throws IOException {
        Call call = netClient(timeout).newCall(request);
        CopyOnWriteArrayList<Call> tracker = detect ? DETECT_CALLS : ACTIVE_CALLS;
        tracker.add(call);
        try (Response response = call.execute()) {
            return handler.handle(response);
        } finally {
            tracker.remove(call);
        }
    }

    /** 取消所有播放路径在途请求（换集 / 换线路 / 退出播放页时调用）。 */
    public static void cancelAll() {
        for (Call call : ACTIVE_CALLS) {
            try {
                call.cancel();
            } catch (Exception ignored) {
            }
        }
        ACTIVE_CALLS.clear();
    }

    /** 取消所有「检测」在途请求（关闭弹幕设置面板 / 重新点检测时调用）。 */
    public static void cancelDetection() {
        for (Call call : DETECT_CALLS) {
            try {
                call.cancel();
            } catch (Exception ignored) {
            }
        }
        DETECT_CALLS.clear();
    }

    /** 把任务提交到弹幕并发池（「检测」并发化用，TASK-09）。 */
    public static <T> Future<T> submit(Callable<T> task) {
        return EXECUTOR.submit(task);
    }

    /** 自动加载（搜索 + 下载两阶段）共享的总预算截止时刻。 */
    public static long newLoadBudget() {
        return System.currentTimeMillis() + TOTAL_BUDGET_MS;
    }

    private static long timeoutMs(boolean detect) {
        return detect ? DETECT_TIMEOUT_MS : DanmakuSetting.getTimeoutMs();
    }

    // ---------------------------------------------------------------- 搜索

    /**
     * 搜索弹幕来源：
     *  - 自动采集开（DanmakuSetting.isAuto()）：先按用户填写的搜索接口试探，再用内置弹弹Play v2 兜底；
     *  - 自动采集关：只用用户填写的搜索接口，没有接口就返回空。
     * 返回的 Danmaku 里 name 是名称、url 是弹幕文件地址。
     */
    public static List<Danmaku> search(String name, String episode) throws IOException {
        return search(name, episode, false, 0L);
    }

    /** force=true：跳过缓存重新联网（手动「重新加载 / 搜索弹幕」）。 */
    public static List<Danmaku> search(String name, String episode, boolean force) throws IOException {
        return search(name, episode, force, 0L);
    }

    /**
     * @param force      true = 跳过缓存（手动重新加载）
     * @param deadlineMs 0 = 不限制；自动加载时由调用方传入同一总预算截止时刻（TASK-03）
     */
    public static List<Danmaku> search(String name, String episode, boolean force, long deadlineMs) throws IOException {
        return search(name, episode, force, deadlineMs, false);
    }

    /** detect=true：「检测」用（60s 超时 + 检测 Call 集合，不走缓存）。 */
    public static List<Danmaku> search(String name, String episode, boolean force, long deadlineMs, boolean detect) throws IOException {
        if (TextUtils.isEmpty(name)) return new ArrayList<>();
        // 集数备注不能整句当集数丢给接口：TV 首次 READY 时 history 往往还没到，episode 为空；
        // 手机 history 先到，episode 是「更新至12集」这类备注整句，接口按 episode 一筛就全没了
        // → 同一个视频表现为 TV 有弹幕、手机「没有找到当前视频的弹幕源」。
        // 上游写法：片名/集数先繁转简再丢给接口（手机系统是繁体时标题常是繁体，接口多半只认简体）
        try {
            String s = com.github.catvod.utils.Trans.t2s(name);
            if (!TextUtils.isEmpty(s)) name = s;
        } catch (Throwable ignored) {
        }
        String ep = cleanEpisode(episode);
        try {
            String s = com.github.catvod.utils.Trans.t2s(ep);
            if (s != null) ep = s;
        } catch (Throwable ignored) {
        }
        List<String> apis = collectApis();
        String cacheKey = name + "|" + ep + "|" + TextUtils.join(",", apis);
        if (!force && !detect) {
            CacheEntry<List<Danmaku>> cached = SEARCH_CACHE.get(cacheKey);
            if (cached != null && !cached.expired()) return new ArrayList<>(cached.value);
        }
        // 接口 × 片名变体 × 带不带集数 全部并发发出（2.2.0：grace 3s 后收尾，总预算受 deadlineMs 约束）
        List<String> keywords = nameVariants(name);
        List<Danmaku> items = searchApisParallel(apis, keywords, ep, deadlineMs, detect);
        if (items.isEmpty() && DanmakuSetting.isAuto()) {
            for (String keyword : keywords) {
                if (deadlineMs > 0 && System.currentTimeMillis() >= deadlineMs) break;
                try {
                    addAll(items, searchDandan(keyword, ep, detect));
                } catch (Exception ignored) {
                }
                if (!items.isEmpty()) break;
            }
        }
        // 2.4.4：候选按「标题匹配 + 集号」打分重排（缓存里存的即是已排序结果）
        rankCandidates(items, name, ep);
        if (!detect) {
            long ttl = items.isEmpty() ? CACHE_TTL_EMPTY : SEARCH_CACHE_TTL_OK;
            SEARCH_CACHE.put(cacheKey, new CacheEntry<>(new ArrayList<>(items), System.currentTimeMillis() + ttl));
        }
        return items;
    }

    private static List<Danmaku> searchApisParallel(List<String> apis, List<String> keywords, String ep, long budgetDeadlineMs, boolean detect) {
        if (apis.isEmpty() || keywords.isEmpty()) return new ArrayList<>();
        // 2.3.6：接口超过 4 个时每个接口只跑 1 个关键词（片名变体交给下面的接口自己理解），避免请求爆炸把并发池占满
        if (apis.size() > 4 && keywords.size() > 1) keywords = keywords.subList(0, 1);
        CompletionService<List<Danmaku>> completion = new ExecutorCompletionService<>(EXECUTOR);
        List<Future<List<Danmaku>>> futures = new ArrayList<>();
        for (String keyword : keywords) {
            for (String api : apis) {
                futures.add(completion.submit(() -> searchGeneric(api, keyword, "", detect)));
                if (!ep.isEmpty()) futures.add(completion.submit(() -> searchGeneric(api, keyword, ep, detect)));
            }
        }
        List<List<Danmaku>> groups = new ArrayList<>();
        long deadline = System.currentTimeMillis() + timeoutMs(detect);
        if (budgetDeadlineMs > 0) deadline = Math.min(deadline, budgetDeadlineMs);
        long graceEnd = 0;
        try {
            for (int i = 0; i < futures.size(); i++) {
                long now = System.currentTimeMillis();
                long until = graceEnd > 0 ? Math.min(deadline, graceEnd) : deadline;
                long remain = until - now;
                if (remain <= 0) break;
                Future<List<Danmaku>> done = completion.poll(remain, TimeUnit.MILLISECONDS);
                if (done == null) break;
                List<Danmaku> result;
                try {
                    result = done.get();
                } catch (Exception e) {
                    continue;
                }
                if (result == null || result.isEmpty()) continue;
                groups.add(result);
                if (graceEnd == 0) graceEnd = System.currentTimeMillis() + SEARCH_GRACE_MS;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        for (Future<List<Danmaku>> future : futures) future.cancel(true);
        return interleave(groups);
    }

    /**
     * 2.4.4：候选打分重排（纯 CPU，零额外网络）—— 只排序，不删除、不新增条目，稳定排序（同分保持原顺序）。
     * 每条候选：matchScore = clamp(match(标题) + episodeScore(集号), -100, 160)。
     */
    private static List<Danmaku> rankCandidates(List<Danmaku> items, String name, String episode) {
        if (items == null || items.isEmpty()) return items;
        DanmakuMatcher.TitleQuery q = DanmakuMatcher.parseQuery(name, episode);
        for (Danmaku item : items) {
            int title = DanmakuMatcher.match(item.getName(), q).score;
            int ep = DanmakuMatcher.episodeScore(item.getName(), episode, q.querySeason);
            item.setMatchScore(Math.max(-100, Math.min(160, title + ep)));
        }
        items.sort(Comparator.comparingInt(Danmaku::getMatchScore).reversed());
        return items;
    }

    /** 2.4.4：按 matchScore 稳定降序（TimSort）。 */
    private static void sortByScore(List<Danmaku> items) {
        if (items == null || items.size() < 2) return;
        items.sort(Comparator.comparingInt(Danmaku::getMatchScore).reversed());
    }

    /**
     * 2.1.10：把各接口的候选合并起来（以前拿到第一个非空就 break：若那个接口的候选下载全失败——比如 301/超时，
     * 其它接口本来能用的候选根本没机会被试）。按接口轮流取（第 1 条各接口、第 2 条各接口…），按 url 去重，最多 10 条
     * （pickAndLoad 并发试的条数上限）。
     */
    private static List<Danmaku> interleave(List<List<Danmaku>> groups) {
        List<Danmaku> merged = new ArrayList<>();
        if (groups.isEmpty()) return merged;
        Set<String> seen = new HashSet<>();
        int max = 0;
        for (List<Danmaku> group : groups) max = Math.max(max, group.size());
        outer:
        for (int i = 0; i < max; i++) {
            for (List<Danmaku> group : groups) {
                if (i >= group.size()) continue;
                Danmaku item = group.get(i);
                if (item == null || item.isEmpty()) continue;
                if (!seen.add(item.getUrl())) continue;
                merged.add(item);
                if (merged.size() >= 10) break outer;
            }
        }
        return merged;
    }

    /** 片名的几种搜索写法：原名、去掉「No.1 / 热播#1 / 1.」这类榜单前缀的名字，以及本地文件名风格标题清洗出来的片名。 */
    private static List<String> nameVariants(String name) {
        List<String> list = new ArrayList<>();
        if (TextUtils.isEmpty(name)) return list;
        addVariant(list, name);
        String stripped = name.replaceFirst("^\\s*(No\\.\\s*\\d+|热播\\s*#?\\s*\\d+|#?\\s*\\d+|\\d+\\.)\\s*[:：.、\\-]?\\s*", "").trim();
        addVariant(list, stripped);
        // 2.1.10：本地文件/文件名风格标题（如「地心游记 Journey.to.the.Center.of.the.Earth.1959.1080p.DSNP.WEB-DL.H264.DDP5.1 · 7.9G · MKV」）
        // 拆出更干净的片名变体，否则整串丢给接口全搜不到
        for (String base : new ArrayList<>(list)) {
            String head = base;
            int dot = head.indexOf(" · ");
            if (dot > 0) head = head.substring(0, dot).trim();
            addVariant(list, head);
            // 去掉英文 dot-separated 文件名部分（"Journey.to.the.Center.of.the.Earth.1959.1080p…"）→ 剩下的中文片名
            String noFile = head.replaceFirst("\\s+[A-Za-z0-9][A-Za-z0-9.\\-\\[\\]()_]*\\.[A-Za-z0-9._\\-]+.*$", "").trim();
            addVariant(list, noFile);
            // 去掉清晰度/编码/大小等 tag，得到更干净的名字
            String clean = base.replaceAll("(?i)\\b(1080p|720p|2160p|4k|web-?dl|webrip|bluray|bdrip|hdtv|remux|h\\.?26[45]|hevc|x26[45]|ddp?\\d(\\.\\d)?|ac3|aac|dts|hdr|10bit|60fps|dsnp)\\b", " ")
                    .replaceAll("[\\s._\\-·|]+", " ").trim();
            addVariant(list, clean);
        }
        return list;
    }

    private static void addVariant(List<String> list, String value) {
        if (value == null) return;
        String text = value.trim();
        if (text.isEmpty()) return;
        if (!list.contains(text)) list.add(text);
    }

    private static void addAll(List<Danmaku> target, List<Danmaku> items) {
        if (items == null) return;
        for (Danmaku item : items) if (item != null && !item.isEmpty() && !target.contains(item)) target.add(item);
    }

    /** 只留「第1集」「12」这种干净集数；更新至xx集 / 已完结 / HD 等整句备注一律当空。 */
    private static String cleanEpisode(String episode) {
        if (TextUtils.isEmpty(episode)) return "";
        String ep = episode.trim();
        if (ep.isEmpty() || ep.length() > 6) return "";
        if (ep.matches(".*(更新|完结|共|全集|集数|正片|预告|花絮|HD|TC|TS|BD).*")) return "";
        return ep;
    }

    /**
     * 所有候选搜索接口：用户填写的接口列表 + 旧单条接口 + 配置（vod config）里的 danmaku 字段，按序去重。
     * 以前是「用户接口列表非空就不用配置里的 danmaku」——一旦设备上残留了一个失效的旧接口，
     * 配置里那个本来可用的接口就永远轮不到，表现就是「TV 有弹幕、手机没有」。
     */
    private static List<String> collectApis() {
        List<String> apis = new ArrayList<>();
        for (DanmakuSetting.ApiItem item : DanmakuSetting.getApiList()) addApi(apis, item.url);
        addApi(apis, DanmakuSetting.getApi());
        try {
            addApi(apis, VodConfig.get().getConfig().getDanmaku());
        } catch (Exception ignored) {
        }
        // 2.3.6：单轮最多打 12 个接口（去重后），多余的不再并发
        if (apis.size() > 12) apis = new ArrayList<>(apis.subList(0, 12));
        return apis;
    }

    private static void addApi(List<String> apis, String url) {
        if (TextUtils.isEmpty(url)) return;
        String value = url.trim();
        // 输入框的示例占位地址（example.com）不算真实接口，别让它挡住后面可用的
        if (value.isEmpty() || value.contains("example.com")) return;
        if (!apis.contains(value)) apis.add(value);
    }

    /** 检测用：只用这一条用户填写的搜索接口查一次（detect 路径，60s 超时），异常直接抛给调用方显示原因。 */
    public static List<Danmaku> searchApi(String api, String name, String episode) throws IOException {
        if (TextUtils.isEmpty(api)) return new ArrayList<>();
        return searchGeneric(api, name, episode, true);
    }

    /** 通用搜索接口：网址带 {name}/{episode} 时用 GET，否则 POST 表单；返回 [{name,url}]。 */
    private static List<Danmaku> searchGeneric(String api, String name, String episode, boolean detect) throws IOException {
        long timeout = timeoutMs(detect);
        // 2.1.7：一个接口地址可能先按原样请求没结果，再试它的 FongMi 兼容端点（danmu_api / LogVar 部署地址）
        for (String endpoint : candidateEndpoints(api)) {
            List<Danmaku> items = searchEndpoint(endpoint, name, episode, timeout, detect);
            if (!items.isEmpty()) return items;
        }
        // 2.1.8：老版本 danmu_api（如 dmfl.us.ci 之类只有弹弹Play 兼容接口）没有 /api/v2/fongmi/danmaku，
        // 退回它的 GET /api/v2/search/episodes?anime= + /api/v2/comment/<id>?format=xml
        if (!TextUtils.isEmpty(api) && !api.contains("{") && !api.contains("?")) {
            String base = apiBase(api);
            if (!base.isEmpty()) return searchDanmuApiEpisodes(base, name, episode, timeout, detect);
        }
        return new ArrayList<>();
    }

    /** 去掉 danmu_api 地址末尾的 FongMi 端点后缀，得到部署根地址（含 token 前缀）。 */
    private static String apiBase(String api) {
        String value = api.trim();
        while (value.endsWith("/")) value = value.substring(0, value.length() - 1);
        for (String suffix : new String[]{"/api/v2/fongmi/danmaku", "/fongmi/danmaku", "/api/v2", "/danmaku"}) {
            if (value.endsWith(suffix)) {
                value = value.substring(0, value.length() - suffix.length());
                break;
            }
        }
        while (value.endsWith("/")) value = value.substring(0, value.length() - 1);
        return value;
    }

    /**
     * 2.1.8：弹弹Play v2 兼容搜索，用于没有 /api/v2/fongmi/danmaku 的老版本 danmu_api。
     * GET <base>/api/v2/search/episodes?anime=<name> -> animes[].episodes[] -> url = <base>/api/v2/comment/<episodeId>?format=xml
     * 返回的候选按「集数匹配度」排序（集名含 第N集 / 数字 N 的排前面）。
     */
    private static List<Danmaku> searchDanmuApiEpisodes(String base, String name, String episode, long timeout, boolean detect) {
        List<Danmaku> matched = new ArrayList<>();
        List<Danmaku> others = new ArrayList<>();
        String url = base + "/api/v2/search/episodes?anime=" + encode(name);
        Request request = new Request.Builder().url(url).header("User-Agent", "Mozilla/5.0").get().build();
        try {
            call(request, timeout, detect, response -> {
                if (!response.isSuccessful() || response.body() == null) return null;
                JSONArray animes;
                try {
                    animes = new JSONObject(response.body().string()).optJSONArray("animes");
                } catch (Exception e) {
                    return null;
                }
                if (animes == null) return null;
                // 2.4.4：季号从 animeTitle 解析（解析不出退回片名），集号打分用 episodeScore
                Integer fallbackSeason = DanmakuMatcher.parseSeason(name);
                int total = 0;
                for (int i = 0; i < animes.length() && total < 40; i++) {
                    JSONObject anime = animes.optJSONObject(i);
                    if (anime == null) continue;
                    String animeTitle = anime.optString("animeTitle", "");
                    Integer season = DanmakuMatcher.parseSeason(animeTitle);
                    if (season == null) season = fallbackSeason;
                    JSONArray eps = anime.optJSONArray("episodes");
                    if (eps == null) continue;
                    for (int j = 0; j < eps.length() && total < 40; j++) {
                        JSONObject ep = eps.optJSONObject(j);
                        if (ep == null) continue;
                        String id = ep.optString("episodeId", "");
                        if (TextUtils.isEmpty(id)) continue;
                        String epTitle = ep.optString("episodeTitle", "");
                        Danmaku item = Danmaku.from((animeTitle + " " + epTitle).trim(), base + "/api/v2/comment/" + encode(id) + "?format=xml");
                        int score = DanmakuMatcher.episodeScore(epTitle, episode, season);
                        item.setMatchScore(score);
                        if (score >= 60) matched.add(item);
                        else others.add(item);
                        total++;
                    }
                }
                return null;
            });
        } catch (Exception ignored) {
        }
        sortByScore(matched);
        sortByScore(others);
        List<Danmaku> result = new ArrayList<>(matched);
        result.addAll(others);
        return result;
    }

    /** 集名是否命中集号：第N集 / 第N话 / 独立数字 N（0 前缀忽略）。digits 为空永远 false。 */
    private static boolean episodeHit(String epTitle, String digits) {
        if (TextUtils.isEmpty(digits) || epTitle == null) return false;
        return epTitle.contains("第" + digits + "集") || epTitle.contains("第" + digits + "话")
                || epTitle.matches(".*(?<![0-9])0*" + digits + "(?![0-9]).*");
    }

    /** 从「第12集」「12」「EP12」这类文本里取集号数字，取不到返回空串。 */
    private static String episodeDigits(String episode) {
        if (TextUtils.isEmpty(episode)) return "";
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("(\\d{1,4})").matcher(episode);
        if (!matcher.find()) return "";
        String digits = matcher.group(1);
        while (digits.length() > 1 && digits.startsWith("0")) digits = digits.substring(1);
        return digits;
    }

    /**
     * 2.1.7：支持 danmu_api（huangxd-/danmu_api，LogVar 弹幕 API 服务器）部署地址直接当弹幕接口用。
     * 它兼容弹弹Play 接口规范并提供 FongMi 专用接口 GET|POST /api/v2/fongmi/danmaku?name=&episode=
     * （返回 [{name,url}]，url 是 .../api/v2/comment/<id>?format=xml，本工程 parseList + DanmakuParser XML 都能吃）。
     * 用户在弹幕接口里填 http://ip:9321 、http://ip:9321/<token> 、.../danmaku 、.../api/v2 、
     * .../api/v2/fongmi/danmaku 都能被归一化到正确的端点。
     */
    private static List<String> candidateEndpoints(String api) {
        List<String> endpoints = new ArrayList<>();
        if (TextUtils.isEmpty(api)) return endpoints;
        String value = api.trim();
        endpoints.add(value);
        if (value.contains("{name}") || value.contains("{episode}") || value.contains("?")) return endpoints;
        String base = value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
        if (base.isEmpty()) return endpoints;
        String danmuApi;
        if (base.endsWith("/api/v2/fongmi/danmaku")) danmuApi = base;
        else if (base.endsWith("/api/v2")) danmuApi = base + "/fongmi/danmaku";
        else if (base.endsWith("/danmaku")) danmuApi = base + "/api/v2/fongmi/danmaku";
        else danmuApi = base + "/api/v2/fongmi/danmaku";
        if (!endpoints.contains(danmuApi)) endpoints.add(danmuApi);
        return endpoints;
    }

    private static List<Danmaku> searchEndpoint(String api, String name, String episode, long timeout, boolean detect) throws IOException {
        String n = encode(name);
        String e = encode(episode == null ? "" : episode);
        Request request;
        if (api.contains("{name}") || api.contains("{episode}")) {
            String url = api.replace("{name}", n).replace("{episode}", e);
            request = new Request.Builder().url(url).get().build();
        } else {
            RequestBody body = RequestBody.create("name=" + n + "&episode=" + e, FORM);
            request = new Request.Builder().url(api).post(body).build();
        }
        return call(request, timeout, detect, response -> {
            List<Danmaku> items = new ArrayList<>();
            if (!response.isSuccessful()) return items;
            String base = response.request().url().toString();
            String text = response.body() == null ? "" : response.body().string();
            items.addAll(parseList(text, base));
            return items;
        });
    }

    /** 搜索接口返回的 url 可能是相对路径（/dm/xxx.xml），按搜索接口自身地址补全。 */
    private static String absolute(String url, String base) {
        if (TextUtils.isEmpty(url)) return "";
        String value = url.trim();
        if (value.startsWith("http://") || value.startsWith("https://") || value.contains("://")) return value;
        try {
            HttpUrl b = HttpUrl.parse(base);
            if (b == null) return value;
            HttpUrl r = b.resolve(value);
            return r == null ? value : r.toString();
        } catch (Exception e) {
            return value;
        }
    }

    /** 解析搜索响应：[{name,url}] 或 {data|list|danmaku|comments:[...]}（数组/对象两种都吃）。 */
    private static List<Danmaku> parseList(String text, String base) {
        List<Danmaku> items = new ArrayList<>();
        if (TextUtils.isEmpty(text)) return items;
        try {
            String trimmed = text.trim();
            JSONArray array = null;
            if (trimmed.startsWith("[")) {
                array = new JSONArray(trimmed);
            } else {
                JSONObject root = new JSONObject(trimmed);
                array = root.optJSONArray("data");
                if (array == null) array = root.optJSONArray("list");
                if (array == null) array = root.optJSONArray("danmaku");
                if (array == null) array = root.optJSONArray("danmakus");
                if (array == null) array = root.optJSONArray("comments");
                if (array == null) array = root.optJSONArray("result");
                if (array == null) {
                    JSONObject data = root.optJSONObject("data");
                    if (data != null) {
                        array = data.optJSONArray("list");
                        if (array == null) array = data.optJSONArray("data");
                        if (array == null) array = data.optJSONArray("comments");
                        if (array == null) array = data.optJSONArray("danmaku");
                    }
                }
            }
            if (array == null) return items;
            for (int i = 0; i < array.length(); i++) {
                Object raw = array.opt(i);
                if (raw instanceof String) {
                    String url = absolute((String) raw, base);
                    if (!TextUtils.isEmpty(url)) items.add(Danmaku.from(url, url));
                    continue;
                }
                JSONObject o = array.optJSONObject(i);
                if (o == null) continue;
                String url = o.optString("url", "");
                if (TextUtils.isEmpty(url)) url = o.optString("link", "");
                if (TextUtils.isEmpty(url)) url = o.optString("file", "");
                if (TextUtils.isEmpty(url)) url = o.optString("src", "");
                if (TextUtils.isEmpty(url)) url = o.optString("id", "");
                if (TextUtils.isEmpty(url) || !looksLikeUrl(url)) continue;
                String name = o.optString("name", o.optString("title", o.optString("label", url)));
                items.add(Danmaku.from(name, absolute(url, base)));
            }
        } catch (Exception ignored) {
        }
        return items;
    }

    /** 只接受 http(s) 或 dandanplay:// 这类能下弹幕的地址，别把纯数字 id 当地址。 */
    private static boolean looksLikeUrl(String value) {
        if (TextUtils.isEmpty(value)) return false;
        return value.startsWith("http://") || value.startsWith("https://") || value.startsWith("//")
                || value.startsWith("/") || value.startsWith("dandanplay://")
                || value.endsWith(".xml") || value.endsWith(".json") || value.endsWith(".txt");
    }

    /**
     * 弹弹Play v2：/api/v2/search/episodes -> 候选列表（dandanplay://episodeId）。
     * 2.2.0（TASK-04）：按 episode 集号把命中集数的候选排前面（matched + others），
     * 以前完全不看 episode → 长番/多季前 10 条几乎都是第一季前几集，目标集大概率不在其中。
     * 单部番剧候选上限 40 条；episode 为空时顺序与以前一致。
     */
    private static List<Danmaku> searchDandan(String name, String episode, boolean detect) throws IOException {
        List<Danmaku> matched = new ArrayList<>();
        List<Danmaku> others = new ArrayList<>();
        long ts = System.currentTimeMillis() / 1000;
        String id = DanmakuSetting.getDandanAppId();
        String secret = DanmakuSetting.getDandanSecret();
        String path = "/api/v2/search/episodes";
        Request request = new Request.Builder().url("https://api.dandanplay.net" + path + "?anime=" + encode(name))
                .header("X-AppId", id).header("X-Timestamp", String.valueOf(ts))
                .header("X-Signature", sign(id, secret, path, ts)).get().build();
        // 2.4.4：季号从 animeTitle 解析（解析不出退回片名），集号打分改用 episodeScore，score >= 60 为 matched
        Integer fallbackSeason = DanmakuMatcher.parseSeason(name);
        call(request, timeoutMs(detect), detect, response -> {
            if (!response.isSuccessful() || response.body() == null) return null;
            String text = response.body().string();
            try {
                JSONArray animes = new JSONObject(text).optJSONArray("animes");
                if (animes == null) return null;
                for (int i = 0; i < animes.length(); i++) {
                    JSONObject anime = animes.optJSONObject(i);
                    if (anime == null) continue;
                    String animeTitle = anime.optString("animeTitle", "");
                    Integer season = DanmakuMatcher.parseSeason(animeTitle);
                    if (season == null) season = fallbackSeason;
                    JSONArray eps = anime.optJSONArray("episodes");
                    if (eps == null) continue;
                    int counted = 0;
                    for (int j = 0; j < eps.length() && counted < 40; j++) {
                        JSONObject ep = eps.optJSONObject(j);
                        if (ep == null) continue;
                        String epTitle = ep.optString("episodeTitle", "");
                        String epId = ep.optString("episodeId", "");
                        if (TextUtils.isEmpty(epId)) continue;
                        String label = animeTitle + (TextUtils.isEmpty(epTitle) ? "" : " " + epTitle);
                        Danmaku item = Danmaku.from(label, "dandanplay://" + epId);
                        int score = DanmakuMatcher.episodeScore(epTitle, episode, season);
                        item.setMatchScore(score);
                        if (score >= 60) matched.add(item);
                        else others.add(item);
                        counted++;
                    }
                }
            } catch (Exception ignored) {
            }
            return null;
        });
        sortByScore(matched);
        sortByScore(others);
        List<Danmaku> result = new ArrayList<>(matched);
        result.addAll(others);
        return result;
    }

    // ---------------------------------------------------------------- 2.3.6 零配置统一入口

    /**
     * 零配置自动弹幕统一入口（由播放页调用）：
     *  Tier 1：用户自填接口 + 弹弹Play（search 内部并发竞速）→ 候选并发下载（pickAndLoadWithDetail）；
     *  Tier 2/3：自动采集打开时，内置采集器 / B站公版兜底（{@link BuiltinDanmakuSource}，10 分钟缓存）。
     *  全程受 20 秒硬截止约束（budgetDeadlineMs 可传 0 或更小的截止时刻）。
     */
    public static PickResult load(String name, String episode, boolean force, long budgetDeadlineMs) {
        long now = System.currentTimeMillis();
        long deadline = now + HARD_BUDGET_MS;
        if (budgetDeadlineMs > 0) deadline = Math.min(deadline, budgetDeadlineMs);
        String lastError = "";
        try {
            List<Danmaku> candidates = search(name, episode, force, deadline);
            if (!candidates.isEmpty()) {
                PickResult pick = pickAndLoadWithDetail(candidates, force, deadline, false);
                if (!pick.items.isEmpty()) return pick;
                lastError = pick.error;
            }
        } catch (Exception e) {
            lastError = e.getMessage() == null ? e.toString() : e.getMessage();
        }
        if (DanmakuSetting.isAuto() && System.currentTimeMillis() < deadline) {
            List<DanmakuItem> items = BuiltinDanmakuSource.load(name, episode, deadline);
            if (!items.isEmpty()) return new PickResult(items, "内置采集", "", 1);
        }
        return new PickResult(new ArrayList<>(), "", lastError.isEmpty() ? "没有找到弹幕" : lastError, 0);
    }

    // ---------------------------------------------------------------- 候选下载（TASK-02/03/17）

    /**
     * 从搜索结果里挑出「真能下到弹幕」的那一条：候选源并发下载，返回第一个非空列表。
     */
    public static List<DanmakuItem> pickAndLoad(List<Danmaku> candidates) {
        return pickAndLoadWithDetail(candidates, false, 0L, false).items;
    }

    /** force=true：跳过内容缓存；deadlineMs（0=不限）：自动加载总预算截止时刻。 */
    public static List<DanmakuItem> pickAndLoad(List<Danmaku> candidates, boolean force, long deadlineMs) {
        return pickAndLoadWithDetail(candidates, force, deadlineMs, false).items;
    }

    /** 2.1.8：pickAndLoad 的详细结果（给「检测」用：下到几条、命中的候选、没下到时具体原因）。 */
    public static final class PickResult {
        public final List<DanmakuItem> items;
        public final String source;
        public final String error;
        public final int candidates;

        PickResult(List<DanmakuItem> items, String source, String error, int candidates) {
            this.items = items;
            this.source = source;
            this.error = error;
            this.candidates = candidates;
        }
    }

    public static PickResult pickAndLoadWithDetail(List<Danmaku> candidates) {
        return pickAndLoadWithDetail(candidates, false, 0L, false);
    }

    public static PickResult pickAndLoadWithDetail(List<Danmaku> candidates, boolean force) {
        return pickAndLoadWithDetail(candidates, force, 0L, false);
    }

    /** force=true 绕过内容缓存；deadlineMs（0=不限）受 TASK-03 总预算约束。 */
    public static PickResult pickAndLoadWithDetail(List<Danmaku> candidates, boolean force, long deadlineMs) {
        return pickAndLoadWithDetail(candidates, force, deadlineMs, false);
    }

    /**
     * 与播放时同一套：候选源并行下载，谁先拿到非空弹幕用谁。
     * 2.2.0（TASK-17）：失败原因汇总全部（如「HTTP 401 ×3、超时 ×2」），不再只留最后一个异常。
     * detect=true 时走检测 Call 集合与 60s 超时（「检测」按钮用）。
     */
    public static PickResult pickAndLoadWithDetail(List<Danmaku> candidates, boolean force, long deadlineMs, boolean detect) {
        List<Danmaku> list = new ArrayList<>();
        if (candidates != null) {
            for (Danmaku item : candidates) {
                if (item == null || item.isEmpty()) continue;
                list.add(item);
                if (list.size() >= 10) break;
            }
        }
        if (list.isEmpty()) return new PickResult(new ArrayList<>(), "", "没有候选源", 0);
        CompletionService<Object[]> completion = new ExecutorCompletionService<>(EXECUTOR);
        List<Future<Object[]>> futures = new ArrayList<>();
        for (Danmaku item : list) {
            futures.add(completion.submit(() -> new Object[]{item, loadInternal(item.getUrl(), force, detect)}));
        }
        long deadline = System.currentTimeMillis() + timeoutMs(detect);
        if (deadlineMs > 0) deadline = Math.min(deadline, deadlineMs);
        Map<String, Integer> failures = new LinkedHashMap<>();
        int finished = 0;
        // 2.4.4：不再「谁先返回非空用谁」—— 收到非空先记进 winners，从第一条起最多再等 SEARCH_GRACE_MS 收尾，
        // 结束后按候选 matchScore 取最高分那条（同分取最先到达的，遍历用严格 > 比较）。
        List<Object[]> winners = new ArrayList<>();
        long graceEnd = 0;
        try {
            for (int i = 0; i < futures.size(); i++) {
                long until = graceEnd > 0 ? Math.min(deadline, graceEnd) : deadline;
                long remain = until - System.currentTimeMillis();
                if (remain <= 0) {
                    failures.merge("超时", futures.size() - finished, Integer::sum);
                    break;
                }
                Future<Object[]> done = completion.poll(remain, TimeUnit.MILLISECONDS);
                if (done == null) {
                    failures.merge("超时", futures.size() - finished, Integer::sum);
                    break;
                }
                Object[] result;
                try {
                    result = done.get();
                } catch (Exception e) {
                    finished++;
                    Throwable cause = e.getCause() != null ? e.getCause() : e;
                    String reason = cause.getMessage();
                    if (reason == null || reason.isEmpty()) reason = cause.getClass().getSimpleName();
                    failures.merge(reason, 1, Integer::sum);
                    continue;
                }
                finished++;
                if (result == null) continue;
                @SuppressWarnings("unchecked") List<DanmakuItem> items = (List<DanmakuItem>) result[1];
                if (items != null && !items.isEmpty()) {
                    winners.add(result);
                    if (graceEnd == 0) graceEnd = System.currentTimeMillis() + SEARCH_GRACE_MS;
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        for (Future<Object[]> future : futures) future.cancel(true);
        if (!winners.isEmpty()) {
            Object[] best = winners.get(0);
            int bestScore = ((Danmaku) best[0]).getMatchScore();
            for (int i = 1; i < winners.size(); i++) {
                int score = ((Danmaku) winners.get(i)[0]).getMatchScore();
                if (score > bestScore) {
                    best = winners.get(i);
                    bestScore = score;
                }
            }
            @SuppressWarnings("unchecked") List<DanmakuItem> bestItems = (List<DanmakuItem>) best[1];
            return new PickResult(bestItems, ((Danmaku) best[0]).getName(), "", list.size());
        }
        if (failures.isEmpty()) failures.put("返回 0 条弹幕", 1);
        return new PickResult(new ArrayList<>(), "", formatFailures(failures), list.size());
    }

    /** 把失败原因表拼成「HTTP 401 ×3、超时 ×2」。 */
    private static String formatFailures(Map<String, Integer> failures) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Integer> entry : failures.entrySet()) {
            if (entry.getValue() <= 0) continue;
            if (sb.length() > 0) sb.append("、");
            sb.append(entry.getKey());
            if (entry.getValue() > 1) sb.append(" ×").append(entry.getValue());
        }
        return sb.length() == 0 ? "返回 0 条弹幕" : sb.toString();
    }

    // ---------------------------------------------------------------- 下载

    /** 下载并解析弹幕内容（支持 dandanplay://episodeId 与 http；文本 XML/JSON/TXT 与二进制 seg 都吃）。 */
    public static List<DanmakuItem> load(String url) throws IOException {
        return loadInternal(url, false, false);
    }

    /** force=true：跳过内容缓存（手动重新加载 / 检测）。 */
    public static List<DanmakuItem> load(String url, boolean force) throws IOException {
        return loadInternal(url, force, false);
    }

    private static List<DanmakuItem> loadInternal(String url, boolean force, boolean detect) throws IOException {
        if (TextUtils.isEmpty(url)) return new ArrayList<>();
        if (!force) {
            CacheEntry<List<DanmakuItem>> cached = LOAD_CACHE.get(url);
            if (cached != null && !cached.expired()) {
                if (cached.error != null) throw new IOException(cached.error);
                return new ArrayList<>(cached.value);
            }
        }
        try {
            List<DanmakuItem> items;
            if (url.startsWith("dandanplay://")) items = loadDandan(url.substring("dandanplay://".length()), detect);
            else items = DanmakuParser.parseBytes(fetchBytes(url, detect));
            LOAD_CACHE.put(url, new CacheEntry<>(new ArrayList<>(items), System.currentTimeMillis() + LOAD_CACHE_TTL_OK));
            return items;
        } catch (IOException e) {
            String message = e.getMessage() == null ? e.toString() : e.getMessage();
            LOAD_CACHE.put(url, new CacheEntry<>(null, System.currentTimeMillis() + CACHE_TTL_EMPTY, message));
            throw e;
        }
    }

    /** 取弹幕原始字节（可能是 XML/JSON 文本，也可能是 B 站 seg.so 的 protobuf 二进制）；限制 8 MB、按 host 决定 Referer。 */
    private static byte[] fetchBytes(String url, boolean detect) throws IOException {
        if (!url.startsWith("http")) throw new IOException("Unsupported danmaku url: " + url);
        Request.Builder builder = new Request.Builder().url(url).header("User-Agent", "Mozilla/5.0");
        String host = "";
        try {
            HttpUrl parsed = HttpUrl.parse(url);
            if (parsed != null) host = parsed.host().toLowerCase(Locale.ROOT);
        } catch (Exception ignored) {
        }
        // 2.2.0（TASK-07）：Referer 只对 bilibili 的地址加，其它站不加（避免被部分 CDN 拒）
        if (host.contains("bilibili")) builder.header("Referer", "https://www.bilibili.com/");
        return call(builder.get().build(), timeoutMs(detect), detect, response -> {
            if (!response.isSuccessful()) throw new IOException("HTTP " + response.code() + " for " + url);
            if (response.body() == null) return new byte[0];
            long contentLength = response.body().contentLength();
            if (contentLength > MAX_BODY_BYTES) throw new IOException("danmaku body too large: " + contentLength);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (InputStream input = response.body().byteStream()) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = input.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                    if (out.size() > MAX_BODY_BYTES) throw new IOException("danmaku body too large (> 8MB)");
                }
            }
            return out.toByteArray();
        });
    }

    private static List<DanmakuItem> loadDandan(String episodeId, boolean detect) throws IOException {
        long ts = System.currentTimeMillis() / 1000;
        String id = DanmakuSetting.getDandanAppId();
        String secret = DanmakuSetting.getDandanSecret();
        String path = "/api/v2/comment/" + episodeId;
        Request request = new Request.Builder().url("https://api.dandanplay.net" + path + "?withRelated=true")
                .header("X-AppId", id).header("X-Timestamp", String.valueOf(ts))
                .header("X-Signature", sign(id, secret, path, ts)).get().build();
        return call(request, timeoutMs(detect), detect, response -> {
            if (response.body() == null) return new ArrayList<DanmakuItem>();
            if (!response.isSuccessful()) throw new IOException("HTTP " + response.code() + " for dandanplay " + episodeId);
            long contentLength = response.body().contentLength();
            if (contentLength > MAX_BODY_BYTES) throw new IOException("danmaku body too large: " + contentLength);
            byte[] data = response.body().bytes();
            return DanmakuParser.parseBytes(data);
        });
    }

    /** 2.2.0（TASK-12）：弹弹Play 签名 = base64(sha256(AppId + Timestamp + Path + AppSecret))，请求带 X-Timestamp。 */
    private static String sign(String appId, String secret, String path, long timestamp) {
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest((appId + timestamp + path + secret).getBytes(StandardCharsets.UTF_8));
            return Base64.encodeToString(digest, Base64.NO_WRAP);
        } catch (Exception e) {
            return "";
        }
    }

    private static String encode(String value) {
        try {
            return URLEncoder.encode(value == null ? "" : value, "UTF-8");
        } catch (Exception e) {
            return "";
        }
    }
}
