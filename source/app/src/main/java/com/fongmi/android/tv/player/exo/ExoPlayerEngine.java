package com.fongmi.android.tv.player.exo;

import androidx.media3.common.AudioAttributes;
import androidx.media3.common.Format;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.player.engine.PlayerEngine;
import com.fongmi.android.tv.player.media.MediaItemFactory;
import com.fongmi.android.tv.player.media.PlaySpec;
import com.fongmi.android.tv.player.track.TrackUtil;
import com.fongmi.android.tv.setting.OutputSetting;
import com.fongmi.android.tv.setting.SpeedSetting;

public final class ExoPlayerEngine implements PlayerEngine {

    private final ExoPlayer player;
    private final ExoErrorMessageProvider errors = new ExoErrorMessageProvider();
    private final DefaultTrackSelector trackSelector;

    public ExoPlayerEngine(Player.Listener listener) {
        trackSelector = new DefaultTrackSelector(App.get());
        trackSelector.setParameters(TrackUtil.buildSelectionParameters(trackSelector.buildUponParameters().setTunnelingEnabled(OutputSetting.isTunnelingEnabled())));
        player = new ExoPlayer.Builder(App.get(), new DefaultRenderersFactory(App.get()).setEnableDecoderFallback(true))
                .setTrackSelector(trackSelector)
                .setLoadControl(ExoUtil.buildLoadControl())
                .setMediaSourceFactory(new ExoMediaSourceFactory())
                .setAudioAttributes(AudioAttributes.DEFAULT, true)
                .setHandleAudioBecomingNoisy(true)
                .setSkipSilenceEnabled(SpeedSetting.isSkipSilence())
                .build();
        player.addListener(listener);
    }

    public void setTunnelingEnabled(boolean enabled) {
        trackSelector.setParameters(trackSelector.buildUponParameters().setTunnelingEnabled(enabled));
    }

    @Override
    public ExoPlayer getPlayer() {
        return player;
    }

    @Override
    public int getAudioChannelCount() {
        Format format = player.getAudioFormat();
        return format == null ? Format.NO_VALUE : format.channelCount;
    }

    @Override
    public boolean setMediaItem(PlaySpec spec, long startPositionMs) {
        trackSelector.setParameters(TrackUtil.buildSelectionParameters(trackSelector.buildUponParameters()));
        player.setMediaItem(MediaItemFactory.from(spec), startPositionMs);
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
        return errors.get(error);
    }

    @Override
    public ErrorAction handleError(PlaybackException error) {
        if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW && player.isCurrentMediaItemLive()) {
            player.seekToDefaultPosition();
            player.prepare();
            return ErrorAction.RECOVERED;
        }
        // 流被截断（IO Unspecified）、容器解析失败（Container Unsupported）这类多半是源临时抽风：
        // 先重取一次播放地址再试（PlayerManager.refreshAttempted 保证只重试一次），别立刻判死换源
        return switch (error.errorCode) {
            case PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS, PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
                 PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED -> ErrorAction.REFRESH;
            default -> ErrorAction.FATAL;
        };
    }
}
