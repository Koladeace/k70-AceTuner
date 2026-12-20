#!/system/bin/sh
# K70 Ace Tuner - late boot tweaks (settings + qdisc verification)
MODDIR=${0%/*}
[ -f "$MODDIR/k70ctl" ] || MODDIR=/data/adb/modules/k70_tuner
mkdir -p /data/adb/k70-tuner
( /system/bin/sh "$MODDIR/k70ctl" boot >> /data/adb/k70-tuner/boot.log 2>&1 ) &
exit 0
