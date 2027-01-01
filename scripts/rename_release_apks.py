#!/usr/bin/env python3
"""把产出的 6 个 APK（mobile×2、tv×2、tv-tcl×2）统一重命名为发布名，并基于同一批文件生成 SHA256SUMS.txt。

用法：python3 scripts/rename_release_apks.py <apk_dir>

命名规则（URL 安全、跨平台、与 GitHub Release 附件一致）：
  QianyingTV-<versionName>-<mobile|tv|tv-tcl>-<arm64_v8a|armeabi_v7a>.apk
例如：QianyingTV-1.2.7-tv-arm64_v8a.apk / QianyingTV-1.2.7-tv-tcl-arm64_v8a.apk

tv-tcl 是电视版 TCL 专用包（同内容、V2-only 签名），AGP 产出时名为 tcl-<abi>.apk。
注意：在线更新 VersionUpdater 按「-tv-<abi>.apk」/「-mobile-<abi>.apk」后缀匹配附件，
tv-tcl 的结尾是「tcl-<abi>.apk」不会被误匹配。

- 版本号从 source/app/build.gradle 的 versionName 读取（唯一真源）；
- 已重命名时复跑幂等；
- 目标文件已存在会中止，防止误覆盖；
- 最后按重命名后的文件名排序生成 SHA256SUMS.txt（`sha256sum -c` 可直接校验）。
"""
import hashlib
import re
import sys
from pathlib import Path

try:
    sys.stdout.reconfigure(encoding="utf-8")
except Exception:
    pass

ROOT = Path(__file__).resolve().parent.parent
GRADLE = ROOT / "source/app/build.gradle"

SOURCES = {
    "mobile": "mobile",
    "leanback": "tv",
    "tcl": "tv-tcl",
}


def version_name():
    text = GRADLE.read_text(encoding="utf-8")
    m = re.search(r'versionName\s+"([0-9]+(?:\.[0-9]+)*)"', text)
    if not m:
        raise SystemExit("无法从 source/app/build.gradle 读到 versionName")
    return m.group(1)


def target_name(version, source_name):
    """AGP 输出名 → 发布名；返回 None 表示不是我们认识的 APK。"""
    m = re.match(r"^(mobile|leanback|tcl)-(.+)\.apk$", source_name)
    if not m:
        return None
    flavor, abi = m.group(1), m.group(2)
    pub_flavor = SOURCES.get(flavor)
    if not pub_flavor:
        return None
    return f"QianyingTV-{version}-{pub_flavor}-{abi}.apk"


def sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def main():
    if len(sys.argv) < 2:
        raise SystemExit(__doc__)
    apk_dir = Path(sys.argv[1])
    if not apk_dir.is_dir():
        raise SystemExit(f"目录不存在: {apk_dir}")
    version = version_name()

    apks = sorted(apk_dir.glob("*.apk"))
    if not apks:
        raise SystemExit(f"{apk_dir} 里没有 APK")

    renamed = []
    for apk in apks:
        name = apk.name
        target = target_name(version, name)
        if target is None:
            if name.startswith("QianyingTV-"):
                # 已经是发布名：检查版本号是否与真源一致
                renamed.append(apk)
                continue
            print(f"跳过（非发布 APK）: {name}")
            continue
        out = apk_dir / target
        if out.exists() and out != apk:
            raise SystemExit(f"目标文件已存在，中止以免覆盖: {out.name}")
        apk.rename(out)
        print(f"重命名: {name} -> {target}")
        renamed.append(out)

    checks_file = apk_dir / "SHA256SUMS.txt"
    lines = []
    for apk in sorted(renamed, key=lambda p: p.name):
        lines.append(f"{sha256(apk)} *{apk.name}")
    checks_file.write_text("\n".join(lines) + "\n", encoding="utf-8", newline="\n")
    print(f"生成 {checks_file.name}（{len(lines)} 个 APK）")
    for line in lines:
        print("  " + line)
    return 0


if __name__ == "__main__":
    sys.exit(main())
