#!/system/bin/sh
# K70 Ace Tuner - early boot tweaks (before network interfaces are created)
MODDIR=${0%/*}
[ -f "$MODDIR/k70ctl" ] || MODDIR=/data/adb/modules/k70_tuner
exec /system/bin/sh "$MODDIR/k70ctl" early
