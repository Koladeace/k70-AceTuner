package com.k70ace.tuner;

import android.app.AppOpsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Process;
import android.os.SystemClock;

import java.util.Locale;

/**
 * Detecta de forma ligera la app en primer plano para pausar el modo frio automatico en juegos.
 * Usa UsageStatsManager si la app tiene acceso de uso (concedido por Root mediante appops);
 * si no, MonitorService puede consultar la actividad resumida con Root cada ~20 s.
 */
final class ForegroundApp {
    private static final long CACHE_MS = 10000L;
    private static final long LOOKBACK_MS = 5L * 60L * 1000L;
    private static final String[] GAME_PREFIXES = new String[] {
            "com.tencent.tmgp.", "com.tencent.ig", "com.pubg.imobile", "com.rekoo.pubgm",
            "com.tencent.lolm", "com.tencent.jkchess", "com.tencent.ff.",
            "com.garena.game.", "com.mojang.minecraftpe", "com.roblox.client",
            "com.epicgames.", "com.supercell.", "com.mihoyo.", "com.hoyoverse.",
            "com.papegames.", "com.kurogame.", "com.kuro.",
            "com.activision.callofduty.", "com.ea.game.", "com.gameloft.android.",
            "com.dts.freefire", "com.riotgames.", "com.innersloth.", "com.rovio.",
            "com.king.", "com.zynga.", "com.playrix.", "com.outfit7.", "com.miniclip.",
            "com.sega.", "com.bandainamcoent.", "com.square_enix.", "com.konami.",
            "com.capcom.", "com.ubisoft.", "com.nintendo.", "com.pokemon.", "com.nianticlabs.",
            "com.yoozoo.", "com.funplus.", "com.lilith.", "com.igg.", "com.plarium.",
            "com.scopely.", "com.machinezone.", "com.tripledot.", "com.voodoo.",
            "com.hypergryph.", "com.netease.g78na", "com.netease.party", "com.netease.dwrg",
            "com.netease.sky", "com.netease.mc", "com.xiaomi.minigame"
    };

    static final class State {
        final String pkg;
        final boolean game;

        State(String pkg, boolean game) {
            this.pkg = pkg == null ? "" : pkg;
            this.game = game;
        }
    }

    private final Context ctx;
    private final UsageStatsManager usm;
    private State cached = new State("", false);
    private long cachedAt = 0L;

    ForegroundApp(Context ctx) {
        this.ctx = ctx.getApplicationContext();
        this.usm = (UsageStatsManager) this.ctx.getSystemService(Context.USAGE_STATS_SERVICE);
    }

    static boolean hasUsageAccess(Context ctx) {
        try {
            AppOpsManager aom = (AppOpsManager) ctx.getSystemService(Context.APP_OPS_SERVICE);
            if (aom == null) return false;
            int mode = aom.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(), ctx.getPackageName());
            if (mode == AppOpsManager.MODE_ALLOWED) return true;
            if (mode == AppOpsManager.MODE_DEFAULT) {
                return ctx.checkSelfPermission(android.Manifest.permission.PACKAGE_USAGE_STATS)
                        == PackageManager.PERMISSION_GRANTED;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    State sample(boolean screenOn) {
        long now = SystemClock.elapsedRealtime();
        if (!screenOn) {
            cachedAt = 0L;
            if (cached.game || !cached.pkg.isEmpty()) cached = new State("", false);
            return cached;
        }
        if (cachedAt != 0L && now - cachedAt < CACHE_MS) return cached;
        cachedAt = now;
        if (!hasUsageAccess(ctx) || usm == null) {
            cached = new State("", false);
            return cached;
        }
        String pkg = "";
        try {
            long end = System.currentTimeMillis();
            UsageEvents events = usm.queryEvents(end - LOOKBACK_MS, end);
            if (events != null) {
                UsageEvents.Event ev = new UsageEvents.Event();
                while (events.hasNextEvent()) {
                    events.getNextEvent(ev);
                    int type = ev.getEventType();
                    if (type == UsageEvents.Event.ACTIVITY_RESUMED
                            || type == UsageEvents.Event.MOVE_TO_FOREGROUND) {
                        String p = ev.getPackageName();
                        if (p != null && !p.isEmpty()) pkg = p;
                    }
                }
            }
        } catch (Throwable ignored) {
            pkg = "";
        }
        cached = new State(pkg, isGamePackage(ctx, pkg));
        return cached;
    }

    static boolean isGamePackage(Context ctx, String pkg) {
        if (ctx == null || pkg == null || pkg.isEmpty()) return false;
        if (pkg.equals(ctx.getPackageName())) return false;
        try {
            ApplicationInfo ai = ctx.getPackageManager().getApplicationInfo(pkg, 0);
            if ((ai.flags & ApplicationInfo.FLAG_IS_GAME) != 0) return true;
            if (ai.category == ApplicationInfo.CATEGORY_GAME) return true;
        } catch (Throwable ignored) {
        }
        String lower = pkg.toLowerCase(Locale.ROOT);
        for (String prefix : GAME_PREFIXES) {
            if (lower.startsWith(prefix)) return true;
        }
        return false;
    }
}
