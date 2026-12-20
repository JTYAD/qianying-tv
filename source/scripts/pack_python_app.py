#!/usr/bin/env python3
"""把 chaquo/src/main/python 下的 Python 源码打包成内置 Python 运行时用的 app.imy。

内嵌方案里 Python 资产放在 app/src/main/assets/python/<abi>/chaquopy/ 下，
其中 app.imy 是 zip 包（必须 STORED），build.json 里的 assets["app.imy"] 是它的 sha1。
改了 chaquo/src/main/python 下的代码后，重新跑一遍这个脚本即可（不必再重建模块 APK）。

用法：python scripts/pack_python_app.py
"""
import hashlib
import json
import os
import sys
import zipfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PY_SRC = os.path.join(ROOT, 'chaquo', 'src', 'main', 'python')
ASSETS = os.path.join(ROOT, 'app', 'src', 'main', 'assets', 'python')
ABIS = ['arm64-v8a', 'armeabi-v7a']


def build_app_imy():
    import io

    buf = io.BytesIO()
    with zipfile.ZipFile(buf, 'w', zipfile.ZIP_DEFLATED) as archive:
        for base, dirs, files in os.walk(PY_SRC):
            dirs.sort()
            files.sort()
            rel_dir = os.path.relpath(base, PY_SRC)
            if rel_dir != '.':
                archive.writestr(rel_dir.replace(os.sep, '/') + '/', b'')
            for name in files:
                if not name.endswith('.py'):
                    continue
                full = os.path.join(base, name)
                archive.write(full, os.path.relpath(full, PY_SRC).replace(os.sep, '/'))
    return buf.getvalue()


def main():
    data = build_app_imy()
    digest = hashlib.sha1(data).hexdigest()
    print('app.imy %d bytes, sha1 %s' % (len(data), digest))
    for abi in ABIS:
        target = os.path.join(ASSETS, abi, 'chaquopy', 'app.imy')
        if not os.path.isdir(os.path.dirname(target)):
            print('skip %s (missing %s)' % (abi, os.path.dirname(target)))
            continue
        with open(target, 'wb') as f:
            f.write(data)
        build_path = os.path.join(ASSETS, abi, 'chaquopy', 'build.json')
        with open(build_path, 'r', encoding='utf-8') as f:
            build = json.load(f)
        build['assets']['app.imy'] = digest
        with open(build_path, 'w', encoding='utf-8') as f:
            json.dump(build, f, ensure_ascii=False, separators=(',', ':'))
        print('updated', target)
    return 0


if __name__ == '__main__':
    sys.exit(main())
