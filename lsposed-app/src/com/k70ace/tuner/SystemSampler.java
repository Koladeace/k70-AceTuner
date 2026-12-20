package com.k70ace.tuner;

import android.app.ActivityManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.TrafficStats;
import android.os.BatteryManager;
import android.os.Build;
import android.os.PowerManager;
import android.os.SystemClock;

import java.io.BufferedReader;
import java.io.FileReader;

/** Lee metricas del sistema sin Root: bateria, CPU, RAM, red y pantalla. */
final class SystemSampler {
    private final Context ctx;
    private final BatteryManager batteryManager;
    private final ActivityManager activityManager;
    private final ConnectivityManager connectivityManager;
    private final PowerManager powerManager;
    private final ActivityManager.MemoryInfo memInfo = new ActivityManager.MemoryInfo();

    private long prevCpuTotal = -1L;
    private long prevCpuIdle = -1L;
    private float lastCpu = 0f;
    private long prevRx = -1L;
    private long prevTx = -1L;
    private long prevNetElapsed = 0L;
    private long lastBatteryTime = 0L;
    private float lastBatteryPct = 0f;
    private float lastBatteryTemp = 0f;

    SystemSampler(Context ctx) {
        this.ctx = ctx.getApplicationContext();
        this.batteryManager = (BatteryManager) this.ctx.getSystemService(Context.BATTERY_SERVICE);
        this.activityManager = (ActivityManager) this.ctx.getSystemService(Context.ACTIVITY_SERVICE);
        this.connectivityManager = (ConnectivityManager) this.ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
        this.powerManager = (PowerManager) this.ctx.getSystemService(Context.POWER_SERVICE);
    }

    MonitorState.Sample sample() {
        MonitorState.Sample s = new MonitorState.Sample();
        s.time = System.currentTimeMillis();
        readBattery(s);
        readCpu(s);
        readMemory(s);
        readNetwork(s);
        try {
            s.screenOn = powerManager != null && powerManager.isInteractive();
        } catch (Throwable t) {
            s.screenOn = true;
        }
        return s;
    }

    private void readBattery(MonitorState.Sample s) {
        int level = -1, scale = 100, tempTenths = Integer.MIN_VALUE, voltageMv = 0, status = 0, plugged = 0;
        try {
            IntentFilter filter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
            Intent b = null;
            if (Build.VERSION.SDK_INT >= 33) {
                try {
                    b = ctx.registerReceiver(null, filter, Context.RECEIVER_NOT_EXPORTED);
                } catch (Throwable ignored) {
                }
            }
            if (b == null) b = ctx.registerReceiver(null, filter);
            if (b != null) {
                level = b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                scale = b.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
                tempTenths = b.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Integer.MIN_VALUE);
                voltageMv = b.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0);
                status = b.getIntExtra(BatteryManager.EXTRA_STATUS, 0);
                plugged = b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
            }
        } catch (Throwable ignored) {
        }
        if (level < 0 && batteryManager != null) {
            try {
                level = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
                scale = 100;
            } catch (Throwable ignored) {
            }
        }
        if (level < 0) level = Math.round(lastBatteryPct);
        float pct = scale > 0 ? (level * 100f / scale) : lastBatteryPct;
        if (pct < 0 || pct > 100) pct = lastBatteryPct;
        s.batteryPct = pct;
        lastBatteryPct = pct;

        float temp = lastBatteryTemp;
        if (tempTenths != Integer.MIN_VALUE) temp = tempTenths / 10f;
        else {
            long sysTemp = readLongFile("/sys/class/power_supply/battery/temp");
            if (sysTemp > 0) temp = sysTemp / 10f;
        }
        if (temp < -20f || temp > 90f) temp = lastBatteryTemp;
        s.batteryTempC = temp;
        lastBatteryTemp = temp;

        long currentUa = 0L;
        try {
            if (batteryManager != null) {
                int v = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
                if (v != Integer.MIN_VALUE) currentUa = v;
            }
        } catch (Throwable ignored) {
        }
        if (currentUa == 0L) {
            long sys = readLongFile("/sys/class/power_supply/battery/current_now");
            if (sys != Long.MIN_VALUE) currentUa = sys;
        }
        float currentMa = currentUa / 1000f;
        if (Math.abs(currentMa) > 20000f) currentMa = 0f;
        s.batteryCurrentMa = currentMa;
        float volts = voltageMv > 0 ? voltageMv / 1000f : 3.85f;
        s.batteryPowerW = Math.abs(currentMa) / 1000f * volts;
        s.charging = status == BatteryManager.BATTERY_STATUS_CHARGING
                || status == BatteryManager.BATTERY_STATUS_FULL
                || plugged != 0;
        if (s.charging && Math.abs(currentMa) < 50f) {
            // En carga lenta algunos equipos reportan 0; mantener voltaje para el calculo visual.
            s.batteryPowerW = Math.abs(currentMa) / 1000f * volts;
        }
        lastBatteryTime = s.time;
    }

    private void readCpu(MonitorState.Sample s) {
        float usage = -1f;
        try {
            BufferedReader br = new BufferedReader(new FileReader("/proc/stat"));
            try {
                String line = br.readLine();
                if (line != null && line.startsWith("cpu")) {
                    String[] p = line.trim().split("\\s+");
                    long total = 0L;
                    long idle = 0L;
                    for (int i = 1; i < p.length && i <= 8; i++) {
                        try {
                            long v = Long.parseLong(p[i]);
                            total += v;
                            if (i == 4 || i == 5) idle += v;
                        } catch (NumberFormatException ignored) {
                        }
                    }
                    if (prevCpuTotal >= 0 && total > prevCpuTotal) {
                        long dt = total - prevCpuTotal;
                        long di = Math.max(0L, idle - prevCpuIdle);
                        usage = 100f * (1f - (float) di / (float) dt);
                    } else {
                        usage = lastCpu;
                    }
                    prevCpuTotal = total;
                    prevCpuIdle = idle;
                    if (usage < 0f) usage = 0f;
                    if (usage > 100f) usage = 100f;
                }
            } finally {
                br.close();
            }
        } catch (Throwable ignored) {
        }
        if (usage < 0f) {
            try {
                BufferedReader br = new BufferedReader(new FileReader("/proc/loadavg"));
                try {
                    String line = br.readLine();
                    if (line != null) {
                        String first = line.trim().split("\\s+")[0];
                        float load = Float.parseFloat(first);
                        int cores = Math.max(1, Runtime.getRuntime().availableProcessors());
                        usage = Math.min(100f, load * 100f / cores);
                    }
                } finally {
                    br.close();
                }
            } catch (Throwable ignored) {
            }
        }
        if (usage >= 0f) lastCpu = usage;
        s.cpuPct = usage >= 0f ? usage : lastCpu;
    }

    private void readMemory(MonitorState.Sample s) {
        try {
            activityManager.getMemoryInfo(memInfo);
            long total = memInfo.totalMem;
            long avail = memInfo.availMem;
            long used = Math.max(0L, total - avail);
            s.memTotalMb = total / (1024L * 1024L);
            s.memUsedMb = used / (1024L * 1024L);
            s.memPct = total > 0 ? used * 100f / total : 0f;
        } catch (Throwable t) {
            s.memTotalMb = 0;
            s.memUsedMb = 0;
            s.memPct = 0f;
        }
    }

    private void readNetwork(MonitorState.Sample s) {
        long now = SystemClock.elapsedRealtime();
        long rx = TrafficStats.getTotalRxBytes();
        long tx = TrafficStats.getTotalTxBytes();
        if (rx == TrafficStats.UNSUPPORTED || tx == TrafficStats.UNSUPPORTED) {
            s.netRxKBps = 0f;
            s.netTxKBps = 0f;
        } else if (prevRx >= 0 && prevNetElapsed > 0 && now > prevNetElapsed) {
            float dt = (now - prevNetElapsed) / 1000f;
            long drx = Math.max(0L, rx - prevRx);
            long dtx = Math.max(0L, tx - prevTx);
            s.netRxKBps = drx / 1024f / dt;
            s.netTxKBps = dtx / 1024f / dt;
        } else {
            s.netRxKBps = 0f;
            s.netTxKBps = 0f;
        }
        prevRx = rx;
        prevTx = tx;
        prevNetElapsed = now;

        String type = "Sin conexion";
        try {
            if (connectivityManager != null) {
                Network n = connectivityManager.getActiveNetwork();
                NetworkCapabilities caps = n == null ? null : connectivityManager.getNetworkCapabilities(n);
                if (caps != null) {
                    boolean vpn = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN);
                    if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) type = vpn ? "WiFi/VPN" : "WiFi";
                    else if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) type = vpn ? "Datos/VPN" : "Datos";
                    else if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) type = vpn ? "Ethernet/VPN" : "Ethernet";
                    else if (vpn) type = "VPN";
                    else type = "Conectado";
                }
            }
        } catch (Throwable ignored) {
        }
        s.netType = type;
    }

    private static long readLongFile(String path) {
        try {
            BufferedReader br = new BufferedReader(new FileReader(path));
            try {
                String line = br.readLine();
                if (line == null) return Long.MIN_VALUE;
                return Long.parseLong(line.trim());
            } finally {
                br.close();
            }
        } catch (Throwable t) {
            return Long.MIN_VALUE;
        }
    }
}
