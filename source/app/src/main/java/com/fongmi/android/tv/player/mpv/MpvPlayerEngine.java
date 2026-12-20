package com.fongmi.android.tv.player.mpv;

import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;

import com.fongmi.android.tv.player.engine.PlayerEngine;
import com.fongmi.android.tv.player.media.MediaItemFactory;
import com.fongmi.android.tv.player.media.PlaySpec;

/**
 * MPV 播放引擎：把 MpvPlayer（dev.jdtech.mpv libmpv 适配）接入 OK影视 的 PlayerEngine 抽象。
 */
public final class MpvPlayerEngine implements PlayerEngine {

    private final MpvPlayer player;

    public MpvPlayerEngine(Player.Listener listener) {
        player = new MpvPlayer();
        player.addListener(listener);
    }

    /** 探测 libmpv 类是否存在（initialize=false，不触发 System.loadLibrary；ABI 不匹配在 new MpvPlayer 时才会失败）。 */
    public static boolean isAvailable() {
        try {
            Class.forName("dev.jdtech.mpv.MPVLib", false, MpvPlayerEngine.class.getClassLoader());
            return true;
        } catch (Throwable e) {
            return false;
        }
    }

    @Override
    public Player getPlayer() {
        return player;
    }

    public MpvPlayer getMpv() {
        return player;
    }

    @Override
    public int getAudioChannelCount() {
        return Format.NO_VALUE;
    }

    @Override
    public boolean setMediaItem(PlaySpec spec, long startPositionMs) {
        player.applySpec(spec);
        long pos = startPositionMs == C.TIME_UNSET ? 0 : Math.max(0, startPositionMs);
        player.setMediaItem(MediaItemFactory.from(spec), pos);
        return true;
    }

    @Override
    public void stop() {
        player.stop();
    }

    @Override
    public void release() {
        player.release();
    }

    @Override
    public String getErrorMessage(PlaybackException error) {
        return error.getMessage() == null ? error.getErrorCodeName() : error.getMessage();
    }

    @Override
    public ErrorAction handleError(PlaybackException error) {
        return ErrorAction.FATAL;
    }
}
