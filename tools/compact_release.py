"""Recompress this checkout's v2 APK, then verify payloads, alignment and signer.

Run after :app:assembleRelease with Python 3.10+ and zopfli==0.4.0.
The normal Gradle APK is never overwritten. See docs/audits/2026-12-12-round3.md.
"""
import argparse
import hashlib
import os
from pathlib import Path
import re
import subprocess
import tempfile
import zipfile

import zopfli.zlib


class Deflater:
    """One write per member. A ZIP entry uses raw DEFLATE without the zlib wrapper."""

    def compress(self, data):
        return zopfli.zlib.compress(bytes(data), numiterations=12)[2:-4]

    def flush(self):
        return b""


def ordered(entries):
    # Place stored assets into the otherwise empty gaps before page-aligned .so files.
    remaining = list(entries)
    free = 16384
    for lib in [e for e in remaining if e.filename.endswith(".so") and not e.compress_type]:
        free -= 30 + len(lib.filename.encode()) + 32
        remaining.remove(lib)
        for asset in sorted(remaining, key=lambda e: -e.file_size):
            size = 30 + len(asset.filename.encode()) + asset.file_size + 3
            if size <= free and not asset.compress_type and not asset.filename.endswith(".so"):
                free -= size
                remaining.remove(asset)
                yield asset
        yield lib
        free = -lib.file_size % 16384
    yield from remaining


def pack(src, dst):
    with zipfile.ZipFile(src) as source, zipfile.ZipFile(dst, "w") as target:
        for item in ordered(source.infolist()):
            if re.match(r"META-INF/[^/]+\.(SF|RSA|DSA|EC|MF)$", item.filename, re.I):
                raise ValueError("Expected a v2-only APK from this project's release variant")
            data = source.read(item)
            info = zipfile.ZipInfo(item.filename, item.date_time)
            info.compress_type = item.compress_type
            info.external_attr = item.external_attr
            with target.open(info, "w") as writer:
                if info.compress_type == zipfile.ZIP_DEFLATED and data:
                    # CPython's zipfile has no public per-member custom compressor API.
                    if not hasattr(writer, "_compressor"):
                        raise RuntimeError("Unsupported zipfile implementation")
                    writer._compressor = Deflater()
                writer.write(data)


def contents(path):
    with zipfile.ZipFile(path) as archive:
        result = {e.filename: (e.compress_type, hashlib.sha256(archive.read(e)).digest())
                  for e in archive.infolist()}
        if len(result) != len(archive.infolist()):
            raise ValueError("Duplicate archive entries")
        return result


def main():
    project = Path(__file__).resolve().parents[1]
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--build-tools", type=Path, required=True)
    args = parser.parse_args()
    align = args.build_tools / ("zipalign.exe" if os.name == "nt" else "zipalign")
    signer = ["java", "-jar", str(args.build_tools / "lib" / "apksigner.jar")]
    source = project / "app/build/outputs/apk/release/nga-qing-release.apk"
    output = project / "app/build/outputs/compact/nga-qing-release.apk"
    output.parent.mkdir(parents=True, exist_ok=True)

    def certificate(path):
        log = subprocess.check_output([*signer, "verify", "--print-certs", str(path)])
        certs = re.findall(rb"certificate SHA-256 digest: ([a-f0-9]{64})", log)
        if len(certs) != 1:
            raise ValueError("Expected exactly one signer")
        return certs[0]

    original_cert = certificate(source)
    original = contents(source)
    with tempfile.TemporaryDirectory(dir=output.parent) as folder:
        raw, aligned, signed = [Path(folder) / (name + ".apk") for name in ("raw", "aligned", "signed")]
        pack(source, raw)
        subprocess.run([align, "-P", "16", "4", raw, aligned], check=True)
        # Match app/build.gradle.kts, which deliberately uses the local Android debug key.
        keystore = Path(os.environ.get("ANDROID_USER_HOME", Path.home() / ".android")) / "debug.keystore"
        subprocess.run([*signer, "sign", "--ks", keystore, "--ks-key-alias", "androiddebugkey",
                        "--ks-pass", "env:NGA_LOCAL_STORE_PASS", "--v1-signing-enabled", "false",
                        "--v2-signing-enabled", "true", "--v3-signing-enabled", "false",
                        "--v4-signing-enabled", "false", "--out", signed, aligned],
                       env={**os.environ, "NGA_LOCAL_STORE_PASS": "android"}, check=True)
        subprocess.run([align, "-c", "-P", "16", "4", signed], check=True)
        if certificate(signed) != original_cert or contents(signed) != original:
            raise ValueError("Certificate, entry or compression method changed")
        if signed.stat().st_size >= source.stat().st_size:
            raise ValueError("No size reduction")
        os.replace(signed, output)
    print(f"{len(original)} entries verified, {source.stat().st_size} -> {output.stat().st_size} bytes")
    print(output)


if __name__ == "__main__":
    main()
