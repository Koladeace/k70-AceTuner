import sys
import zipfile

apk, dex, out = sys.argv[1], sys.argv[2], sys.argv[3]
with zipfile.ZipFile(apk, "r") as zin, zipfile.ZipFile(out, "w") as zout:
    for item in zin.infolist():
        zout.writestr(item, zin.read(item.filename))
    zout.write(dex, "classes.dex")
