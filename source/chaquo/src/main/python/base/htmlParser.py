# 2.4.9：补齐 TVBox / OK影视 老插件常见的 base.htmlParser —— 只做「导入不报错 + 最小等价实现」
# 注：lxml 在函数内延迟导入 —— 保证 `import base.htmlParser` 本身不依赖 lxml（纯 JVM / 无 lxml 环境也能导入）


def html(content):
    """把 HTML 文本/字节解析成 lxml 元素树。"""
    if content is None:
        return None
    from lxml import etree

    if isinstance(content, str):
        content = content.encode("utf-8", "ignore")
    return etree.HTML(content)


def xpText(elem, xpath, default=""):
    """对 lxml 元素执行 xpath，取第一个结果并去空白；取不到返回 default。"""
    if elem is None:
        return default
    try:
        result = elem.xpath(xpath)
    except Exception:
        return default
    if not result:
        return default
    value = result[0]
    if value is None:
        return default
    if isinstance(value, str):
        return value.strip()
    text = getattr(value, "text_content", None)
    if callable(text):
        try:
            return text().strip()
        except Exception:
            pass
    return str(value).strip()


def text(elem):
    """取元素的纯文本（去首尾空白）；elem 为空返回空串。"""
    if elem is None:
        return ""
    value = getattr(elem, "text_content", None)
    if callable(value):
        try:
            return value().strip()
        except Exception:
            return ""
    return str(getattr(elem, "text", "") or "").strip()


class HtmlParser:

    def __init__(self, content=None):
        self._html = html(content) if content is not None else None

    def html(self, content=None):
        if content is not None:
            self._html = html(content)
        return self._html

    def xpText(self, elem, xpath, default=""):
        return xpText(elem, xpath, default)

    def text(self, elem):
        return text(elem)
