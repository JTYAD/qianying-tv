#!/usr/bin/env python3
"""从 CHANGELOG.md 抽出指定版本的「概要」，作为 GitHub Release 正文（Release 工作流用）。

用法： python3 scripts/release_notes.py 1.3.8 notes.md

只取每段加粗的那一句概要（最多 6 条、每条截断 64 字）——正文整段贴出来会让
站内「发现新版本」卡片过高、按钮被顶出屏幕。找不到该版本的段落时输出一句兜底说明。
"""
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
CHANGELOG = ROOT / "CHANGELOG.md"
MAX_ITEMS = 6
MAX_LEN = 64


def section(version: str) -> str:
    text = CHANGELOG.read_text(encoding="utf-8")
    pattern = re.compile(r"^##\s+" + re.escape(version) + r"[^\n]*\n(.*?)(?=^##\s+|\Z)", re.M | re.S)
    match = pattern.search(text)
    return match.group(1).strip() if match else ""


def summaries(body: str):
    items = []
    for line in body.splitlines():
        raw = line.strip()
        if not raw or "Full Changelog" in raw:
            continue
        is_title = raw.startswith("**")
        text = raw.replace("**", "").replace("`", "").strip()
        text = re.sub(r"^#{1,6}\s*", "", text)
        text = re.sub(r"^[-*+]\s*", "", text)
        while text.startswith("*"):
            text = text[1:].strip()
        if not text or not is_title:
            continue
        if len(text) > MAX_LEN:
            text = text[:MAX_LEN] + "…"
        items.append(text)
        if len(items) >= MAX_ITEMS:
            break
    if not items:
        for line in body.splitlines():
            text = line.strip().replace("**", "").replace("`", "").strip()
            text = re.sub(r"^#{1,6}\s*", "", text)
            text = re.sub(r"^[-*+]?\s*", "", text)
            if not text or "Full Changelog" in text:
                continue
            if len(text) > MAX_LEN:
                text = text[:MAX_LEN] + "…"
            items.append(text)
            if len(items) >= MAX_ITEMS:
                break
    return items


def main() -> int:
    if len(sys.argv) < 3:
        raise SystemExit("用法: release_notes.py <version> <output>")
    version, out = sys.argv[1], Path(sys.argv[2])
    body = section(version)
    items = summaries(body) if body else []
    if not items:
        text = "同步更新，详见仓库 CHANGELOG.md。"
    else:
        text = "\n".join(f"{i}. {item}" for i, item in enumerate(items, 1))
        text += "\n\n完整说明见仓库 CHANGELOG.md。"
    out.write_text(text + "\n", encoding="utf-8")
    print(f"release notes for {version}: {len(items)} items -> {out}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
