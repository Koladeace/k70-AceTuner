package com.k70ace.tuner;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.List;
import java.util.Locale;

/**
 * Actualizador del APK via GitHub Releases.
 * No usa AndroidX: el instalador normal se sirve con ApkProvider.
 */
final class UpdateManager {

    static final String UPDATE_GITHUB_REPO = "Koladeace/k70-AceTuner";
    private static final String USER_AGENT = "K70AceTuner";
    private static final int CONNECT_TIMEOUT_MS = 10000;
    private static final int READ_TIMEOUT_MS = 15000;

    static final class ReleaseInfo {
        final String versionName;
        final String tagName;
        final String title;
        final String changelog;
        final String apkDownloadUrl;
        final long apkSizeBytes;

        ReleaseInfo(String versionName, String tagName, String title, String changelog,
                    String apkDownloadUrl, long apkSizeBytes) {
            this.versionName = versionName;
            this.tagName = tagName;
            this.title = title;
            this.changelog = changelog;
            this.apkDownloadUrl = apkDownloadUrl;
            this.apkSizeBytes = apkSizeBytes;
        }
    }

    static final class CheckResult {
        final boolean updateAvailable;
        final String currentVersion;
        final ReleaseInfo release;

        CheckResult(boolean updateAvailable, String currentVersion, ReleaseInfo release) {
            this.updateAvailable = updateAvailable;
            this.currentVersion = currentVersion;
            this.release = release;
        }
    }

    interface ProgressListener {
        void onProgress(int percent);
    }

    private UpdateManager() {
    }

    static String normalizeRepo(String input) {
        if (input == null) return null;
        String cleaned = input.trim();
        if (cleaned.startsWith("https://github.com/")) {
            cleaned = cleaned.substring("https://github.com/".length());
        } else if (cleaned.startsWith("http://github.com/")) {
            cleaned = cleaned.substring("http://github.com/".length());
        } else if (cleaned.startsWith("github.com/")) {
            cleaned = cleaned.substring("github.com/".length());
        }
        while (cleaned.startsWith("/")) cleaned = cleaned.substring(1);
        while (cleaned.endsWith("/")) cleaned = cleaned.substring(0, cleaned.length() - 1);
        String[] parts = cleaned.split("/");
        if (parts.length < 2 || parts[0].trim().isEmpty() || parts[1].trim().isEmpty()) {
            return null;
        }
        return parts[0].trim() + "/" + parts[1].trim();
    }

    static CheckResult checkLatestRelease(Context context, String rawRepo) throws Exception {
        String repo = normalizeRepo(rawRepo);
        if (repo == null) {
            throw new IllegalArgumentException("Formato de repositorio invalido. Usa: usuario/repositorio");
        }

        HttpURLConnection conn = null;
        try {
            URL url = new URL("https://api.github.com/repos/" + repo + "/releases/latest");
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            conn.setRequestProperty("Accept", "application/vnd.github+json");
            conn.setRequestProperty("User-Agent", USER_AGENT);

            int code = conn.getResponseCode();
            if (code == 404) {
                throw new IOException("No se encontro la Release publicada en " + repo
                        + " (HTTP 404). Verifica que el repositorio sea publico.");
            }
            if (code == 403) {
                throw new IOException("GitHub limito las solicitudes (HTTP 403). Intenta mas tarde.");
            }
            if (code < 200 || code > 299) {
                throw new IOException("Error de GitHub (HTTP " + code + ")");
            }

            String body = readAll(conn.getInputStream());
            JSONObject json = new JSONObject(body);
            String tagName = json.optString("tag_name", "").trim();
            String remoteVersion = tagName.replaceFirst("^[vV]", "");
            String title = json.optString("name", tagName);
            if (title == null || title.trim().isEmpty() || "null".equals(title)) {
                title = tagName;
            }
            String changelog = json.optString("body", "");
            if (changelog == null || changelog.trim().isEmpty() || "null".equals(changelog)) {
                changelog = "Sin notas de cambios.";
            }

            String apkUrl = null;
            long apkSize = 0L;
            JSONArray assets = json.optJSONArray("assets");
            if (assets != null) {
                for (int i = 0; i < assets.length(); i++) {
                    JSONObject asset = assets.getJSONObject(i);
                    String name = asset.optString("name", "");
                    if (name.toLowerCase(Locale.US).endsWith(".apk")) {
                        apkUrl = asset.optString("browser_download_url", "");
                        apkSize = asset.optLong("size", 0L);
                        break;
                    }
                }
            }
            if (apkUrl == null || apkUrl.trim().isEmpty()) {
                throw new IOException("La Release " + tagName + " no contiene ningun archivo .apk adjunto");
            }

            String currentVersion = currentVersion(context);
            boolean available = compareVersions(remoteVersion, currentVersion) > 0;
            ReleaseInfo info = new ReleaseInfo(remoteVersion, tagName, title, changelog, apkUrl, apkSize);
            return new CheckResult(available, currentVersion, info);
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    static File downloadApk(Context context, String downloadUrl, ProgressListener listener) throws Exception {
        File dir = new File(context.getCacheDir(), "updates");
        if (!dir.exists() && !dir.mkdirs()) {
            throw new IOException("No se pudo crear la carpeta de descargas");
        }
        File apkFile = new File(dir, "k70tuner-update.apk");
        if (apkFile.exists() && !apkFile.delete()) {
            throw new IOException("No se pudo borrar la descarga anterior");
        }

        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(downloadUrl).openConnection();
            conn.setInstanceFollowRedirects(true);
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(30000);
            conn.setRequestProperty("User-Agent", USER_AGENT);

            int code = conn.getResponseCode();
            if (code < 200 || code > 299) {
                throw new IOException("Error al descargar el APK (HTTP " + code + ")");
            }

            long totalBytes = conn.getContentLengthLong();
            InputStream input = conn.getInputStream();
            FileOutputStream output = new FileOutputStream(apkFile);
            try {
                byte[] buffer = new byte[16384];
                long downloaded = 0L;
                int read;
                int lastPct = -1;
                while ((read = input.read(buffer)) != -1) {
                    output.write(buffer, 0, read);
                    downloaded += read;
                    if (totalBytes > 0) {
                        int pct = (int) Math.min(100L, (downloaded * 100L) / totalBytes);
                        if (pct != lastPct) {
                            lastPct = pct;
                            if (listener != null) listener.onProgress(pct);
                        }
                    }
                }
                output.flush();
            } finally {
                try {
                    output.close();
                } catch (IOException ignored) {
                }
                try {
                    input.close();
                } catch (IOException ignored) {
                }
            }

            if (apkFile.length() <= 0L) {
                throw new IOException("La descarga quedo vacia");
            }
            if (listener != null) listener.onProgress(100);
            return apkFile;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    static void installApkStandard(Context context, File apkFile) {
        Uri uri = ApkProvider.uriFor(apkFile);
        Intent intent = new Intent(Intent.ACTION_VIEW);
        intent.setDataAndType(uri, "application/vnd.android.package-archive");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);

        List<ResolveInfo> resolvers = context.getPackageManager()
                .queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY);
        if (resolvers != null) {
            for (ResolveInfo info : resolvers) {
                if (info.activityInfo != null) {
                    context.grantUriPermission(info.activityInfo.packageName, uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION);
                }
            }
        }
        context.startActivity(intent);
    }

    static void installApkWithRoot(File apkFile) throws Exception {
        String tmpPath = "/data/local/tmp/k70tuner_update.apk";
        String cmd = "cp '" + apkFile.getAbsolutePath() + "' '" + tmpPath + "'"
                + " && chmod 644 '" + tmpPath + "'"
                + " && pm install -r '" + tmpPath + "'; rc=$?"
                + "; pm grant com.k70ace.tuner android.permission.WRITE_SECURE_SETTINGS >/dev/null 2>&1"
                + "; rm -f '" + tmpPath + "'; exit $rc";

        Process process;
        try {
            process = new ProcessBuilder("su", "-c", cmd).redirectErrorStream(true).start();
        } catch (IOException first) {
            process = new ProcessBuilder("/system/bin/su", "-c", cmd).redirectErrorStream(true).start();
        }

        String output = readAll(process.getInputStream()).trim();
        int exitCode = process.waitFor();
        if (exitCode != 0) {
            throw new IOException(output.isEmpty()
                    ? "La instalacion con Root devolvio codigo " + exitCode
                    : output);
        }
    }

    static int compareVersions(String v1, String v2) {
        String[] p1 = versionParts(v1);
        String[] p2 = versionParts(v2);
        int max = Math.max(p1.length, p2.length);
        for (int i = 0; i < max; i++) {
            int a = i < p1.length ? parseIntSafe(p1[i]) : 0;
            int b = i < p2.length ? parseIntSafe(p2[i]) : 0;
            if (a != b) return a < b ? -1 : 1;
        }
        return 0;
    }

    private static String[] versionParts(String value) {
        if (value == null) return new String[0];
        String cleaned = value.trim().replaceFirst("^[^0-9]+", "");
        if (cleaned.isEmpty()) return new String[0];
        return cleaned.split("[^0-9]+");
    }

    private static int parseIntSafe(String value) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static String currentVersion(Context context) {
        try {
            String version = context.getPackageManager()
                    .getPackageInfo(context.getPackageName(), 0).versionName;
            return version == null ? "0" : version;
        } catch (Exception e) {
            return "0";
        }
    }

    private static String readAll(InputStream input) throws IOException {
        if (input == null) return "";
        BufferedReader reader = new BufferedReader(new InputStreamReader(input, "UTF-8"));
        StringBuilder sb = new StringBuilder();
        try {
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append('\n');
            }
        } finally {
            try {
                reader.close();
            } catch (IOException ignored) {
            }
        }
        return sb.toString();
    }
}
