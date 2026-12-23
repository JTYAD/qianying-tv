package com.fongmi.android.tv.player.engine;

import androidx.media3.common.Player;

import com.fongmi.android.tv.player.exo.ExoPlayerEngine;

public final class PlayerEngineFactory {

    public static PlayerEngine create(Player.Listener listener) {
        return new ExoPlayerEngine(listener);
    }

    /** MPV 引擎已随 libmpv.aar 一起移除，恒为 false（保留方法以免调用方大改）。 */
    public static boolean isMpv(PlayerEngine engine) {
        return false;
    }

    public static boolean isMpvAvailable() {
        return false;
    }
}
