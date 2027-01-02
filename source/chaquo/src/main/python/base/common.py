# 2.4.9：补齐 TVBox / OK影视 老插件常见的 base.common —— 把 base.spider.Spider 上已有的辅助方法暴露成模块级函数
from base.spider import Spider

import json
import re

_spider = Spider()


def fetch(url, params=None, cookies=None, headers=None, timeout=15, verify=False, stream=False, allow_redirects=True):
    return _spider.fetch(url, params=params, cookies=cookies, headers=headers, timeout=timeout, verify=verify, stream=stream, allow_redirects=allow_redirects)


def post(url, params=None, data=None, json=None, cookies=None, headers=None, timeout=15, verify=False, stream=False, allow_redirects=True):
    return _spider.post(url, params=params, data=data, json=json, cookies=cookies, headers=headers, timeout=timeout, verify=verify, stream=stream, allow_redirects=allow_redirects)


def postJson(url, data=None, headers=None, cookies=None, timeout=15, verify=False, **kwargs):
    return _spider.postJson(url, data=data, headers=headers, cookies=cookies, timeout=timeout, verify=verify, **kwargs)


def html(content):
    return _spider.html(content)


def regStr(reg, src, group=1):
    return _spider.regStr(reg, src, group)


def removeHtmlTags(src):
    return _spider.removeHtmlTags(src)


def cleanText(src):
    return _spider.cleanText(src)


def str2json(text):
    return json.loads(text)


def json2str(value):
    return json.dumps(value, ensure_ascii=False)
