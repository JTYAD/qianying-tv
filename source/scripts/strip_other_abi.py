#!/usr/bin/env python3
"""把每个 release APK 里「不属于本 ABI」的 Python 资产删掉，再重新对齐+签名。

背景：assets/python/<abi>/chaquopy 是两个 ABI 各放一份（arm64 27.3MB + armv7 25.1MB），
但一台设备只会用到自己 ABI 那一份，另一份纯属浪费（arm64 包 25MB）。
AGP 的 ABI splits 不会裁剪 assets，所以构建完成后用这个脚本重写 zip。

另外：TV（leanback）目录会额外产出一份「TCL 专用包」tcl-<abi>.apk —— 与对应
leanback 包内容完全一致，只把签名方案固定为 V2-only（无 v1/v3/v4），给 TCL 电视
上部分固件包安装器（对 v3 签名块不友好）用。同一把密钥、同一证书，可互相覆盖升级。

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


def sign_v2_only(apksigner, aligned, out, keystore, alias, store_pass, key_pass):
    """只用 v2 签名（--v1/--v3/--v4 全关），给 TCL 电视机的专用包。"""
    cmd = [apksigner, 'sign', '--ks', keystore, '--ks-key-alias', alias,
           '--ks-pass', 'pass:' + store_pass, '--key-pass', 'pass:' + key_pass,
           '--v1-signing-enabled', 'false', '--v2-signing-enabled', 'true',
           '--v3-signing-enabled', 'false', '--v4-signing-enabled', 'false',
           '--out', out, aligned]
    r = subprocess.run(cmd, capture_output=True, text=True)
    if r.returncode != 0:
        return 'apksigner(v2-only) failed: %s' % (r.stdout + r.stderr)[-400:]
    r = subprocess.run([apksigner, 'verify', '--verbose', out], capture_output=True, text=True)
    text = r.stdout + r.stderr
    if r.returncode != 0:
        return 'verify(v2-only) failed: %s' % text[-400:]
    if 'Verified using v3 scheme (APK Signature Scheme v3): true' in text or 'Verified using v1 scheme (JAR signing): true' in text:
        return 'v2-only 校验不符合预期: %s' % text[-400:]
    if 'Verified using v2 scheme (APK Signature Scheme v2): true' not in text:
        return 'v2-only 校验不含 v2: %s' % text[-400:]
    return None


def main():
    if len(sys.argv) < 6:
        raise SystemExit(__doc__)
    apk_dir, keystore, alias, store_pass, key_pass = sys.argv[1:6]
    zipalign = find_tool('zipalign')
    apksigner = find_tool('apksigner')
    tmp_dir = tempfile.mkdtemp(prefix='stripabi_')
    # TV（leanback）目录才产出 TCL 专用包
    is_tv_dir = '/leanback/' in apk_dir.replace('\\', '/')
    try:
        for name in sorted(os.listdir(apk_dir)):
            if not name.endswith('.apk'):
                continue
            if name.startswith('tcl-'):
                continue  # 上次跑出来的 TCL 专用包，跳过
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
                   '--out', signed, aligned]
            r = subprocess.run(cmd, capture_output=True, text=True)
            if r.returncode != 0:
                print('apksigner failed for %s: %s' % (name, (r.stdout + r.stderr)[-400:]))
                continue
            r = subprocess.run([apksigner, 'verify', signed], capture_output=True, text=True)
            if r.returncode != 0:
                print('verify failed for %s: %s' % (name, (r.stdout + r.stderr)[-400:]))
                continue
            shutil.move(signed, src)
            after = os.path.getsize(src)
            print('%s: %.1f MB -> %.1f MB (dropped %d entries, %.1f MB)' % (name, before / 1048576, after / 1048576, dropped, dropped_bytes / 1048576))
            if is_tv_dir:
                # TCL 专用包：同内容、只签 V2（aligned 是同一份裁剪+对齐的产物）
                tcl_name = 'tcl-' + keep.replace('-', '_') + '.apk'
                tcl_out = os.path.join(tmp_dir, tcl_name)
                err = sign_v2_only(apksigner, aligned, tcl_out, keystore, alias, store_pass, key_pass)
                if err:
                    print('TCL 包失败（%s）: %s' % (name, err))
                    continue
                tcl_dst = os.path.join(apk_dir, tcl_name)
                shutil.move(tcl_out, tcl_dst)
                print('%s -> %s (v2-only, %.1f MB)' % (name, tcl_name, os.path.getsize(tcl_dst) / 1048576))
    finally:
        shutil.rmtree(tmp_dir, ignore_errors=True)


if __name__ == '__main__':
    main()
