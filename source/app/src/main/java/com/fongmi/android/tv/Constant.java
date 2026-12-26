package com.fongmi.android.tv;

import java.util.concurrent.TimeUnit;

public class Constant {

    public static final long INTERVAL_SEEK = TimeUnit.SECONDS.toMillis(10);
    public static final long INTERVAL_HIDE = TimeUnit.SECONDS.toMillis(5);
    // 2.1.1：TVBox/PY 源首次加载（jar 下载/JS 初始化/Python 首次启动）常超 30s，放宽到 45s
    public static final long TIMEOUT_VOD = TimeUnit.SECONDS.toMillis(45);
    public static final long TIMEOUT_LIVE = TimeUnit.SECONDS.toMillis(30);
    public static final long TIMEOUT_EPG = TimeUnit.SECONDS.toMillis(5);
    public static final long TIMEOUT_XML = TimeUnit.SECONDS.toMillis(15);
    // 2.1.1：15s 对慢源太短（直接判超时 → 换源），放宽到 30s
    public static final long TIMEOUT_PLAY = TimeUnit.SECONDS.toMillis(30);
    public static final long TIMEOUT_SYNC = TimeUnit.SECONDS.toMillis(2);
    public static final long TIMEOUT_SEARCH = TimeUnit.SECONDS.toMillis(45);
    // 2.1.1：网页解析（WebView）与 JSON 解析 15s 太紧，放宽到 30s
    public static final long TIMEOUT_PARSE_DEF = TimeUnit.SECONDS.toMillis(30);
    public static final long TIMEOUT_PARSE_WEB = TimeUnit.SECONDS.toMillis(30);
    public static final long TIMEOUT_PARSE_LIVE = TimeUnit.SECONDS.toMillis(10);
    public static final long HISTORY_TIME = TimeUnit.DAYS.toMillis(60);

    public static long getOpEdLimit(long duration) {
        if (duration < TimeUnit.MINUTES.toMillis(15)) return TimeUnit.MINUTES.toMillis(3);
        if (duration < TimeUnit.MINUTES.toMillis(30)) return TimeUnit.MINUTES.toMillis(6);
        return TimeUnit.MINUTES.toMillis(10);
    }
}
