package com.k70ace.tuner;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.TimeUnit;

/** Ejecuta comandos con Root (KernelSU) de forma segura con timeout. */
final class RootShell {
    static final class Result {
        final int code;
        final String output;
        final boolean timedOut;

        Result(int code, String output, boolean timedOut) {
            this.code = code;
            this.output = output == null ? "" : output;
            this.timedOut = timedOut;
        }

        boolean ok() {
            return code == 0 && !timedOut;
        }
    }

    private RootShell() {
    }

    static Result run(String command, int timeoutSec) {
        Process process = null;
        try {
            ProcessBuilder pb = new ProcessBuilder("su", "-c", command);
            pb.redirectErrorStream(true);
            try {
                process = pb.start();
            } catch (IOException first) {
                pb = new ProcessBuilder("/system/bin/su", "-c", command);
                pb.redirectErrorStream(true);
                process = pb.start();
            }
            try {
                process.getOutputStream().close();
            } catch (Throwable ignored) {
            }

            final InputStream in = process.getInputStream();
            final ByteArrayOutputStream buf = new ByteArrayOutputStream();
            Thread reader = new Thread(new Runnable() {
                @Override
                public void run() {
                    byte[] data = new byte[4096];
                    try {
                        int n;
                        while ((n = in.read(data)) > 0) {
                            if (buf.size() < 512 * 1024) buf.write(data, 0, n);
                        }
                    } catch (Throwable ignored) {
                    } finally {
                        try {
                            in.close();
                        } catch (Throwable ignored) {
                        }
                    }
                }
            }, "k70-root-reader");
            reader.setDaemon(true);
            reader.start();

            boolean finished;
            try {
                finished = process.waitFor(Math.max(1, timeoutSec), TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                finished = false;
            }
            if (!finished) {
                try {
                    process.destroyForcibly();
                } catch (Throwable ignored) {
                }
                try {
                    reader.join(800);
                } catch (InterruptedException ignored) {
                }
                return new Result(-1, buf.toString("UTF-8"), true);
            }
            try {
                reader.join(1200);
            } catch (InterruptedException ignored) {
            }
            return new Result(process.exitValue(), buf.toString("UTF-8"), false);
        } catch (Throwable t) {
            if (process != null) {
                try {
                    process.destroyForcibly();
                } catch (Throwable ignored) {
                }
            }
            String msg = t.getMessage();
            return new Result(-1, t.getClass().getSimpleName() + (msg == null ? "" : ": " + msg), false);
        }
    }
}
