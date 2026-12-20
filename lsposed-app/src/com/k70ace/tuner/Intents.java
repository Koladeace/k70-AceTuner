package com.k70ace.tuner;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;
import android.widget.Toast;

/** Intents auxiliares: LSPosed, ahorro de bateria HyperOS, portapapeles y compartir. */
final class Intents {
    private Intents() {
    }

    static void openLsposed(Activity activity) {
        try {
            Intent launch = activity.getPackageManager().getLaunchIntentForPackage("org.lsposed.manager");
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                activity.startActivity(launch);
                return;
            }
        } catch (Throwable ignored) {
        }
        try {
            Intent secret = new Intent("android.telephony.action.SECRET_CODE");
            secret.setData(Uri.parse("android_secret_code://5776733"));
            secret.setPackage("android");
            activity.sendBroadcast(secret);
            Toast.makeText(activity,
                    "Solicitud enviada a LSPosed. Si no se abre, usa el boton Accion del modulo en KernelSU.",
                    Toast.LENGTH_LONG).show();
        } catch (Throwable t) {
            Toast.makeText(activity,
                    "No se pudo abrir LSPosed. Usa su gestor o el boton Accion en KernelSU.",
                    Toast.LENGTH_LONG).show();
        }
    }

    static void requestIgnoreBatteryOptimizations(Activity activity) {
        try {
            Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
            i.setData(Uri.parse("package:" + activity.getPackageName()));
            activity.startActivity(i);
            return;
        } catch (Throwable ignored) {
        }
        try {
            activity.startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            return;
        } catch (Throwable ignored) {
        }
        openAppDetails(activity);
    }

    static void openAutostart(Activity activity) {
        try {
            ComponentName cn = new ComponentName("com.miui.securitycenter",
                    "com.miui.permcenter.autostart.AutoStartManagementActivity");
            Intent i = new Intent();
            i.setComponent(cn);
            activity.startActivity(i);
            return;
        } catch (Throwable ignored) {
        }
        try {
            Intent i = new Intent("miui.intent.action.OP_AUTO_START");
            i.addCategory(Intent.CATEGORY_DEFAULT);
            activity.startActivity(i);
            return;
        } catch (Throwable ignored) {
        }
        Toast.makeText(activity,
                "Abre Ajustes > Aplicaciones > K70 Ace Tuner y activa Autostart y Ahorro de bateria sin restricciones.",
                Toast.LENGTH_LONG).show();
        openAppDetails(activity);
    }

    static void openNotificationSettings(Activity activity) {
        try {
            Intent i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
            i.putExtra(Settings.EXTRA_APP_PACKAGE, activity.getPackageName());
            activity.startActivity(i);
        } catch (Throwable t) {
            openAppDetails(activity);
        }
    }

    static void openAppDetails(Activity activity) {
        try {
            Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            i.setData(Uri.parse("package:" + activity.getPackageName()));
            activity.startActivity(i);
        } catch (Throwable t) {
            Toast.makeText(activity, "No se pudieron abrir los ajustes de la app", Toast.LENGTH_SHORT).show();
        }
    }

    static void copyToClipboard(Context ctx, String label, String text) {
        try {
            ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText(label, text));
                Toast.makeText(ctx, "Copiado al portapapeles", Toast.LENGTH_SHORT).show();
            }
        } catch (Throwable t) {
            Toast.makeText(ctx, "No se pudo copiar", Toast.LENGTH_SHORT).show();
        }
    }

    static void shareText(Context ctx, String title, String text) {
        try {
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("text/plain");
            i.putExtra(Intent.EXTRA_SUBJECT, title);
            i.putExtra(Intent.EXTRA_TEXT, text);
            ctx.startActivity(Intent.createChooser(i, "Compartir registro"));
        } catch (Throwable t) {
            Toast.makeText(ctx, "No se pudo compartir", Toast.LENGTH_SHORT).show();
        }
    }
}
