package com.fongmi.android.tv.player.engine;

import androidx.media3.common.Player;

import com.fongmi.android.tv.player.exo.ExoPlayerEngine;
import com.fongmi.android.tv.player.mpv.MpvPlayerEngine;
import com.fongmi.android.tv.setting.PlayerSetting;

public final class PlayerEngineFactory {

    public static PlayerEngine create(Player.Listener listener) {
        return new ExoPlayerEngine(listener);
    }

    public static boolean isMpv(PlayerEngine engine) {
        return engine instanceof MpvPlayerEngine;
    }

    public static boolean isMpvAvailable() {
        return MpvPlayerEngine.isAvailable();
    }
}
