package com.yorkeskitchen;

import android.os.Handler;
import android.os.Looper;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Runs slow work away from the screen, so scrolling and opening the app stay smooth.
 *
 * {@link #run} is one worker thread, so jobs run in the order they were given: for writing
 * (the save file must be written in order). {@link #quick} is a separate pair of threads for
 * reading and working things out (pictures, prices, counts), so a queue of saves never
 * holds up the pictures on the Recipes tab.
 */
public final class Background {
    private static final ExecutorService WORK = Executors.newSingleThreadExecutor();
    private static final ExecutorService QUICK = Executors.newFixedThreadPool(2);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private Background() {}

    /** Runs {@code work} in the background, then {@code then} back on the screen's thread. */
    public static void run(Runnable work, Runnable then) {
        execute(WORK, work, then);
    }

    /** Like {@link #run}, but for reading or working something out: doesn't wait behind saves. */
    public static void quick(Runnable work, Runnable then) {
        execute(QUICK, work, then);
    }

    private static void execute(ExecutorService on, Runnable work, Runnable then) {
        on.execute(() -> {
            try {
                work.run();
            } finally {
                if (then != null) MAIN.post(then);
            }
        });
    }
}
