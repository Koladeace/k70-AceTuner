import os
import sys
import zipfile

src, out = sys.argv[1], sys.argv[2]
parent = os.path.dirname(out)
if parent:
    os.makedirs(parent, exist_ok=True)
if os.path.exists(out):
    os.remove(out)

with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as z:
    for root, dirs, files in os.walk(src):
        dirs.sort()
        files.sort()
        for name in files:
            full = os.path.join(root, name)
            rel = os.path.relpath(full, src).replace("\\", "/")
            info = zipfile.ZipInfo(rel, (2026, 12, 19, 0, 0, 0))
            info.compress_type = zipfile.ZIP_DEFLATED
            mode = 0o755 if (name.endswith(".sh") or name == "k70ctl") else 0o644
            info.external_attr = (0o100000 | mode) << 16
            with open(full, "rb") as f:
                z.writestr(info, f.read())

print(out)
