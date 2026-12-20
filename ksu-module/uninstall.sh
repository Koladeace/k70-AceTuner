#!/system/bin/sh
# K70 Ace Tuner - restore stock settings when the module is removed
MODDIR=${0%/*}
[ -f "$MODDIR/k70ctl" ] || MODDIR=/data/adb/modules/k70_tuner
if [ -f "$MODDIR/k70ctl" ]; then
  /system/bin/sh "$MODDIR/k70ctl" restore >/dev/null 2>&1
fi
rm -rf /data/adb/k70-tuner
