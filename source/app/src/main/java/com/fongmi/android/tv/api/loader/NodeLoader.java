package com.fongmi.android.tv.api.loader;

import com.fongmi.android.tv.api.node.NodeRuntime;
import com.github.catvod.crawler.Spider;

public final class NodeLoader extends SpiderLoader {

    public Spider getSpider(String key, String api, String ext) {
        return load(key + '\u0000' + api, null, ext, () -> newSpider(key, api));
    }

    Spider newSpider(String key, String api) {
        com.github.catvod.runtime.NodeRuntimeApi.Client current = NodeRuntime.get().client();
        if (current instanceof com.fongmi.nodejs.NodeClient client) {
            try {
                // 2.5.0（TASK-05）：node:/xxx?file=/sdcard/x.js 这类本地单源，先把源码推给 Node 侧注册路由
                client.ensureLocalSpider(api);
            } catch (Exception e) {
                throw new IllegalStateException("Node local plugin load failed: " + e.getMessage(), e);
            }
        }
        Spider spider = current.spider(api);
        spider.siteKey = key;
        return spider;
    }
}
