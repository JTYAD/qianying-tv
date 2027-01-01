#!/usr/bin/env python3
"""把每个 release APK 里「不属于本 ABI」的 Python 资产删掉，再重新对齐+签名。

背景：assets/python/<abi>/chaquopy 是两个 ABI 各放一份（arm64 27.3MB + armv7 25.1MB），
但一台设备只会用到自己 ABI 那一份，另一份纯属浪费（arm64 包 25MB）。
AGP 的 ABI splits 不会裁剪 assets，所以构建完成后用这个脚本重写 zip。

签名方案固定为 v1 + v2（--v1-signing-enabled true --v2-signing-enabled true
--v3-signing-enabled false --v4-signing-enabled false）：部分老电视/魔改固件对 v3 签名块不友好，
v1+v2 覆盖面最广（v2 给 Android 7.0+，v1 兜底老系统）。

用法：
  python scripts/strip_other_abi.py <apk_dir> <keystore> <alias> <store_pass> <key_pass>

依赖：Android SDK build-tools 里的 zipalign / apksigner（从 ANDROID_HOME 找），JAVA_HOME 可用。
"""
import os
import shutil
import subprocess
import sys
import tempfile
import zipfile

ABIS = ['arm64-v8a', 'armeabi-v7a']


def find_tool(name):
    sdk = os.environ.get('ANDROID_HOME') or os.environ.get('ANDROID_SDK_ROOT')
    if not sdk:
        raise SystemExit('ANDROID_HOME not set')
    bt = os.path.join(sdk, 'build-tools')
    versions = sorted(os.listdir(bt), reverse=True)
    suffixes = ['', '.bat', '.cmd', '.exe'] if os.name == 'nt' else ['']
    for v in versions:
        for suffix in suffixes:
            exe = os.path.join(bt, v, name + suffix)
            if os.path.exists(exe):
                return exe
    raise SystemExit('%s not found under %s' % (name, bt))


def abi_of(apk_name):
    for abi in ABIS:
        if abi.replace('-', '_') in apk_name:
            return abi
    return None


def strip(apk_path, keep_abi, tmp_dir):
    out = os.path.join(tmp_dir, os.path.basename(apk_path) + '.stripped')
    dropped = 0
    dropped_bytes = 0
    zin = zipfile.ZipFile(apk_path)
    with zipfile.ZipFile(out, 'w') as zout:
        for info in zin.infolist():
            name = info.filename
            if info.is_dir():
                continue
            if name.startswith('assets/python/') and not name.startswith('assets/python/%s/' % keep_abi):
                dropped += 1
                dropped_bytes += info.file_size
                continue
            data = zin.read(name)
            stored = info.compress_type == zipfile.ZIP_STORED
            zi = zipfile.ZipInfo(name, date_time=info.date_time)
            zi.compress_type = zipfile.ZIP_STORED if stored else zipfile.ZIP_DEFLATED
            zi.external_attr = info.external_attr
            zout.writestr(zi, data)
    zin.close()
    return out, dropped, dropped_bytes


def main():
    if len(sys.argv) < 6:
        raise SystemExit(__doc__)
    apk_dir, keystore, alias, store_pass, key_pass = sys.argv[1:6]
    zipalign = find_tool('zipalign')
    apksigner = find_tool('apksigner')
    tmp_dir = tempfile.mkdtemp(prefix='stripabi_')
    try:
        for name in sorted(os.listdir(apk_dir)):
            if not name.endswith('.apk'):
                continue
            keep = abi_of(name)
            if keep is None:
                print('skip %s (no ABI in name)' % name)
                continue
            src = os.path.join(apk_dir, name)
            before = os.path.getsize(src)
            stripped, dropped, dropped_bytes = strip(src, keep, tmp_dir)
            aligned = os.path.join(tmp_dir, name + '.aligned')
            # libnode.so 的 p_align 是 16KB（Android 15 16KB 页要求），这里按 16KB 对齐 .so
            r = subprocess.run([zipalign, '-f', '-P', '16', '4', stripped, aligned], capture_output=True, text=True)
            if r.returncode != 0:
                print('zipalign failed for %s: %s' % (name, (r.stdout + r.stderr)[-400:]))
                continue
            signed = os.path.join(tmp_dir, name + '.signed')
            cmd = [apksigner, 'sign', '--ks', keystore, '--ks-key-alias', alias,
                   '--ks-pass', 'pass:' + store_pass, '--key-pass', 'pass:' + key_pass,
                   '--v1-signing-enabled', 'true', '--v2-signing-enabled', 'true',
                   '--v3-signing-enabled', 'false', '--v4-signing-enabled', 'false',
                   '--out', signed, aligned]
            r = subprocess.run(cmd, capture_output=True, text=True)
            if r.returncode != 0:
                print('apksigner failed for %s: %s' % (name, (r.stdout + r.stderr)[-400:]))
                continue
            # --min-sdk-version 21：APK 的 minSdk 是 24，apksigner 默认按 24 校验就不会去验 v1，
            # 这里按 21 校验才能把 v1(JAR) + v2 两套签名都验一遍
            r = subprocess.run([apksigner, 'verify', '--verbose', '--min-sdk-version', '21', signed], capture_output=True, text=True)
            vtext = r.stdout + r.stderr
            if r.returncode != 0:
                print('verify failed for %s: %s' % (name, vtext[-400:]))
                continue
            # 2.3.9：复核签名方案必须是 v1 + v2，不能带 v3
            if ('Verified using v1 scheme (JAR signing): true' not in vtext
                    or 'Verified using v2 scheme (APK Signature Scheme v2): true' not in vtext
                    or 'Verified using v3 scheme (APK Signature Scheme v3): true' in vtext):
                print('verify scheme mismatch for %s: %s' % (name, vtext[-400:]))
                continue
            shutil.move(signed, src)
            after = os.path.getsize(src)
            print('%s: %.1f MB -> %.1f MB (dropped %d entries, %.1f MB)' % (name, before / 1048576, after / 1048576, dropped, dropped_bytes / 1048576))
    finally:
        shutil.rmtree(tmp_dir, ignore_errors=True)


if __name__ == '__main__':
    main()
