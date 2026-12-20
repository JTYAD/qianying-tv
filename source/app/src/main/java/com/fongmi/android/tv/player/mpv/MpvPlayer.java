package com.fongmi.android.tv.player.mpv;

import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.TextureView;

import androidx.annotation.Nullable;
import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.PlaybackParameters;
import androidx.media3.common.Player;
import androidx.media3.common.SimpleBasePlayer;
import androidx.media3.common.TrackGroup;
import androidx.media3.common.TrackSelectionOverride;
import androidx.media3.common.TrackSelectionParameters;
import androidx.media3.common.Tracks;
import androidx.media3.common.VideoSize;
import androidx.media3.common.util.UnstableApi;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.player.media.MediaItemFactory;
import com.fongmi.android.tv.player.media.PlaySpec;
import com.google.common.util.concurrent.Futures;
import com.google.common.util.concurrent.ListenableFuture;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import dev.jdtech.mpv.MPVLib;

/**
 * 把 dev.jdtech.mpv:libmpv (MPVLib, MIT 封装 + libmpv.so) 包装成 media3 的 Player，
 * 使 OK影视 的 PlayerManager / PlayerView 可以像操作 ExoPlayer 一样操作 MPV。
 */
@UnstableApi
public final class MpvPlayer extends SimpleBasePlayer implements MPVLib.EventObserver {

    private static final String TAG = "MpvPlayer";

    private final MPVLib mpv;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<MediaItemData> playlist = new ArrayList<>();
    private final List<MediaItem> items = new ArrayList<>();

    private int playbackState = Player.STATE_IDLE;
    private boolean playWhenReady = false;
    private boolean prepared = false;
    private boolean released = false;
    private int currentIndex = C.INDEX_UNSET;
    private long durationMs = C.TIME_UNSET;
    private long positionMs = 0;
    private long bufferedPositionMs = 0;
    private float speed = 1f;
    private float volume = 1f;
    private VideoSize videoSize = VideoSize.UNKNOWN;
    @Nullable private PlaybackException error;
    private SurfaceHolder attachedHolder;
    private SurfaceHolder.Callback pendingCallback;
    @Nullable private List<com.fongmi.android.tv.bean.Sub> pendingSubs;
    private TrackSelectionParameters trackSelectionParameters = TrackSelectionParameters.DEFAULT;
    private boolean surfaceAttached;
    private boolean newlyRenderedFirstFrame;
    @Nullable private String pendingUri;
    @Nullable private String pendingTitle;
    private long pendingStartMs = C.TIME_UNSET;
    private boolean initialized;
    private Tracks currentTracks = Tracks.EMPTY;
    private final Map<Integer, String> audioTrackIds = new HashMap<>();
    private final Map<Integer, String> videoTrackIds = new HashMap<>();
    private final Map<Integer, String> textTrackIds = new HashMap<>();

    public MpvPlayer() {
        super(Looper.getMainLooper());
        mpv = MPVLib.create(App.get());
        if (mpv == null) throw new IllegalStateException("Unable to create MPVLib instance");
        configure();
        // 用户 mpv.conf 与输出设置里的 gpu-next / Vulkan / 音频直通开关（必须在 init 之前设置）
        MpvConfigFile.applyOutputOptions(this);
        mpv.addObserver(this);
        mpv.init();
        initialized = true;
    }

    private void configure() {
        mpv.setOptionString("vo", "gpu");
        mpv.setOptionString("ao", "audiotrack");
        mpv.setOptionString("hwdec", "auto-safe");
        mpv.setOptionString("cache", "yes");
        mpv.setOptionString("cache-secs", "30");
        mpv.setOptionString("keep-open", "yes");
        mpv.setOptionString("idle", "yes");
        mpv.setOptionString("sub-auto", "fuzzy");
        mpv.setOptionString("ytdl", "no");
        mpv.setOptionString("user-agent", MediaItemFactory.getDefaultUserAgent());
    }

    /** 供 MpvConfigFile 在 init 前调用。 */
    public void setOption(String key, String value) {
        if (mpv == null || initialized || value == null) return;
        mpv.setOptionString(key, value);
    }

    /** 把 mpv.conf 文本逐项 setOption；以 # 开头的注释与空行跳过。 */
    public void applyConfigText(String content) {
        if (content == null) return;
        for (String raw : content.split("\\r?\\n")) {
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            if (line.startsWith("--")) line = line.substring(2);
            int eq = line.indexOf('=');
            if (eq <= 0) continue;
            setOption(line.substring(0, eq).trim(), line.substring(eq + 1).trim());
        }
    }

    public MPVLib getCore() {
        return mpv;
    }

    /** 在 loadfile 之前调用，把结果头交给 mpv；字幕在 loadfile 之后再 sub-add。 */
    public void applySpec(PlaySpec spec) {
        if (spec == null) return;
        applyHeaders(spec.getHeaders());
        pendingSubs = spec.getSubs();
    }

    private void applySubs(@Nullable List<com.fongmi.android.tv.bean.Sub> subs) {
        if (subs == null || subs.isEmpty() || mpv == null || released) return;
        for (com.fongmi.android.tv.bean.Sub sub : subs) {
            if (sub == null || sub.isEmpty()) continue;
            String url = sub.getUrl();
            if (TextUtils.isEmpty(url)) continue;
            mpv.command(new String[]{"sub-add", url, "select", sub.getName() == null ? "sub" : sub.getName()});
        }
    }

    private void applyHeaders(Map<String, String> headers) {
        if (headers == null || headers.isEmpty()) return;
        StringBuilder sb = new StringBuilder();
        sb.append("User-Agent: ").append(MediaItemFactory.getDefaultUserAgent()).append("\r\n");
        for (Map.Entry<String, String> e : headers.entrySet()) {
            if (e.getKey() == null || e.getValue() == null) continue;
            if ("User-Agent".equalsIgnoreCase(e.getKey())) continue;
            sb.append(e.getKey()).append(": ").append(e.getValue()).append("\r\n");
        }
        mpv.setOptionString("http-header-fields", sb.toString());
    }

    // ===== SimpleBasePlayer =====

    @Override
    protected State getState() {
        State.Builder builder = new State.Builder()
                .setAvailableCommands(availableCommands())
                .setPlayWhenReady(playWhenReady, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
                .setPlaybackState(playbackState)
                .setRepeatMode(Player.REPEAT_MODE_OFF)
                .setPlaybackParameters(new PlaybackParameters(speed))
                .setVolume(volume)
                .setVideoSize(videoSize)
                .setPlayerError(error)
                .setContentPositionMs(positionMs)
                .setContentBufferedPositionMs(PositionSupplier.getConstant(bufferedPositionMs))
                .setCurrentMediaItemIndex(currentIndex == C.INDEX_UNSET ? C.INDEX_UNSET : currentIndex)
                .setPlaylistMetadata(MediaMetadata.EMPTY)
                .setIsLoading(playbackState == Player.STATE_BUFFERING);
        if (!playlist.isEmpty()) builder.setPlaylist(playlist);
        builder.setTrackSelectionParameters(trackSelectionParameters);
        // 首帧渲染完成通知：media3 的 PlayerView 靠 EVENT_RENDERED_FIRST_FRAME 收起黑色 shutter 遮罩
        if (newlyRenderedFirstFrame) {
            builder.setNewlyRenderedFirstFrame(true);
            newlyRenderedFirstFrame = false;
        }
        return builder.build();
    }

    private Player.Commands availableCommands() {
        // 只声明本类实现了 handleXxx 的命令，否则 SimpleBasePlayer 走到未实现的默认分支会抛 IllegalStateException
        return new Player.Commands.Builder()
                .addAllReadOnlyCommands()
                .add(Player.COMMAND_PLAY_PAUSE)
                .add(Player.COMMAND_PREPARE)
                .add(Player.COMMAND_STOP)
                .add(Player.COMMAND_RELEASE)
                .add(Player.COMMAND_SET_SPEED_AND_PITCH)
                .add(Player.COMMAND_SET_VOLUME)
                .add(Player.COMMAND_SET_VIDEO_SURFACE)
                .add(Player.COMMAND_SET_MEDIA_ITEM)
                .add(Player.COMMAND_CHANGE_MEDIA_ITEMS)
                .add(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)
                .add(Player.COMMAND_SEEK_TO_DEFAULT_POSITION)
                .add(Player.COMMAND_SET_TRACK_SELECTION_PARAMETERS)
                .build();
    }

    @Override
    protected ListenableFuture<?> handleSetTrackSelectionParameters(TrackSelectionParameters trackSelectionParameters) {
        this.trackSelectionParameters = trackSelectionParameters;
        applyTrackSelection(trackSelectionParameters);
        return Futures.immediateVoidFuture();
    }

    /** 把 media3 的轨选择参数翻译成 mpv 的 vid / aid / sid 属性。 */
    private void applyTrackSelection(TrackSelectionParameters parameters) {
        if (mpv == null || released || parameters == null) return;
        int[] types = {C.TRACK_TYPE_VIDEO, C.TRACK_TYPE_AUDIO, C.TRACK_TYPE_TEXT};
        String[] props = {"vid", "aid", "sid"};
        for (int i = 0; i < types.length; i++) {
            int type = types[i];
            String prop = props[i];
            TrackSelectionOverride override = findOverride(parameters, type);
            if (override == null) {
                if (parameters.disabledTrackTypes.contains(type)) setTrackProperty(prop, "no");
                continue;
            }
            if (override.trackIndices.isEmpty()) {
                setTrackProperty(prop, "no");
                continue;
            }
            TrackGroup group = override.mediaTrackGroup;
            int index = override.trackIndices.get(0);
            if (index < 0 || index >= group.length) continue;
            String id = group.getFormat(index).id;
            if (TextUtils.isEmpty(id)) continue;
            setTrackProperty(prop, id);
        }
    }

    @Nullable
    private static TrackSelectionOverride findOverride(TrackSelectionParameters parameters, int type) {
        for (TrackSelectionOverride override : parameters.overrides.values()) {
            if (override.getType() == type) return override;
        }
        return null;
    }

    private void setTrackProperty(String prop, String value) {
        if (mpv == null || released) return;
        mpv.setPropertyString(prop, value);
        // mpv 的 selected 标志是异步更新的，稍后强制刷新一次 Tracks 让 UI 同步
        main.postDelayed(() -> {
            if (!released) {
                refreshTracks(true);
                invalidateState();
            }
        }, 300);
    }

    // ===== Tracks 上报：从 mpv 的 track-list 读取 =====

    private int lastTrackCount = -1;

    private void refreshTracks() {
        refreshTracks(false);
    }

    private void refreshTracks(boolean force) {
        if (mpv == null || released) return;
        Integer count = safeInt("track-list/count");
        if (count == null || count <= 0) {
            lastTrackCount = 0;
            if (!currentTracks.isEmpty()) {
                currentTracks = Tracks.EMPTY;
                refreshPlaylistTracks();
            }
            return;
        }
        // 轨数量没变就不重复读（每次读 title/lang 时 mpv 对缺失属性会打 E 级日志）
        if (!force && count == lastTrackCount && !currentTracks.isEmpty()) return;
        lastTrackCount = count;
        List<Tracks.Group> groups = new ArrayList<>();
        audioTrackIds.clear();
        videoTrackIds.clear();
        textTrackIds.clear();
        for (int i = 0; i < count; i++) {
            String prefix = "track-list/" + i + "/";
            String type = safeString(prefix + "type");
            if (type == null) continue;
            int media3Type = switch (type) {
                case "video" -> C.TRACK_TYPE_VIDEO;
                case "audio" -> C.TRACK_TYPE_AUDIO;
                case "sub" -> C.TRACK_TYPE_TEXT;
                default -> C.TRACK_TYPE_UNKNOWN;
            };
            if (media3Type == C.TRACK_TYPE_UNKNOWN) continue;
            Integer id = safeInt(prefix + "id");
            if (id == null) continue;
            String title = safeString(prefix + "title");
            String lang = safeString(prefix + "lang");
            String codec = safeString(prefix + "codec");
            Boolean selected = safeBoolean(prefix + "selected");
            boolean isSelected = selected != null && selected;
            Format format = buildFormat(media3Type, id, title, lang, codec, prefix);
            TrackGroup group = new TrackGroup("mpv-" + type + "-" + id, format);
            groups.add(new Tracks.Group(group, false, new int[]{C.FORMAT_HANDLED}, new boolean[]{isSelected}));
            if (media3Type == C.TRACK_TYPE_AUDIO) audioTrackIds.put(id, title == null ? ("Audio " + id) : title);
            else if (media3Type == C.TRACK_TYPE_VIDEO) videoTrackIds.put(id, title == null ? ("Video " + id) : title);
            else textTrackIds.put(id, title == null ? ("Sub " + id) : title);
        }
        Tracks tracks = groups.isEmpty() ? Tracks.EMPTY : new Tracks(groups);
        if (!tracks.equals(currentTracks)) {
            currentTracks = tracks;
            refreshPlaylistTracks();
        }
    }

    private void refreshPlaylistTracks() {
        if (items.isEmpty()) return;
        playlist.clear();
        for (int i = 0; i < items.size(); i++) playlist.add(buildItemData(items.get(i), i));
    }

    private Format buildFormat(int type, int id, @Nullable String title, @Nullable String lang, @Nullable String codec, String prefix) {
        Format.Builder builder = new Format.Builder()
                .setId(String.valueOf(id))
                .setLabel(TextUtils.isEmpty(title) ? (type == C.TRACK_TYPE_AUDIO ? "Audio " + id : type == C.TRACK_TYPE_TEXT ? "Sub " + id : "Video " + id) : title)
                .setLanguage(lang)
                .setCodecs(codec);
        if (type == C.TRACK_TYPE_VIDEO) {
            Integer w = safeInt(prefix + "demux-w");
            Integer h = safeInt(prefix + "demux-h");
            if (w != null) builder.setWidth(w);
            if (h != null) builder.setHeight(h);
        } else if (type == C.TRACK_TYPE_AUDIO) {
            Integer channels = safeInt(prefix + "demux-channel-count");
            Integer rate = safeInt(prefix + "demux-samplerate");
            if (channels != null) builder.setChannelCount(channels);
            if (rate != null) builder.setSampleRate(rate);
        }
        String mime = guessMime(codec, type);
        if (mime != null) builder.setSampleMimeType(mime);
        return builder.build();
    }

    @Nullable
    private static String guessMime(@Nullable String codec, int type) {
        if (codec == null) return null;
        String c = codec.toLowerCase(Locale.ROOT);
        if (type == C.TRACK_TYPE_TEXT) {
            if (c.contains("subrip") || c.equals("srt")) return MimeTypes.APPLICATION_SUBRIP;
            if (c.contains("ass") || c.contains("ssa")) return MimeTypes.TEXT_SSA;
            if (c.contains("webvtt") || c.contains("vtt")) return MimeTypes.TEXT_VTT;
            return null;
        }
        if (c.startsWith("avc") || c.equals("h264")) return MimeTypes.VIDEO_H264;
        if (c.startsWith("hevc") || c.equals("h265")) return MimeTypes.VIDEO_H265;
        if (c.equals("vp9")) return MimeTypes.VIDEO_VP9;
        if (c.equals("av1")) return MimeTypes.VIDEO_AV1;
        if (c.equals("aac")) return MimeTypes.AUDIO_AAC;
        if (c.startsWith("mp3")) return MimeTypes.AUDIO_MPEG;
        if (c.contains("ac3")) return MimeTypes.AUDIO_AC3;
        if (c.contains("eac3")) return MimeTypes.AUDIO_E_AC3;
        if (c.contains("dts")) return MimeTypes.AUDIO_DTS;
        if (c.contains("opus")) return MimeTypes.AUDIO_OPUS;
        if (c.contains("flac")) return MimeTypes.AUDIO_FLAC;
        return null;
    }

    @Nullable
    private Integer safeInt(String prop) {
        try {
            return mpv.getPropertyInt(prop);
        } catch (Exception e) {
            return null;
        }
    }

    @Nullable
    private Boolean safeBoolean(String prop) {
        try {
            return mpv.getPropertyBoolean(prop);
        } catch (Exception e) {
            return null;
        }
    }

    @Nullable
    private String safeString(String prop) {
        try {
            return mpv.getPropertyString(prop);
        } catch (Exception e) {
            return null;
        }
    }

    @Override
    protected ListenableFuture<?> handleSetPlayWhenReady(boolean playWhenReady) {
        this.playWhenReady = playWhenReady;
        if (mpv != null && !released) mpv.setPropertyBoolean("pause", !playWhenReady);
        return Futures.immediateVoidFuture();
    }

    @Override
    protected ListenableFuture<?> handlePrepare() {
        prepared = true;
        return Futures.immediateVoidFuture();
    }

    @Override
    protected ListenableFuture<?> handleSetMediaItems(List<MediaItem> mediaItems, int startIndex, long startPositionMs) {
        items.clear();
        items.addAll(mediaItems);
        playlist.clear();
        for (int i = 0; i < mediaItems.size(); i++) playlist.add(buildItemData(mediaItems.get(i), i));
        if (mediaItems.isEmpty()) {
            currentIndex = C.INDEX_UNSET;
            playbackState = Player.STATE_IDLE;
            return Futures.immediateVoidFuture();
        }
        currentIndex = Math.max(0, Math.min(startIndex, mediaItems.size() - 1));
        MediaItem item = mediaItems.get(currentIndex);
        error = null;
        positionMs = 0;
        bufferedPositionMs = 0;
        durationMs = C.TIME_UNSET;
        lastTrackCount = -1;
        if (!currentTracks.isEmpty()) {
            currentTracks = Tracks.EMPTY;
            refreshPlaylistTracks();
        }
        Uri uri = item.localConfiguration != null ? item.localConfiguration.uri : null;
        playbackState = Player.STATE_BUFFERING;
        if (uri != null && mpv != null && !released) {
            // 必须先 attachSurface 再 loadfile，否则 mpv 初始化 vo/gpu 时报 Missing surface pointer
            pendingUri = uri.toString();
            pendingTitle = item.mediaMetadata == null ? null : MediaItemFactory.getDisplayTitle(item.mediaMetadata);
            pendingStartMs = startPositionMs;
            if (surfaceAttached) doLoad();
        }
        return Futures.immediateVoidFuture();
    }

    private void doLoad() {
        if (pendingUri == null || mpv == null || released) return;
        String uri = pendingUri;
        pendingUri = null;
        // mpv 的 start 不是可 set 的属性，只能作为 loadfile 的选项传入
        String options = (pendingStartMs > 0 && pendingStartMs != C.TIME_UNSET)
                ? "start=" + (pendingStartMs / 1000) : "start=0";
        mpv.command(new String[]{"loadfile", uri, "replace", "-1", options});
        if (pendingTitle != null) applyTitle(pendingTitle);
        pendingTitle = null;
        applySubs(pendingSubs);
        pendingSubs = null;
    }

    private void applyTitle(@Nullable String title) {
        if (!TextUtils.isEmpty(title) && mpv != null) mpv.setPropertyString("force-media-title", title);
    }

    // ===== 播放列表变更（clearMediaItems / replaceMediaItem 会走到这里） =====

    @Override
    protected ListenableFuture<?> handleAddMediaItems(int index, List<MediaItem> mediaItems) {
        int at = Math.max(0, Math.min(index, items.size()));
        items.addAll(at, mediaItems);
        rebuildPlaylist();
        return Futures.immediateVoidFuture();
    }

    @Override
    protected ListenableFuture<?> handleRemoveMediaItems(int fromIndex, int toIndex) {
        int from = Math.max(0, Math.min(fromIndex, items.size()));
        int to = Math.max(from, Math.min(toIndex, items.size()));
        if (from < to) items.subList(from, to).clear();
        rebuildPlaylist();
        if (items.isEmpty()) {
            currentIndex = C.INDEX_UNSET;
            playbackState = Player.STATE_IDLE;
            if (mpv != null && !released) mpv.command(new String[]{"stop"});
        } else {
            currentIndex = Math.max(0, Math.min(currentIndex, items.size() - 1));
        }
        return Futures.immediateVoidFuture();
    }

    @Override
    protected ListenableFuture<?> handleMoveMediaItems(int fromIndex, int toIndex, int newIndex) {
        int from = Math.max(0, Math.min(fromIndex, items.size()));
        int to = Math.max(from, Math.min(toIndex, items.size()));
        if (from < to) {
            List<MediaItem> moved = new ArrayList<>(items.subList(from, to));
            items.subList(from, to).clear();
            int at = Math.max(0, Math.min(newIndex, items.size()));
            items.addAll(at, moved);
        }
        rebuildPlaylist();
        return Futures.immediateVoidFuture();
    }

    private void rebuildPlaylist() {
        playlist.clear();
        for (int i = 0; i < items.size(); i++) playlist.add(buildItemData(items.get(i), i));
    }

    private MediaItemData buildItemData(MediaItem item, int index) {
        return new MediaItemData.Builder("mpv-item-" + index)
                .setMediaItem(item)
                .setMediaMetadata(item.mediaMetadata)
                .setTracks(index == currentIndex ? currentTracks : Tracks.EMPTY)
                .setIsSeekable(true)
                .setIsDynamic(false)
                .setDurationUs(C.TIME_UNSET)
                .build();
    }

    @Override
    protected ListenableFuture<?> handleStop() {
        if (mpv != null && !released) mpv.command(new String[]{"stop"});
        playbackState = Player.STATE_IDLE;
        playWhenReady = false;
        return Futures.immediateVoidFuture();
    }

    @Override
    protected ListenableFuture<?> handleRelease() {
        released = true;
        if (mpv != null) {
            try {
                mpv.removeObserver(this);
                mpv.destroy();
            } catch (Exception ignored) {
            }
        }
        main.removeCallbacksAndMessages(null);
        return Futures.immediateVoidFuture();
    }

    @Override
    protected ListenableFuture<?> handleSetPlaybackParameters(PlaybackParameters playbackParameters) {
        speed = playbackParameters.speed;
        if (mpv != null && !released) mpv.setPropertyDouble("speed", speed);
        return Futures.immediateVoidFuture();
    }

    @Override
    protected ListenableFuture<?> handleSetVolume(float volume) {
        this.volume = volume;
        if (mpv != null && !released) mpv.setPropertyDouble("volume", volume * 100.0);
        return Futures.immediateVoidFuture();
    }

    @Override
    protected ListenableFuture<?> handleSeek(int mediaItemIndex, long positionMs, int seekCommand) {
        if (mpv != null && !released) mpv.setPropertyInt("time-pos", (int) (positionMs / 1000));
        this.positionMs = positionMs;
        return Futures.immediateVoidFuture();
    }

    // ===== 视频输出（Surface / SurfaceHolder / SurfaceView / TextureView） =====

    @Override
    protected ListenableFuture<?> handleSetVideoOutput(Object videoOutput) {
        attachSurface(videoOutput);
        return Futures.immediateVoidFuture();
    }

    @Override
    protected ListenableFuture<?> handleClearVideoOutput(@Nullable Object videoOutput) {
        detachSurface();
        return Futures.immediateVoidFuture();
    }

    private void attachSurface(Object output) {
        if (mpv == null || released) return;
        if (output instanceof Surface) {
            mpv.attachSurface((Surface) output);
            surfaceAttached = true;
            doLoad();
        } else if (output instanceof SurfaceHolder) {
            attachHolder((SurfaceHolder) output);
        } else if (output instanceof SurfaceView) {
            attachHolder(((SurfaceView) output).getHolder());
        } else if (output instanceof TextureView) {
            Surface s = ((TextureView) output).getSurfaceTexture() == null ? null : new Surface(((TextureView) output).getSurfaceTexture());
            if (s != null) {
                mpv.attachSurface(s);
                surfaceAttached = true;
                doLoad();
            }
        }
    }

    private void attachHolder(SurfaceHolder holder) {
        if (attachedHolder == holder && pendingCallback != null) return;
        if (attachedHolder != null && pendingCallback != null) {
            try {
                attachedHolder.removeCallback(pendingCallback);
            } catch (Exception ignored) {
            }
        }
        attachedHolder = holder;
        if (holder.getSurface() != null && holder.getSurface().isValid()) {
            mpv.attachSurface(holder.getSurface());
            surfaceAttached = true;
            doLoad();
            return;
        }
        pendingCallback = new SurfaceHolder.Callback() {
            @Override
            public void surfaceCreated(SurfaceHolder h) {
                if (mpv != null && !released && h.getSurface().isValid()) {
                    mpv.attachSurface(h.getSurface());
                    surfaceAttached = true;
                    doLoad();
                }
            }

            @Override
            public void surfaceChanged(SurfaceHolder h, int format, int width, int height) {
            }

            @Override
            public void surfaceDestroyed(SurfaceHolder h) {
                surfaceAttached = false;
                if (mpv != null && !released) mpv.detachSurface();
            }
        };
        holder.addCallback(pendingCallback);
    }

    private void detachSurface() {
        surfaceAttached = false;
        if (attachedHolder != null && pendingCallback != null) {
            try {
                attachedHolder.removeCallback(pendingCallback);
            } catch (Exception ignored) {
            }
        }
        pendingCallback = null;
        attachedHolder = null;
        if (mpv != null && !released) {
            try {
                mpv.detachSurface();
            } catch (Exception ignored) {
            }
        }
    }

    // ===== MPVLib.EventObserver（回调在 mpv 线程，转回主线程） =====

    @Override
    public void event(int eventId) {
        main.post(() -> {
            if (released) return;
            switch (eventId) {
                case MPVLib.MpvEvent.MPV_EVENT_START_FILE:
                    playbackState = Player.STATE_BUFFERING;
                    break;
                case MPVLib.MpvEvent.MPV_EVENT_FILE_LOADED:
                    playbackState = Player.STATE_READY;
                    observeProperties();
                    refreshTracks();
                    break;
                case MPVLib.MpvEvent.MPV_EVENT_PLAYBACK_RESTART:
                    if (playbackState == Player.STATE_BUFFERING) playbackState = Player.STATE_READY;
                    newlyRenderedFirstFrame = true;
                    break;
                case MPVLib.MpvEvent.MPV_EVENT_VIDEO_RECONFIG:
                    updateVideoSize();
                    refreshTracks();
                    break;
                default:
                    break;
            }
            invalidateState();
        });
    }

    private void observeProperties() {
        mpv.observeProperty("time-pos", MPVLib.MpvFormat.MPV_FORMAT_DOUBLE);
        mpv.observeProperty("duration", MPVLib.MpvFormat.MPV_FORMAT_DOUBLE);
        mpv.observeProperty("demuxer-cache-time", MPVLib.MpvFormat.MPV_FORMAT_DOUBLE);
        mpv.observeProperty("track-list/count", MPVLib.MpvFormat.MPV_FORMAT_INT64);
    }

    private void updateVideoSize() {
        try {
            Integer w = mpv.getPropertyInt("dwidth");
            Integer h = mpv.getPropertyInt("dheight");
            if (w == null) w = mpv.getPropertyInt("width");
            if (h == null) h = mpv.getPropertyInt("height");
            if (w != null && h != null && w > 0 && h > 0) videoSize = new VideoSize(w, h);
        } catch (Exception ignored) {
        }
    }

    @Override
    public void eventEndFile(int reason, int error) {
        main.post(() -> {
            if (released) return;
            if (reason == MPVLib.MpvEndFileReason.MPV_END_FILE_REASON_EOF) {
                playbackState = Player.STATE_ENDED;
                positionMs = durationMs == C.TIME_UNSET ? positionMs : durationMs;
            } else if (reason == MPVLib.MpvEndFileReason.MPV_END_FILE_REASON_ERROR) {
                playbackState = Player.STATE_IDLE;
                this.error = new PlaybackException("mpv end-file error " + error, null, PlaybackException.ERROR_CODE_IO_UNSPECIFIED);
            }
            invalidateState();
        });
    }

    @Override
    public void eventProperty(String property) {
    }

    @Override
    public void eventProperty(String property, long value) {
        if ("track-list/count".equals(property)) {
            main.post(() -> {
                if (released) return;
                refreshTracks();
                invalidateState();
            });
        }
    }

    @Override
    public void eventProperty(String property, double value) {
        main.post(() -> {
            if (released) return;
            switch (property) {
                case "time-pos":
                    positionMs = (long) (value * 1000);
                    break;
                case "duration":
                    durationMs = (long) (value * 1000);
                    break;
                case "demuxer-cache-time":
                    bufferedPositionMs = (long) (value * 1000);
                    break;
                default:
                    return;
            }
            invalidateState();
        });
    }

    @Override
    public void eventProperty(String property, boolean value) {
    }

    @Override
    public void eventProperty(String property, String value) {
    }
}
