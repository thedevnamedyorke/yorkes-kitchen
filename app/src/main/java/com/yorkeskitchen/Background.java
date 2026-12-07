package com.yorkeskitchen;

import android.os.Handler;
import android.os.Looper;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Runs slow work (reading photos, working out prices, writing the save file) away from
 * the screen, so scrolling and opening the app stay smooth. One worker thread, so
 * jobs run in the order they were given.
 */
public final class Background {
    private static final ExecutorService WORK = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private Background() {}

    /** Runs {@code work} in the background, then {@code then} back on the screen's thread. */
    public static void run(Runnable work, Runnable then) {
        WORK.execute(() -> {
            try {
                work.run();
            } finally {
                if (then != null) MAIN.post(then);
            }
        });
    }
}
