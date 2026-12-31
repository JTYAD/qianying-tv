package com.fongmi.android.tv.utils;

import android.text.TextUtils;

/**
 * 源（JS / PY / Node spider）通过 toast 通道弹出来的提示过滤：
 * 很多源在加载时会弹「软件接口免费，请勿上当受骗」这类意识提醒，看着像 App 自己在弹，直接静默掉。
 * 只过滤源 toast 通道（Runtime.toast / NodeRuntime.onToast），App 自身的 Notify.show 不受影响。
 */
public final class SourceToastFilter {

    private static final String[] BLOCKED = {
            "请勿上当受骗",
            "上当受骗",
            "谨防受骗",
            "谨防诈骗",
            "接口免费",
            "软件接口免费"
    };

    private SourceToastFilter() {
    }

    public static boolean blocked(String text) {
        if (TextUtils.isEmpty(text)) return false;
        for (String keyword : BLOCKED) {
            if (text.contains(keyword)) return true;
        }
        return false;
    }
}
