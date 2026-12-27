package net.kdt.pojavlaunch.progresskeeper;

import java.io.InterruptedIOException;

/** Stops running downloads. The flag clears itself once no task is left. */
public final class TaskCancel {
    private static volatile boolean sRequested = false;

    public static class CancelledException extends InterruptedIOException {
        CancelledException() {
            super("Cancelled");
        }
    }

    public static void request() {
        if (ProgressKeeper.hasOngoingTasks()) sRequested = true;
    }

    static void reset() {
        sRequested = false;
    }

    public static void check() throws CancelledException {
        if (sRequested) throw new CancelledException();
    }

    public static boolean isCancellation(Throwable e) {
        for (int depth = 0; e != null && depth < 8; depth++, e = e.getCause()) {
            if (e instanceof CancelledException) return true;
        }
        return false;
    }
}
