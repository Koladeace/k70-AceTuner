package com.k70ace.tuner;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;

import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/** Servicio en primer plano que muestrea el sistema y alimenta el registro/graficos en tiempo real. */
public class MonitorService extends Service {
    static final String CHANNEL_ID = "k70_monitor";
    static final int NOTIF_ID = 7001;

    private HandlerThread bgThread;
    private Handler bgHandler;
    private Handler mainHandler;
    private ExecutorService rootExecutor;
    private SystemSampler sampler;
    private volatile boolean active = false;
    private boolean foregroundStarted = false;

    private final AtomicBoolean rootPollBusy = new AtomicBoolean(false);
    private final AtomicBoolean ksuBusy = new AtomicBoolean(false);
    private final AtomicBoolean tickScheduled = new AtomicBoolean(false);
    private final LinkedHashSet<String> seenLsp = new LinkedHashSet<>();
    private final LinkedHashSet<String> seenTuner = new LinkedHashSet<>();
    private boolean firstRootPoll = true;
    private boolean ksuFirstOkLogged = false;
    private boolean ksuErrorLogged = false;
    private String lastKsuError = "";
    private String lastProfile = "";
    private String lastNetType = null;
    private Boolean lastScreen = null;
    private Boolean lastCharging = null;
    private long lastLowBatteryLog = 0L;
    private long lastTempWarnLog = 0L;
    private long lastRootCpuTotal = -1L;
    private long lastRootCpuIdle = -1L;
    private long lastRootPollAt = 0L;
    private long lastKsuPollAt = 0L;
    private long lastHeartbeatSavedAt = 0L;
    private Boolean lastNight = null;
    private boolean nightActiveTick = false;
    private volatile boolean autoColdLatch = false;
    private volatile boolean autoColdInit = false;
    private volatile boolean autoColdPending = false;
    private volatile boolean autoColdPendingTarget = false;
    private volatile long autoColdPendingAt = 0L;
    private volatile long lastAutoColdApplyAt = 0L;
    private volatile boolean rootGameForeground = false;
    private long lastGamePollAt = 0L;
    private Boolean lastGame = null;
    private int slowChargeTicks = 0;
    private long lastSlowChargeWarn = 0L;
    private int pluggedDischargeTicks = 0;
    private long lastPluggedDischargeWarn = 0L;
    private BroadcastReceiver screenReceiver;
    private int tickCount = 0;
    private boolean loopStarted = false;

    static void start(Context context) {
        try {
            Intent i = new Intent(context, MonitorService.class);
            if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(i);
            else context.startService(i);
        } catch (Throwable t) {
            MonitorState.addLog(MonitorState.LEVEL_ERROR, MonitorState.SRC_MONITOR,
                    "No se pudo iniciar el monitor: " + t);
        }
    }

    static void stop(Context context) {
        try {
            context.stopService(new Intent(context, MonitorService.class));
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        LogFile.init(this);
        BatteryHistory.init(this);
        if (MonitorState.logSnapshot().isEmpty()) {
            List<MonitorState.LogEntry> history = LogFile.loadTail(180);
            MonitorState.seedLogs(history);
        }
        mainHandler = new Handler(Looper.getMainLooper());
        bgThread = new HandlerThread("k70-monitor");
        bgThread.start();
        bgHandler = new Handler(bgThread.getLooper());
        rootExecutor = Executors.newSingleThreadExecutor();
        sampler = new SystemSampler(this);
        active = true;
        lastHeartbeatSavedAt = SystemClock.elapsedRealtime();
        createChannel();
        registerScreenReceiver();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        ensureNotification();
        boolean already = MonitorState.serviceRunning;
        MonitorState.serviceRunning = true;
        if (!already) {
            long now = System.currentTimeMillis();
            long lastSeen = ConfigStore.prefs(this).getLong(ConfigStore.KEY_MONITOR_LAST_SEEN, 0L);
            if (lastSeen > 0 && now - lastSeen > 15000L && now - lastSeen < 24L * 3600L * 1000L) {
                MonitorState.addLog(MonitorState.LEVEL_WARN, MonitorState.SRC_MONITOR,
                        "Monitor reiniciado tras cierre del proceso (HyperOS / ahorro de bateria)");
            } else if (lastSeen == 0L) {
                MonitorState.addLog(MonitorState.LEVEL_INFO, MonitorState.SRC_MONITOR,
                        "Monitor en tiempo real iniciado");
            } else {
                MonitorState.addLog(MonitorState.LEVEL_INFO, MonitorState.SRC_MONITOR,
                        "Monitor en tiempo real activo");
            }
            ConfigStore.prefs(this).edit().putLong(ConfigStore.KEY_MONITOR_LAST_SEEN, now).apply();
            startLoop();
            if (ConfigStore.isAutoColdEnabled(this) && !ForegroundApp.hasUsageAccess(this)) {
                rootExecutor.execute(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            KsuController.grantUsageStats(getApplicationContext());
                            if (ForegroundApp.hasUsageAccess(getApplicationContext())) {
                                MonitorState.addLog(MonitorState.LEVEL_OK, MonitorState.SRC_MONITOR,
                                        "Acceso de uso concedido para detectar juegos en primer plano");
                            }
                        } catch (Throwable ignored) {
                        }
                    }
                });
            }
        }
        return START_STICKY;
    }

    private void startLoop() {
        if (loopStarted) return;
        loopStarted = true;
        bgHandler.removeCallbacks(tickRunnable);
        tickScheduled.set(false);
        scheduleTick(0L);
    }

    private void scheduleTick(long delayMs) {
        if (!active || bgHandler == null) return;
        if (!tickScheduled.compareAndSet(false, true)) return;
        bgHandler.postDelayed(tickRunnable, Math.max(0L, delayMs));
    }

    /** Intervalo de muestreo: 2 s con pantalla encendida; 15 s apagada; 30 s en modo noche. */
    private long nextTickDelayMs() {
        if (!ConfigStore.isMonitorSaverEnabled(this)) return 2000L;
        MonitorState.Sample s = MonitorState.latestSample();
        if (s == null || s.screenOn) return 2000L;
        return nightActiveTick ? 30000L : 15000L;
    }

    private final Runnable tickRunnable = new Runnable() {
        @Override
        public void run() {
            tickScheduled.set(false);
            if (!active) return;
            try {
                doTick();
            } catch (Throwable t) {
                MonitorState.addLog(MonitorState.LEVEL_ERROR, MonitorState.SRC_MONITOR,
                        "Error en el monitor: " + t);
            }
            if (active) scheduleTick(nextTickDelayMs());
        }
    };

    private void doTick() {
        tickCount++;
        long now = SystemClock.elapsedRealtime();
        boolean saver = ConfigStore.isMonitorSaverEnabled(this);
        MonitorState.Sample s = sampler.sample();
        boolean screenOn = s.screenOn;
        MonitorState.addSample(s);
        boolean nightMode = ConfigStore.isNightModeEnabled(this) && LearningEngine.isNightHour(this, s.time);
        boolean night = saver && nightMode;
        if (lastNight == null || lastNight != night) {
            lastNight = night;
            MonitorState.addLog(MonitorState.LEVEL_INFO, MonitorState.SRC_MONITOR,
                    night ? "Modo noche del monitor activo (30 s / Root 2 min con pantalla apagada)"
                            : (nightMode ? "Modo noche disponible (requiere ahorro con pantalla apagada)" : "Modo noche del monitor inactivo"));
        }
        nightActiveTick = night;
        LearningEngine.record(this, s);
        detectChanges(s);
        evaluateAutoCold(s);

        if (tickCount % 2 == 0 || tickCount == 1) {
            updateNotification(s);
        }
        long heartbeatInterval = saver && !screenOn
                ? (night ? 10L : 5L) * 60L * 1000L : 60L * 1000L;
        if (now - lastHeartbeatSavedAt >= heartbeatInterval) {
            saveHeartbeat();
            lastHeartbeatSavedAt = now;
            MonitorState.lastHeartbeatAt = System.currentTimeMillis();
            MonitorState.addLog(MonitorState.LEVEL_INFO, MonitorState.SRC_MONITOR, heartbeatText(s));
        }
        long rootInterval = !saver ? 6000L : (screenOn ? 8000L : (night ? 120000L : 60000L));
        if ((lastRootPollAt == 0L || now - lastRootPollAt >= rootInterval)
                && rootPollBusy.compareAndSet(false, true)) {
            lastRootPollAt = now;
            rootExecutor.execute(new Runnable() {
                @Override
                public void run() {
                    try {
                        pollRoot();
                    } catch (Throwable ignored) {
                    } finally {
                        rootPollBusy.set(false);
                    }
                }
            });
        }
        long ksuInterval = !saver ? 20000L : (screenOn ? 30000L : (night ? 600000L : 300000L));
        if ((lastKsuPollAt == 0L || now - lastKsuPollAt >= ksuInterval)
                && ksuBusy.compareAndSet(false, true)) {
            lastKsuPollAt = now;
            rootExecutor.execute(new Runnable() {
                @Override
                public void run() {
                    try {
                        refreshKsu();
                    } catch (Throwable ignored) {
                    } finally {
                        ksuBusy.set(false);
                    }
                }
            });
        }
    }

    private void detectChanges(MonitorState.Sample s) {
        if (lastScreen == null) {
            lastScreen = s.screenOn;
            MonitorState.addLog(MonitorState.LEVEL_INFO, MonitorState.SRC_SYSTEM,
                    "Pantalla " + (s.screenOn ? "encendida" : "apagada") + " al iniciar monitor");
        } else if (lastScreen != s.screenOn) {
            lastScreen = s.screenOn;
            MonitorState.addLog(MonitorState.LEVEL_INFO, MonitorState.SRC_SYSTEM,
                    "Pantalla " + (s.screenOn ? "encendida" : "apagada"));
        }

        if (lastNetType == null) {
            lastNetType = s.netType;
            MonitorState.addLog(MonitorState.LEVEL_INFO, MonitorState.SRC_NETWORK, "Red activa: " + s.netType);
        } else if (!lastNetType.equals(s.netType)) {
            MonitorState.addLog(MonitorState.LEVEL_INFO, MonitorState.SRC_NETWORK,
                    "Red: " + lastNetType + " -> " + s.netType);
            lastNetType = s.netType;
        }

        if (lastCharging == null) {
            lastCharging = s.charging;
        } else if (lastCharging != s.charging) {
            lastCharging = s.charging;
            MonitorState.addLog(MonitorState.LEVEL_INFO, MonitorState.SRC_SYSTEM,
                    s.charging ? "Cargador conectado (" + Math.round(s.batteryPct) + "%)"
                            : "Cargador desconectado (" + Math.round(s.batteryPct) + "%)");
        }

        long now = System.currentTimeMillis();
        if (!s.charging && s.batteryPct <= 15f && now - lastLowBatteryLog > 10L * 60L * 1000L) {
            lastLowBatteryLog = now;
            MonitorState.addLog(MonitorState.LEVEL_WARN, MonitorState.SRC_SYSTEM,
                    "Bateria baja: " + Math.round(s.batteryPct) + "%");
        }
        if (s.batteryTempC >= 42f && now - lastTempWarnLog > 5L * 60L * 1000L) {
            lastTempWarnLog = now;
            MonitorState.addLog(MonitorState.LEVEL_WARN, MonitorState.SRC_SYSTEM,
                    String.format(Locale.US, "Temperatura alta de bateria: %.1f C", s.batteryTempC));
        }
        if (s.charging && s.plugged) {
            float ma = Math.abs(s.batteryCurrentMa);
            if (ma >= 50f && ma < 400f && s.batteryPct < 92f) {
                slowChargeTicks++;
                if (slowChargeTicks >= 3 && now - lastSlowChargeWarn > 30L * 60L * 1000L) {
                    lastSlowChargeWarn = now;
                    MonitorState.addLog(MonitorState.LEVEL_WARN, MonitorState.SRC_SYSTEM,
                            String.format(Locale.US, "Carga lenta detectada (~%.0f mA): revisa cable o cargador", ma));
                }
            } else {
                slowChargeTicks = 0;
            }
        } else {
            slowChargeTicks = 0;
        }
        boolean gameNow = s.screenOn && (s.gameForeground || rootGameForeground);
        if (lastGame == null) {
            lastGame = gameNow;
        } else if (lastGame != gameNow) {
            lastGame = gameNow;
            if (ConfigStore.isAutoColdEnabled(this)) {
                String pkg = s.foregroundPkg == null ? "" : s.foregroundPkg;
                MonitorState.addLog(MonitorState.LEVEL_INFO, MonitorState.SRC_SYSTEM,
                        gameNow ? "Juego en primer plano" + (pkg.isEmpty() ? "" : ": " + pkg)
                                + " (modo frio automatico en pausa)"
                                : "Juego en segundo plano (modo frio automatico reanudado)");
            }
        }

        if (s.plugged && !s.charging && s.batteryPct < 99f) {
            pluggedDischargeTicks++;
            if (pluggedDischargeTicks >= 5 && now - lastPluggedDischargeWarn > 30L * 60L * 1000L) {
                lastPluggedDischargeWarn = now;
                MonitorState.addLog(MonitorState.LEVEL_WARN, MonitorState.SRC_SYSTEM,
                        "Conectado a corriente pero descargando: revisa cargador, cable o contacto");
            }
        } else {
            pluggedDischargeTicks = 0;
        }
    }

    /** Modo frio automatico conservador con histeresis; solo ejecuta Root en transiciones. */
    private void evaluateAutoCold(MonitorState.Sample s) {
        long now = SystemClock.elapsedRealtime();
        KsuController.Status st = MonitorState.ksuStatus;
        boolean devReady = st != null && st.ok;
        boolean devAuto = devReady && st.coldAuto;
        if (autoColdPending) {
            if ((devReady && devAuto == autoColdPendingTarget) || now - autoColdPendingAt > 45000L) {
                autoColdPending = false;
            }
        }
        if (devReady) {
            if (!autoColdInit) {
                autoColdLatch = devAuto;
                autoColdInit = true;
            } else if (!autoColdPending && devAuto != autoColdLatch) {
                autoColdLatch = devAuto;
            }
        }
        boolean enabled = ConfigStore.isAutoColdEnabled(this);
        if (!enabled) {
            rootGameForeground = false;
            if (autoColdLatch && !autoColdPending
                    && (lastAutoColdApplyAt == 0L || now - lastAutoColdApplyAt >= 60000L)) {
                autoColdLatch = false;
                scheduleAutoCold(false, "desactivado en Ajustes", now);
            }
            return;
        }
        if (autoColdPending) return;
        boolean night = ConfigStore.isNightModeEnabled(this) && LearningEngine.isNightHour(this, s.time);
        boolean game = s.screenOn && (s.gameForeground || rootGameForeground);
        boolean wantOn = false;
        String reason = "";
        if (autoColdLatch) {
            if (s.charging) {
                wantOn = false;
                reason = "cargando";
            } else if (game) {
                wantOn = false;
                reason = "juego en primer plano";
            } else if (s.batteryTempC >= 39.5f) {
                wantOn = true;
                reason = "temperatura";
            } else if (s.batteryPct <= 33f && !s.plugged) {
                wantOn = true;
                reason = "bateria baja";
            } else if (night && !s.screenOn) {
                wantOn = true;
                reason = "franja nocturna";
            } else {
                wantOn = false;
                reason = s.screenOn ? "pantalla encendida" : "condiciones normales";
            }
        } else {
            if (!s.charging && !game) {
                if (s.batteryTempC >= 42f) {
                    wantOn = true;
                    reason = "temperatura";
                } else if (s.batteryPct < 30f && !s.plugged) {
                    wantOn = true;
                    reason = "bateria baja";
                } else if (night && !s.screenOn) {
                    wantOn = true;
                    reason = "franja nocturna";
                }
            }
        }
        if (wantOn != autoColdLatch) {
            if (wantOn && lastAutoColdApplyAt != 0L && now - lastAutoColdApplyAt < 90000L) return;
            autoColdLatch = wantOn;
            scheduleAutoCold(wantOn, reason, now);
        }
    }

    private void scheduleAutoCold(final boolean on, String reason, long now) {
        lastAutoColdApplyAt = now;
        autoColdPending = true;
        autoColdPendingTarget = on;
        autoColdPendingAt = now;
        MonitorState.addLog(MonitorState.LEVEL_INFO, MonitorState.SRC_MONITOR,
                "Modo frio automatico " + (on ? "ON" : "OFF") + ": " + reason);
        lastKsuPollAt = 0L;
        if (rootExecutor == null || rootExecutor.isShutdown()) return;
        rootExecutor.execute(new Runnable() {
            @Override
            public void run() {
                RootShell.Result r = KsuController.applyColdAuto(on);
                if (r.timedOut || (r.code != 0 && !r.output.contains("Modo frio"))) {
                    autoColdPending = false;
                    lastAutoColdApplyAt = 0L;
                    MonitorState.addLog(MonitorState.LEVEL_ERROR, MonitorState.SRC_MONITOR,
                            "Modo frio automatico fallo: " + (r.timedOut ? "tiempo agotado" : firstOutputLine(r.output)));
                }
            }
        });
    }

    private static String firstOutputLine(String text) {
        if (text == null) return "sin respuesta";
        for (String line : text.split("\n")) {
            String t = line.trim();
            if (!t.isEmpty()) return t.length() > 140 ? t.substring(0, 140) : t;
        }
        return "sin respuesta";
    }

    private String heartbeatText(MonitorState.Sample s) {
        StringBuilder sb = new StringBuilder();
        sb.append("Latido: bateria ").append(Math.round(s.batteryPct)).append('%');
        sb.append(" · ").append(String.format(Locale.US, "%.1f C", s.batteryTempC));
        sb.append(" · CPU ").append(s.cpuPct >= 0 ? Math.round(s.cpuPct) + "%" : "--");
        sb.append(" · RAM ").append(Math.round(s.memPct)).append('%');
        sb.append(" · red ↓").append(formatRate(s.netRxKBps)).append(" ↑").append(formatRate(s.netTxKBps));
        if (MonitorState.ksuStatus != null && MonitorState.ksuStatus.ok) {
            sb.append(" · perfil ").append(MonitorState.ksuStatus.profile);
        }
        return sb.toString();
    }

    private static String formatRate(float kb) {
        if (kb >= 1024f) return String.format(Locale.US, "%.1f MB/s", kb / 1024f);
        return String.format(Locale.US, "%.0f KB/s", kb);
    }

    private void pollRoot() {
        MonitorState.Sample latest = MonitorState.latestSample();
        boolean needFg = false;
        if (ConfigStore.isAutoColdEnabled(this) && latest != null && latest.screenOn
                && !ForegroundApp.hasUsageAccess(this)) {
            long now = SystemClock.elapsedRealtime();
            if (lastGamePollAt == 0L || now - lastGamePollAt >= 20000L) {
                lastGamePollAt = now;
                needFg = true;
            }
        }
        KsuController.RootInfo info = KsuController.pollRootInfo(needFg);
        if (needFg) {
            if (info.ok && info.hasForeground) {
                rootGameForeground = ForegroundApp.isGamePackage(this, info.foregroundPkg);
            } else if (info.ok) {
                rootGameForeground = false;
            }
        }
        updateCpuFromRoot(info);
        if (!info.ok) {
            return;
        }
        if (info.moduleProp != null && !info.moduleProp.isEmpty()) {
            applyModuleProp(info.moduleProp);
        }
        for (String line : info.lspLines) {
            boolean fresh = remember(seenLsp, line);
            if (firstRootPoll) {
                noteHookPackage(line);
            } else if (fresh) {
                handleLspLine(line);
            }
        }
        for (String line : info.tunerLines) {
            boolean fresh = remember(seenTuner, line);
            if (!firstRootPoll && fresh) {
                String msg = line;
                String[] parts = line.split(" ", 3);
                if (parts.length == 3 && parts[0].length() == 10 && parts[0].charAt(4) == '-') msg = parts[2];
                MonitorState.addLog(MonitorState.LEVEL_INFO, MonitorState.SRC_KSU, msg);
            }
        }
        firstRootPoll = false;
    }

    /** Calcula el uso de CPU con /proc/stat leido por Root (Android 17 bloquea /proc a apps). */
    private void updateCpuFromRoot(KsuController.RootInfo info) {
        if (info == null) return;
        if (info.hasCpuTimes && info.cpuTotal > 0L) {
            if (lastRootCpuTotal >= 0L && info.cpuTotal > lastRootCpuTotal) {
                long dt = info.cpuTotal - lastRootCpuTotal;
                long di = Math.max(0L, info.cpuIdle - lastRootCpuIdle);
                float usage = 100f * (1f - (float) di / (float) dt);
                if (usage < 0f) usage = 0f;
                if (usage > 100f) usage = 100f;
                SystemSampler.updateRootCpu(usage);
            } else if (SystemSampler.rootCpu() < 0f && info.load1 >= 0f) {
                int cores = Math.max(1, Runtime.getRuntime().availableProcessors());
                SystemSampler.updateRootCpu(Math.min(100f, info.load1 * 100f / cores));
            }
            lastRootCpuTotal = info.cpuTotal;
            lastRootCpuIdle = info.cpuIdle;
        } else if (info.load1 >= 0f) {
            int cores = Math.max(1, Runtime.getRuntime().availableProcessors());
            SystemSampler.updateRootCpu(Math.min(100f, info.load1 * 100f / cores));
        }
    }

    private static boolean remember(LinkedHashSet<String> set, String line) {
        if (set.contains(line)) return false;
        set.add(line);
        if (set.size() > 400) {
            Iterator<String> it = set.iterator();
            if (it.hasNext()) {
                it.next();
                it.remove();
            }
        }
        return true;
    }

    private void applyModuleProp(String prop) {
        String version = "";
        int code = 0;
        String updateJson = "";
        for (String line : prop.split("\n")) {
            String s = line.trim();
            if (s.startsWith("version=")) version = s.substring(8).trim();
            else if (s.startsWith("versionCode=")) {
                try {
                    code = Integer.parseInt(s.substring(12).trim());
                } catch (NumberFormatException ignored) {
                }
            } else if (s.startsWith("updateJson=")) updateJson = s.substring(11).trim();
        }
        if (!version.isEmpty() && !version.equals(MonitorState.moduleVersion)) {
            boolean had = !MonitorState.moduleVersion.isEmpty();
            MonitorState.moduleVersion = version;
            MonitorState.moduleVersionCode = code;
            if (had) {
                MonitorState.addLog(MonitorState.LEVEL_OK, MonitorState.SRC_KSU,
                        "Modulo KernelSU actualizado a v" + version + " (" + code + ")");
            }
        }
        if (code != 0) MonitorState.moduleVersionCode = code;
        if (updateJson != null) MonitorState.moduleUpdateJson = updateJson;
    }

    private void noteHookPackage(String line) {
        String pkg = parseHookPackage(line);
        if (pkg != null && !pkg.isEmpty()) {
            MonitorState.noteHookedPackage(pkg);
        }
    }

    private static String parseHookPackage(String line) {
        int idx = line.indexOf("hooks instalados en ");
        if (idx < 0) return null;
        String rest = line.substring(idx + "hooks instalados en ".length()).trim();
        int sp = rest.indexOf(' ');
        String pkg = sp > 0 ? rest.substring(0, sp) : rest;
        pkg = pkg.replace("(", "").trim();
        return pkg;
    }

    private void handleLspLine(String line) {
        String msg = line;
        int idx = line.lastIndexOf("K70Tuner:");
        if (idx >= 0) {
            msg = line.substring(idx + "K70Tuner:".length()).trim();
        } else {
            idx = line.lastIndexOf("K70Tuner");
            if (idx >= 0) msg = line.substring(idx + "K70Tuner".length()).trim();
        }
        if (msg.startsWith(":")) msg = msg.substring(1).trim();
        String level = MonitorState.LEVEL_INFO;
        String lower = msg.toLowerCase(Locale.ROOT);
        if (lower.contains("hooks instalados en ")) {
            level = MonitorState.LEVEL_OK;
            noteHookPackage(msg);
        } else if (lower.contains("error") || lower.contains("fallo") || lower.contains("no se pudo")) {
            level = MonitorState.LEVEL_ERROR;
        } else if (lower.contains("no se encontro")) {
            level = MonitorState.LEVEL_WARN;
        } else if (lower.contains("auxiliar omitido")) {
            level = MonitorState.LEVEL_DEBUG;
        }
        MonitorState.addLog(level, MonitorState.SRC_WAKELOCK, msg);
    }

    private void refreshKsu() {
        KsuController.Status st = KsuController.fetchStatus();
        MonitorState.ksuStatus = st;
        if (st.ok) {
            BatteryHistory.record(this, st);
            ksuErrorLogged = false;
            lastKsuError = "";
            applyModuleProp(st.moduleVersion.isEmpty() ? "" : "version=" + st.moduleVersion
                    + "\nversionCode=" + st.moduleVersionCode + "\nupdateJson=" + st.updateJson);
            if (!ksuFirstOkLogged) {
                ksuFirstOkLogged = true;
                MonitorState.addLog(MonitorState.LEVEL_OK, MonitorState.SRC_KSU,
                        "Modulo KernelSU activo: perfil " + st.profile
                                + (st.moduleVersion.isEmpty() ? "" : " · v" + st.moduleVersion));
            }
            if (!lastProfile.isEmpty() && !lastProfile.equals(st.profile)) {
                MonitorState.addLog(MonitorState.LEVEL_INFO, MonitorState.SRC_KSU,
                        "Perfil KernelSU: " + lastProfile + " -> " + st.profile);
            }
            lastProfile = st.profile;
        } else {
            String err = st.error == null ? "sin respuesta" : st.error;
            if (!ksuFirstOkLogged || !err.equals(lastKsuError)) {
                ksuErrorLogged = true;
                lastKsuError = err;
                MonitorState.addLog(MonitorState.LEVEL_WARN, MonitorState.SRC_KSU,
                        "Sin estado KernelSU: " + err);
            }
        }
    }

    private void saveHeartbeat() {
        ConfigStore.prefs(this).edit()
                .putLong(ConfigStore.KEY_MONITOR_LAST_SEEN, System.currentTimeMillis()).apply();
    }

    private void registerScreenReceiver() {
        try {
            screenReceiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    if (!active) return;
                    bgHandler.removeCallbacks(tickRunnable);
                    tickScheduled.set(false);
                    scheduleTick(0L);
                }
            };
            IntentFilter filter = new IntentFilter();
            filter.addAction(Intent.ACTION_SCREEN_ON);
            filter.addAction(Intent.ACTION_SCREEN_OFF);
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(screenReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
            } else {
                registerReceiver(screenReceiver, filter);
            }
        } catch (Throwable ignored) {
        }
    }

    private void unregisterScreenReceiver() {
        if (screenReceiver == null) return;
        try {
            unregisterReceiver(screenReceiver);
        } catch (Throwable ignored) {
        }
        screenReceiver = null;
    }

    private void createChannel() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm == null) return;
        NotificationChannel ch = new NotificationChannel(CHANNEL_ID, "Monitor en tiempo real",
                NotificationManager.IMPORTANCE_LOW);
        ch.setDescription("Muestreo de bateria, CPU, RAM, red, wakelocks y modulo KernelSU");
        ch.setShowBadge(false);
        ch.setSound(null, null);
        ch.enableVibration(false);
        nm.createNotificationChannel(ch);
    }

    private void ensureNotification() {
        if (foregroundStarted) return;
        try {
            Notification n = buildNotification(MonitorState.latestSample());
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            } else {
                startForeground(NOTIF_ID, n);
            }
            foregroundStarted = true;
        } catch (Throwable t) {
            MonitorState.addLog(MonitorState.LEVEL_ERROR, MonitorState.SRC_MONITOR,
                    "No se pudo mostrar la notificacion del monitor: " + t);
        }
    }

    private void updateNotification(MonitorState.Sample s) {
        if (!foregroundStarted) return;
        try {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) nm.notify(NOTIF_ID, buildNotification(s));
        } catch (Throwable ignored) {
        }
    }

    private Notification buildNotification(MonitorState.Sample s) {
        String text = "Iniciando muestreo...";
        if (s != null) {
            StringBuilder sb = new StringBuilder();
            sb.append("Bat ").append(Math.round(s.batteryPct)).append("% · ")
                    .append(String.format(Locale.US, "%.1f C", s.batteryTempC));
            sb.append(" · CPU ").append(s.cpuPct >= 0 ? Math.round(s.cpuPct) + "%" : "--");
            sb.append(" · RAM ").append(Math.round(s.memPct)).append("%");
            sb.append(" · ").append(s.netType);
            KsuController.Status st = MonitorState.ksuStatus;
            if (st != null && st.ok) sb.append(" · ").append(st.profile);
            text = sb.toString();
        }
        Intent open = new Intent(this, MainActivity.class);
        open.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int piFlags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) piFlags |= PendingIntent.FLAG_IMMUTABLE;
        PendingIntent pi = PendingIntent.getActivity(this, 0, open, piFlags);
        Notification.Builder b = new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_monitor)
                .setContentTitle("K70 Ace Tuner · monitoreando")
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text
                        + "\nAbre la app para ver graficos y registro en tiempo real."))
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setContentIntent(pi)
                .setCategory(Notification.CATEGORY_SERVICE)
                .setColor(0xFF10B981);
        return b.build();
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        saveHeartbeat();
        MonitorState.addLog(MonitorState.LEVEL_INFO, MonitorState.SRC_MONITOR,
                "App retirada de recientes; el monitor continua en segundo plano");
        super.onTaskRemoved(rootIntent);
    }

    @Override
    public void onDestroy() {
        active = false;
        try {
            LearningEngine.save(this);
        } catch (Throwable ignored) {
        }
        boolean enabled = ConfigStore.isMonitorEnabled(this);
        if (enabled) {
            saveHeartbeat();
            MonitorState.addLog(MonitorState.LEVEL_INFO, MonitorState.SRC_MONITOR,
                    "Servicio destruido por el sistema; START_STICKY intentara reiniciarlo");
        } else {
            ConfigStore.prefs(this).edit().putLong(ConfigStore.KEY_MONITOR_LAST_SEEN, 0L).apply();
            MonitorState.addLog(MonitorState.LEVEL_INFO, MonitorState.SRC_MONITOR,
                    "Monitor detenido por el usuario");
        }
        MonitorState.serviceRunning = false;
        MonitorState.notifyListeners();
        unregisterScreenReceiver();
        tickScheduled.set(false);
        if (bgHandler != null) bgHandler.removeCallbacksAndMessages(null);
        if (rootExecutor != null) rootExecutor.shutdownNow();
        if (bgThread != null) bgThread.quitSafely();
        if (foregroundStarted) {
            try {
                stopForeground(STOP_FOREGROUND_REMOVE);
            } catch (Throwable ignored) {
            }
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
