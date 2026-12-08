package com.yorkeskitchen;

import android.app.Activity;
import android.os.Handler;
import android.os.HandlerThread;
import android.view.FrameMetrics;
import android.view.Window;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Counts frames that took too long to draw on each screen (over a tenth of a second, which
 * you feel as a stutter), so the desktop manager's Devices tab can show where the app lags.
 * Only counting happens here; DeviceReport sends the numbers with the phone's check-in.
 */
final class Lag {
    private Lag() {}

    /** A frame slower than this is counted. */
    private static final long SLOW_NANOS = 100_000_000L;
    private static final Map<String, Integer> COUNTS = new LinkedHashMap<>();
    private static final Map<Activity, Window.OnFrameMetricsAvailableListener> LISTENING = new HashMap<>();
    private static Handler handler;

    static synchronized void watch(Activity a) {
        if (LISTENING.containsKey(a)) return;
        if (handler == null) {
            HandlerThread t = new HandlerThread("lag");
            t.start();
            handler = new Handler(t.getLooper());
        }
        String screen = a.getTitle() == null || a.getTitle().length() == 0
                ? a.getClass().getSimpleName() : a.getTitle().toString();
        Window.OnFrameMetricsAvailableListener l = (window, metrics, dropped) -> {
            if (metrics.getMetric(FrameMetrics.TOTAL_DURATION) > SLOW_NANOS) add(screen);
        };
        try {
            a.getWindow().addOnFrameMetricsAvailableListener(l, handler);
            LISTENING.put(a, l);
        } catch (RuntimeException ignored) {
            // not every window allows it; the counts are only a help
        }
    }

    static synchronized void stop(Activity a) {
        Window.OnFrameMetricsAvailableListener l = LISTENING.remove(a);
        if (l == null) return;
        try {
            a.getWindow().removeOnFrameMetricsAvailableListener(l);
        } catch (RuntimeException ignored) {
            // already gone
        }
    }

    private static synchronized void add(String screen) {
        COUNTS.merge(screen, 1, Integer::sum);
    }

    static synchronized Map<String, Integer> counts() {
        return new LinkedHashMap<>(COUNTS);
    }
}
