#!/usr/bin/env python3
"""从 CHANGELOG.md 抽出指定版本的更新说明，作为 GitHub Release 正文（Release 工作流用）。

用法： python3 scripts/release_notes.py 1.3.7 notes.md

找不到该版本的段落时输出一句兜底说明并退出 0（不让发版流程失败）。
"""
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
CHANGELOG = ROOT / "CHANGELOG.md"


def section(version: str) -> str:
    text = CHANGELOG.read_text(encoding="utf-8")
    pattern = re.compile(r"^##\s+" + re.escape(version) + r"[^\n]*\n(.*?)(?=^##\s+|\Z)", re.M | re.S)
    match = pattern.search(text)
    return match.group(1).strip() if match else ""


def main() -> int:
    if len(sys.argv) < 3:
        raise SystemExit("用法: release_notes.py <version> <output>")
    version, out = sys.argv[1], Path(sys.argv[2])
    body = section(version)
    if not body:
        body = "同步更新，详见仓库 CHANGELOG.md。"
    out.write_text(body + "\n", encoding="utf-8")
    print(f"release notes for {version}: {len(body)} chars -> {out}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
