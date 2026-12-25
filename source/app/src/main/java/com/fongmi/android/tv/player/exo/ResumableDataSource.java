package com.fongmi.android.tv.player.exo;

import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.media3.common.C;
import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.DataSpec;
import androidx.media3.datasource.HttpDataSource;
import androidx.media3.datasource.TransferListener;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 兼容「服务端每次只给固定一小段（常见 1MB）Range」的播放地址：
 * 猫源（JmServer 风格 hgapple.mp4 等）对任意 Range 请求只回 1MB 就 EOF，
 * 但 Content-Range 里写着完整 total（如 bytes 0-1048575/11437521）。
 * ExoPlayer 的 OkHttpDataSource 把 EOF 当文件结束，流就此中断 → 播放报
 * IO Unspecified / Container Unsupported，然后被判失败换源；而 ijk / mpv 会自己续传所以能播。
 * 这里在每次 EOF 时看「已读绝对位置 < 本次请求的终点」，没到就自动用新的 Range 续上。
 */
final class ResumableDataSource implements DataSource {

    private final DataSource.Factory factory;
    private final List<TransferListener> listeners = new CopyOnWriteArrayList<>();
    private DataSource current;
    private DataSpec dataSpec;
    /** 整份资源总长（来自 Content-Range 的 total），未知为 C.LENGTH_UNSET。 */
    private long total = C.LENGTH_UNSET;
    /** 本次 open() 允许读到的绝对终点（requested length 或 total），未知为 C.LENGTH_UNSET。 */
    private long limit = C.LENGTH_UNSET;
    private long absolutePosition;
    private boolean opened;
    private int resumes;

    ResumableDataSource(DataSource.Factory factory) {
        this.factory = factory;
    }

    @Override
    public void addTransferListener(@NonNull TransferListener transferListener) {
        listeners.add(transferListener);
    }

    @Override
    public long open(@NonNull DataSpec dataSpec) throws IOException {
        this.dataSpec = dataSpec;
        this.absolutePosition = dataSpec.position;
        this.resumes = 0;
        current = create();
        current.open(dataSpec);
        total = resolveTotal(current);
        limit = dataSpec.length != C.LENGTH_UNSET ? dataSpec.position + dataSpec.length : total;
        opened = true;
        if (dataSpec.length != C.LENGTH_UNSET) return dataSpec.length;
        return total != C.LENGTH_UNSET ? Math.max(0, total - dataSpec.position) : C.LENGTH_UNSET;
    }

    private DataSource create() {
        DataSource source = factory.createDataSource();
        for (TransferListener listener : listeners) source.addTransferListener(listener);
        return source;
    }

    /** 从响应头解析「整份资源」的长度：Content-Range 的 total 优先，其次 200 响应的 Content-Length。 */
    private static long resolveTotal(DataSource source) {
        if (!(source instanceof HttpDataSource http)) return C.LENGTH_UNSET;
        Map<String, List<String>> headers = http.getResponseHeaders();
        String range = first(headers, "Content-Range");
        if (range != null) {
            long parsed = parseRangeTotal(range);
            if (parsed != C.LENGTH_UNSET) return parsed;
        }
        if (http.getResponseCode() == 200) {
            String length = first(headers, "Content-Length");
            if (length != null) {
                try {
                    return Long.parseLong(length.trim());
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return C.LENGTH_UNSET;
    }

    private static String first(Map<String, List<String>> headers, String name) {
        for (Map.Entry<String, List<String>> entry : headers.entrySet()) {
            if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(name) && entry.getValue() != null && !entry.getValue().isEmpty()) return entry.getValue().get(0);
        }
        return null;
    }

    /** "bytes 0-1048575/11437521" → 11437521；"bytes 0-1048575/*" → 未知。 */
    static long parseRangeTotal(String value) {
        int slash = value.lastIndexOf('/');
        if (slash < 0) return C.LENGTH_UNSET;
        String tail = value.substring(slash + 1).trim();
        if (tail.isEmpty() || "*".equals(tail)) return C.LENGTH_UNSET;
        try {
            long parsed = Long.parseLong(tail);
            return parsed > 0 ? parsed : C.LENGTH_UNSET;
        } catch (NumberFormatException e) {
            return C.LENGTH_UNSET;
        }
    }

    @Override
    public int read(@NonNull byte[] buffer, int offset, int length) throws IOException {
        if (length == 0) return 0;
        if (limit != C.LENGTH_UNSET && absolutePosition >= limit) return C.RESULT_END_OF_INPUT;
        int want = length;
        if (limit != C.LENGTH_UNSET) want = (int) Math.min(length, limit - absolutePosition);
        int read = current.read(buffer, offset, want);
        if (read != C.RESULT_END_OF_INPUT) {
            if (read > 0) absolutePosition += read;
            return read;
        }
        // EOF：服务端到本次封顶就断开了；还没到终点就自动续 Range
        if (!opened || limit == C.LENGTH_UNSET || absolutePosition >= limit || resumes >= 4096) return C.RESULT_END_OF_INPUT;
        return resume(buffer, offset, want);
    }

    private int resume(byte[] buffer, int offset, int length) throws IOException {
        long before = absolutePosition;
        closeCurrent();
        DataSpec next = dataSpec.buildUpon().setPosition(before).setLength(C.LENGTH_UNSET).build();
        current = create();
        current.open(next);
        resumes++;
        int read = current.read(buffer, offset, length);
        if (read != C.RESULT_END_OF_INPUT) {
            if (read > 0) absolutePosition += read;
            return read;
        }
        // 续传后立刻又是 EOF（服务端不给这个位置）→ 直接结束，别死循环
        if (absolutePosition <= before) return C.RESULT_END_OF_INPUT;
        return resume(buffer, offset, length);
    }

    private void closeCurrent() {
        DataSource source = current;
        current = null;
        if (source == null) return;
        try {
            source.close();
        } catch (IOException | RuntimeException ignored) {
        }
    }

    @Nullable
    @Override
    public Uri getUri() {
        return current == null ? (dataSpec == null ? null : dataSpec.uri) : current.getUri();
    }

    @Override
    public void close() throws IOException {
        opened = false;
        DataSource source = current;
        current = null;
        if (source != null) source.close();
    }
}
