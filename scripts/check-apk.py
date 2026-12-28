"""Fail if the release APK accidentally switches back to uncompressed DEX."""
import pathlib
import re
import sys
import zipfile

apk = pathlib.Path(sys.argv[1])
with zipfile.ZipFile(apk) as archive:
    dex = [entry for entry in archive.infolist()
           if re.fullmatch(r"classes(?:\d+)?\.dex", entry.filename)]
    if not dex:
        raise SystemExit("No DEX files found in APK")
    uncompressed = [entry.filename for entry in dex if entry.compress_type != zipfile.ZIP_DEFLATED]
    if uncompressed:
        raise SystemExit(f"Uncompressed DEX files: {', '.join(uncompressed)}")
    print(f"DEX: {sum(e.file_size for e in dex):,} bytes compressed to "
          f"{sum(e.compress_size for e in dex):,} bytes")
size = apk.stat().st_size
print(f"APK: {size:,} bytes ({size / 1024**2:.2f} MiB)")
