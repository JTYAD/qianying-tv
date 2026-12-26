package com.github.catvod.runtime;

import android.content.Context;
import android.content.Intent;

import com.github.catvod.crawler.Spider;
import com.google.gson.JsonObject;

import java.io.IOException;

public interface NodeRuntimeApi extends RuntimePlugin {

    String SERVICE_CLASS = "com.fongmi.android.tv.api.node.NodeService";
    String SERVICE_ACTION = "com.fongmi.nodejs.START";

    Client create(Context context, Callback callback);

    void startProcess(Context context, Intent intent);

    interface Client {

        LoadedConfig loadConfig(String source) throws Exception;

        /** 强制联网检查更新：本地缓存 md5 与远端不同才下载替换。默认退回普通 loadConfig。 */
        default LoadedConfig loadConfig(String source, boolean force) throws Exception {
            return loadConfig(source);
        }

        /** 最近一次 load 是否真的换上了新下载的 bundle（用于「配置已更新 / 已是最新」提示）。 */
        default boolean lastLoadUpdated() {
            return false;
        }

        /** 最近一次强制更新失败的原因（空串表示没有失败；失败时旧缓存仍在用）。 */
        default String lastUpdateError() {
            return "";
        }

        void check() throws Exception;

        void clear();

        void accept(LoadedConfig loaded) throws IOException;

        void prune(LoadedConfig loaded, Iterable<String> sources, String currentSource) throws IOException;

        boolean fail(LoadedConfig loaded);

        void cancelLoad();

        Spider spider(String api);
    }

    record LoadedConfig(String json, long session) {
    }

    interface Callback {

        String onMessage(String action, JsonObject options);

        void onPlayInfo(String flag, String id);
    }
}
