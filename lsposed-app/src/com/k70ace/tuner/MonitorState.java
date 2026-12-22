package com.k70ace.tuner;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

/** Estado compartido en memoria entre el servicio de monitorizacion y la interfaz. */
final class MonitorState {
    static final int MAX_SAMPLES = 300; // 10 minutos a 2 s
    static final int MAX_LOGS = 700;

    static final String LEVEL_INFO = "I";
    static final String LEVEL_OK = "OK";
    static final String LEVEL_WARN = "W";
    static final String LEVEL_ERROR = "E";
    static final String LEVEL_DEBUG = "D";

    static final String SRC_SYSTEM = "Sistema";
    static final String SRC_NETWORK = "Red";
    static final String SRC_WAKELOCK = "Wakelock";
    static final String SRC_KSU = "KSU";
    static final String SRC_MONITOR = "Monitor";
    static final String SRC_APP = "App";

    static final class Sample {
        long time;
        float batteryPct;
        float batteryTempC;
        float batteryCurrentMa;
        float batteryPowerW;
        float cpuPct;
        float memPct;
        long memUsedMb;
        long memTotalMb;
        float netRxKBps;
        float netTxKBps;
        boolean screenOn;
        boolean charging;
        boolean plugged;
        String netType = "";
        String foregroundPkg = "";
        boolean gameForeground = false;
    }

    static final class LogEntry {
        final long time;
        final String level;
        final String source;
        final String message;

        LogEntry(long time, String level, String source, String message) {
            this.time = time;
            this.level = level == null ? LEVEL_INFO : level;
            this.source = source == null ? SRC_SYSTEM : source;
            this.message = message == null ? "" : message;
        }
    }

    private static final Object LOCK = new Object();
    private static final ArrayDeque<Sample> samples = new ArrayDeque<>();
    private static final ArrayDeque<LogEntry> logs = new ArrayDeque<>();
    private static final CopyOnWriteArrayList<Runnable> listeners = new CopyOnWriteArrayList<>();
    private static final Set<String> hookedPackages = Collections.synchronizedSet(new LinkedHashSet<String>());

    static volatile boolean serviceRunning = false;
    static volatile KsuController.Status ksuStatus = null;
    static volatile String moduleVersion = "";
    static volatile int moduleVersionCode = 0;
    static volatile String moduleUpdateJson = "";
    static volatile long lastSampleAt = 0L;
    static volatile long lastLogAt = 0L;
    static volatile long lastHeartbeatAt = 0L;
    static volatile String lastLogMessage = "";
    static volatile String lsposedStatus = "Sin datos";
    static volatile List<String> lspScopePackages = null;
    static volatile String lspScopeError = "";
    static volatile long lspScopeAt = 0L;

    private MonitorState() {
    }

    static void addSample(Sample s) {
        if (s == null) return;
        synchronized (LOCK) {
            samples.addLast(s);
            while (samples.size() > MAX_SAMPLES) samples.removeFirst();
        }
        lastSampleAt = s.time;
        notifyListeners();
    }

    static Sample latestSample() {
        synchronized (LOCK) {
            return samples.peekLast();
        }
    }

    static List<Sample> sampleSnapshot() {
        synchronized (LOCK) {
            return new ArrayList<>(samples);
        }
    }

    static void addLog(String level, String source, String message) {
        LogEntry e = new LogEntry(System.currentTimeMillis(), level, source, message);
        boolean added;
        synchronized (LOCK) {
            logs.addLast(e);
            while (logs.size() > MAX_LOGS) logs.removeFirst();
            added = true;
        }
        lastLogAt = e.time;
        lastLogMessage = e.message;
        if (added) LogFile.append(e);
        notifyListeners();
    }

    static void seedLogs(List<LogEntry> entries) {
        if (entries == null || entries.isEmpty()) return;
        synchronized (LOCK) {
            for (LogEntry e : entries) {
                logs.addLast(e);
                while (logs.size() > MAX_LOGS) logs.removeFirst();
            }
        }
    }

    static List<LogEntry> logSnapshot() {
        synchronized (LOCK) {
            return new ArrayList<>(logs);
        }
    }

    static void clearLogs() {
        synchronized (LOCK) {
            logs.clear();
        }
        LogFile.clear();
        notifyListeners();
    }

    static long logVersion() {
        synchronized (LOCK) {
            return logs.size() * 1000000007L + (logs.isEmpty() ? 0 : logs.peekLast().time);
        }
    }

    static String logsAsText() {
        List<LogEntry> all = logSnapshot();
        StringBuilder sb = new StringBuilder();
        for (LogEntry e : all) {
            sb.append(formatTime(e.time)).append(' ').append(e.level).append(' ')
                    .append(e.source).append(": ").append(e.message).append('\n');
        }
        return sb.toString();
    }

    static String formatTime(long millis) {
        return new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(new java.util.Date(millis));
    }

    static String formatDateTime(long millis) {
        return new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US).format(new java.util.Date(millis));
    }

    static void registerListener(Runnable r) {
        if (r != null && !listeners.contains(r)) listeners.add(r);
    }

    static void unregisterListener(Runnable r) {
        listeners.remove(r);
    }

    static void notifyListeners() {
        for (Runnable r : listeners) {
            try {
                r.run();
            } catch (Throwable ignored) {
            }
        }
    }

    static void noteHookedPackage(String pkg) {
        if (pkg == null || pkg.isEmpty()) return;
        if (hookedPackages.add(pkg)) {
            lsposedStatus = "Hooks en " + hookedPackages.size() + " app(s)";
        }
    }

    static List<String> hookedPackages() {
        synchronized (hookedPackages) {
            return new ArrayList<>(hookedPackages);
        }
    }

    static int hookedCount() {
        return hookedPackages.size();
    }

    static void resetHookedPackages() {
        hookedPackages.clear();
    }
}
