#!/usr/bin/env python3
"""版本信息自动同步：唯一真源是 source/app/build.gradle 的 versionName / versionCode。

用法：
  python3 scripts/sync_version.py          # 按 build.gradle 写入同步
  python3 scripts/sync_version.py --check  # 只检查，不同步就退出码 1（CI 门禁用）

同步范围（只改版本号相关的几行，不动人工写的改动说明）：
  - docs/HANDOFF.md 开头 <!-- VERSION:BEGIN --> ... <!-- VERSION:END --> 标记块（没有就自动包住「## 现状」段）
  - README.md 的「当前版本：**X**（versionCode Y）」行与目录树里的 releases/vX/ 行

不改：README.md 的「## X.Y.Z 改了什么」正文、CHANGELOG.md、releases/vX/README.md。
"""
import re
import sys
from pathlib import Path

try:
    sys.stdout.reconfigure(encoding="utf-8")
except Exception:
    pass

ROOT = Path(__file__).resolve().parent.parent
GRADLE = ROOT / "source/app/build.gradle"
HANDOFF = ROOT / "docs/HANDOFF.md"
README = ROOT / "README.md"

BEGIN = "<!-- VERSION:BEGIN 由 scripts/sync_version.py 自动维护，勿手工修改 -->"
END = "<!-- VERSION:END -->"


def read_version():
    text = GRADLE.read_text(encoding="utf-8")
    name = re.search(r'versionName\s+"([0-9]+(?:\.[0-9]+)*)"', text)
    code = re.search(r"versionCode\s+(\d+)", text)
    if not name or not code:
        raise SystemExit("无法从 source/app/build.gradle 读到 versionName / versionCode")
    return name.group(1), code.group(1)


def version_block(name, code):
    """HANDOFF.md 的「现状」段，整段由脚本生成。"""
    return "\n".join([
        BEGIN,
        f"## 现状（版本 {name} / versionCode {code}）",
        "",
        "- 工程位置：`source/`（唯一源码副本）。",
        f"- 发布产物：`releases/v{name}/`（4 个 APK 的 SHA256SUMS.txt + 打包说明 README.md；APK 走 GitHub Releases，不进 git）。",
        f"- 远端仓库：<https://github.com/JTYAD/qianying-tv>（公开，main 分支 + `v{name}` tag + Release）。",
        "- 签名凭据由维护者本地保管，见 `source/local.properties.example`；私钥（`*.jks`）与 `local.properties` 不进仓库。",
        END,
    ])


def sync_handoff(name, code):
    text = HANDOFF.read_text(encoding="utf-8")
    block = version_block(name, code)
    if BEGIN in text and END in text:
        start = text.index(BEGIN)
        end = text.index(END) + len(END)
        new = text[:start] + block + text[end:]
    else:
        # 首次运行：把开头的「## 现状」段（到下一个 ## 之前）包进标记块
        m = re.search(r"^## 现状[^\n]*\n(?:(?!^## ).*\n?)*", text, re.M)
        if not m:
            raise SystemExit("docs/HANDOFF.md 里找不到「## 现状」段，也找不到 VERSION 标记块")
        new = text[:m.start()] + block + "\n" + text[m.end():]
    return text, new


def sync_readme(name, code):
    text = README.read_text(encoding="utf-8")
    new = re.sub(r"(- 当前版本：\*\*)[^*]+(\*\*（versionCode )\d+(）)", rf"\g<1>{name}\g<2>{code}\g<3>", text)
    new = re.sub(r"(├─ releases/)v[0-9.]+(/)\s+[0-9.]+ 版", rf"\g<1>v{name}\g<2>   {name} 版", new)
    return text, new


def main():
    check = "--check" in sys.argv[1:]
    name, code = read_version()
    targets = [(HANDOFF, sync_handoff), (README, sync_readme)]
    changed = []
    for path, fn in targets:
        old, new = fn(name, code)
        if old != new:
            changed.append(path.relative_to(ROOT).as_posix())
            if not check:
                path.write_text(new, encoding="utf-8", newline="\n")
    if check:
        if changed:
            print("版本信息未同步（请运行 python3 scripts/sync_version.py）: " + ", ".join(changed))
            return 1
        print(f"版本信息已同步: {name} / {code}")
        return 0
    print(f"已同步到 {name} / {code}" + (f"：{', '.join(changed)}" if changed else "（无变化）"))
    return 0


if __name__ == "__main__":
    sys.exit(main())
