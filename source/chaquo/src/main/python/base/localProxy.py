# 2.4.9：补齐 TVBox / OK影视 老插件常见的 base.localProxy —— 只做「导入不报错 + 最小等价实现」
# 老插件常见写法：from base.localProxy import Proxy / localProxy
#   class MyProxy(Proxy):
#       def localProxy(self, param): ...
# 或者直接调 localProxy(param)（转发到当前 Spider 实例的 localProxy）。


def _spider():
    from base.spider import Spider

    return Spider()


def localProxy(param, spider=None):
    """转发到 Spider 实例的 localProxy(param)；默认返回 [404, text/plain, ""]。"""
    if spider is not None:
        return spider.localProxy(param)
    return _spider().localProxy(param)


class Proxy:

    def __init__(self, spider=None):
        self._spider = spider

    def localProxy(self, param):
        return localProxy(param, self._spider)

    def proxy(self, param):
        return self.localProxy(param)

    def getProxyUrl(self, params=None, local=True):
        spider = self._spider or _spider()
        return spider.getProxyUrl(params, local)

    def proxyUrl(self, params=None, local=True):
        spider = self._spider or _spider()
        return spider.proxyUrl(params, local)
