#!/usr/bin/env python3
"""从根目录 DISCLAIMER.md 生成 App 内只读免责声明文案（assets/about_disclaimer.txt）。

用法：python3 scripts/sync_disclaimer.py
改完 DISCLAIMER.md 后跑一次即可，避免两份手抄不一致。
"""
import re
from pathlib import Path

root = Path(__file__).resolve().parent.parent
src = root / "DISCLAIMER.md"
dst = root / "source/app/src/main/assets/about_disclaimer.txt"

lines = []
for line in src.read_text(encoding="utf-8").splitlines():
    m = re.match(r"^#{1,4}\s+(.*)$", line.strip())
    if m:
        text = m.group(1).strip()
        lines.append("【" + text + "】")
    else:
        lines.append(line)
dst.write_text("\n".join(lines).strip() + "\n", encoding="utf-8")
print(f"synced -> {dst}")
