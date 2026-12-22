package com.k70ace.tuner;

import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Gestion del alcance (scope) de LSPosed para com.k70ace.tuner usando Root y una pequena
 * herramienta SQLite (assets/lsp_scope.dex) via app_process. LSPosed mantiene el alcance en
 * cache: los cambios se guardan en su DB y se aplican tras reiniciar el sistema.
 */
final class LspScope {
    private static final String DB = "/data/adb/lspd/config/modules_config.db";
    private static final String TOOL = "/data/local/tmp/k70_lsp_scope.dex";
    private static final String BACKUP = "/data/local/tmp/k70_lsp_scope_backup.db";
    private static final Pattern PKG = Pattern.compile("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+");

    static final class Result {
        boolean ok = false;
        String error = "";
        final List<String> packages = new ArrayList<>();
    }

    private LspScope() {
    }

    static Result list(Context ctx) {
        return run(ctx, "list", null);
    }

    static Result add(Context ctx, String pkg) {
        if (!validPkg(pkg)) {
            Result r = new Result();
            r.error = "Paquete invalido";
            return r;
        }
        return run(ctx, "add", pkg);
    }

    static Result remove(Context ctx, String pkg) {
        if (!validPkg(pkg)) {
            Result r = new Result();
            r.error = "Paquete invalido";
            return r;
        }
        return run(ctx, "remove", pkg);
    }

    static boolean validPkg(String pkg) {
        return pkg != null && pkg.length() <= 160 && PKG.matcher(pkg).matches();
    }

    private static Result run(Context ctx, String op, String pkg) {
        Result res = new Result();
        if (ctx == null) {
            res.error = "Sin contexto";
            return res;
        }
        try {
            File local = new File(ctx.getFilesDir(), "lsp_scope.dex");
            if (!local.exists() || local.length() == 0) {
                InputStream in = ctx.getAssets().open("lsp_scope.dex");
                FileOutputStream out = new FileOutputStream(local, false);
                try {
                    byte[] buf = new byte[4096];
                    int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                } finally {
                    try {
                        out.close();
                    } catch (Throwable ignored) {
                    }
                    try {
                        in.close();
                    } catch (Throwable ignored) {
                    }
                }
            }
            StringBuilder cmd = new StringBuilder();
            cmd.append("cp -f '").append(local.getAbsolutePath()).append("' '").append(TOOL).append("' 2>/dev/null; ");
            if (!"list".equals(op)) {
                cmd.append("cp -f '").append(DB).append("' '").append(BACKUP).append("' 2>/dev/null; ");
                if ("add".equals(op)) {
                    cmd.append("if ! pm path '").append(pkg).append("' >/dev/null 2>&1; then ")
                            .append("echo 'error=La app no esta instalada'; exit 0; fi; ");
                }
            }
            cmd.append("CLASSPATH='").append(TOOL).append("' app_process /system/bin LspScopeTool '")
                    .append(DB).append("' ").append(op);
            if (pkg != null) cmd.append(" '").append(pkg).append("'");
            cmd.append(" 2>&1");
            RootShell.Result r = RootShell.run(cmd.toString(), 25);
            if (r.timedOut) {
                res.error = "Tiempo de espera agotado";
                return res;
            }
            boolean okFlag = false;
            String err = "";
            for (String line : r.output.split("\n")) {
                String s = line.trim();
                if (s.startsWith("scope ")) {
                    String p = s.substring(6).trim();
                    if (!p.isEmpty()) res.packages.add(p);
                } else if (s.startsWith("error=")) {
                    err = s.substring(6).trim();
                } else if (s.equals("ok=1")) {
                    okFlag = true;
                }
            }
            if (!err.isEmpty()) {
                res.error = err;
                return res;
            }
            if (!okFlag) {
                String first = firstLine(r.output);
                res.error = first.isEmpty() ? ("sin respuesta de LSPosed (codigo " + r.code + ")") : first;
                return res;
            }
            res.ok = true;
            return res;
        } catch (Throwable t) {
            String msg = t.getMessage();
            res.error = t.getClass().getSimpleName() + (msg == null ? "" : ": " + msg);
            return res;
        }
    }

    private static String firstLine(String text) {
        if (text == null) return "";
        for (String line : text.split("\n")) {
            String s = line.trim();
            if (!s.isEmpty()) return s.length() > 140 ? s.substring(0, 140) : s;
        }
        return "";
    }
}
