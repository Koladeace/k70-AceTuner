package com.k70ace.tuner;

import android.content.Context;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;

/** Persistencia rotativa del registro para sobrevivir a cierres de HyperOS. */
final class LogFile {
    private static final String NAME = "monitor.log";
    private static final long MAX_BYTES = 384 * 1024L;
    private static File file;
    private static boolean initialized = false;

    private LogFile() {
    }

    static synchronized void init(Context context) {
        if (initialized || context == null) return;
        try {
            file = new File(context.getFilesDir(), NAME);
            initialized = true;
        } catch (Throwable ignored) {
        }
    }

    static synchronized void append(MonitorState.LogEntry e) {
        if (!initialized || file == null || e == null) return;
        try {
            if (file.exists() && file.length() > MAX_BYTES) {
                File old = new File(file.getParentFile(), NAME + ".old");
                if (old.exists()) //noinspection ResultOfMethodCallIgnored
                    old.delete();
                //noinspection ResultOfMethodCallIgnored
                file.renameTo(old);
            }
            String msg = e.message.replace("\r", " ").replace("\n", "\\n").replace("|", "/");
            String line = e.time + "|" + e.level + "|" + e.source + "|" + msg + "\n";
            FileOutputStream out = new FileOutputStream(file, true);
            try {
                out.write(line.getBytes("UTF-8"));
            } finally {
                out.close();
            }
        } catch (Throwable ignored) {
        }
    }

    static synchronized List<MonitorState.LogEntry> loadTail(int max) {
        List<MonitorState.LogEntry> result = new ArrayList<>();
        if (!initialized || file == null || !file.exists()) return result;
        try {
            BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(file), "UTF-8"));
            try {
                String line;
                while ((line = br.readLine()) != null) {
                    String[] parts = line.split("\\|", 4);
                    if (parts.length < 4) continue;
                    try {
                        long t = Long.parseLong(parts[0]);
                        result.add(new MonitorState.LogEntry(t, parts[1], parts[2], parts[3]));
                    } catch (NumberFormatException ignored) {
                    }
                }
            } finally {
                br.close();
            }
        } catch (Throwable ignored) {
        }
        if (result.size() > max) {
            return new ArrayList<>(result.subList(result.size() - max, result.size()));
        }
        return result;
    }

    static synchronized void clear() {
        if (!initialized || file == null) return;
        try {
            if (file.exists()) //noinspection ResultOfMethodCallIgnored
                file.delete();
        } catch (Throwable ignored) {
        }
    }
}
