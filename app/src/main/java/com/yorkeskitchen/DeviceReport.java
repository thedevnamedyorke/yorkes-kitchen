package com.yorkeskitchen;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.util.Log;

import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.google.firebase.firestore.FieldValue;
import com.yorkeskitchen.core.Devices;
import com.yorkeskitchen.core.Ids;
import com.yorkeskitchen.core.Json;
import com.yorkeskitchen.core.KitchenData;

import java.io.File;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.HashMap;
import java.util.Map;

/**
 * This phone's check-in for the desktop manager (see core Devices): what phone it is,
 * the app version, whether notifications and the camera are allowed, storage, recent
 * errors in full, and its own settings. Sent when the app opens (at most every few
 * minutes) and straight away when something goes wrong.
 *
 * It also picks up settings the manager has sent for this phone (name, theme,
 * hands-free, reminders, clearing its error list) and applies them.
 */
public final class DeviceReport {
    private DeviceReport() {}

    private static final String TAG = "DeviceReport";
    private static final String PREFS = "device";
    private static final long EVERY_MS = 5 * 60 * 1000;
    private static boolean crashHandlerSet;
    private static long lastSent;

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** This phone's id in the household (made up once, kept). */
    public static String id(Context c) {
        SharedPreferences p = prefs(c);
        String id = p.getString("id", "");
        if (id.isEmpty()) {
            id = Ids.newId();
            p.edit().putString("id", id).putLong("firstSeen", System.currentTimeMillis()).apply();
        }
        return id;
    }

    /** What this phone is called in the manager: set there, or its model. */
    public static String name(Context c) {
        String n = prefs(c).getString("name", "");
        if (!n.isEmpty()) return n;
        String mine = MatchLive.get(c).myName();
        return mine.isEmpty() ? Build.MODEL : mine + "'s phone";
    }

    /** Every screen calls this on opening: keeps crashes, and checks in now and then. */
    public static void opened(Activity a) {
        if (!crashHandlerSet) {
            crashHandlerSet = true;
            Context app = a.getApplicationContext();
            Thread.UncaughtExceptionHandler before = Thread.getDefaultUncaughtExceptionHandler();
            Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
                // written straight away (commit, not apply): the app is about to close
                keep(app, Devices.Problem.of(System.currentTimeMillis(), "Crash", String.valueOf(e), trace(e)), true);
                if (before != null) before.uncaughtException(t, e);
            });
        }
        watchForLeaks(a.getApplicationContext());
        if (System.currentTimeMillis() - lastSent > EVERY_MS) send(a.getApplicationContext());
    }

    private static boolean leakWatch;

    /**
     * Android's own leak detector (StrictMode): it notices a screen kept in memory after
     * it's closed, a file or connection never closed, and a listener never removed. Each one
     * goes in this phone's errors, with where it came from, so the manager's Devices tab
     * shows leaks without anyone having to notice the phone slowing down first.
     */
    private static synchronized void watchForLeaks(Context app) {
        if (leakWatch || Build.VERSION.SDK_INT < 28) return;
        leakWatch = true;
        android.os.StrictMode.setVmPolicy(new android.os.StrictMode.VmPolicy.Builder()
                // not detectActivityLeaks(): it forces a full memory clean-up and counts
                // objects across the app every time a screen closes, and reports a "leak"
                // nearly every time you go back (the old screen hasn't been cleared yet). That
                // made the app lag and warm the phone the longer it was used. It's meant for
                // developers' test phones only.
                .detectLeakedClosableObjects()
                .detectLeakedRegistrationObjects()
                .detectLeakedSqlLiteObjects()
                .penaltyListener(java.util.concurrent.Executors.newSingleThreadExecutor(), v -> {
                    String what = v.getClass().getSimpleName().replace("Violation", "");
                    problem(app, "Leak", what + ": " + firstLine(v.getMessage()), v);
                })
                .build());
    }

    private static String firstLine(String s) {
        if (s == null) return "";
        int n = s.indexOf('\n');
        return n < 0 ? s : s.substring(0, n);
    }

    /** Something went wrong: kept with its full detail, and sent to the manager now. */
    public static void problem(Context c, String where, String message, Throwable e) {
        Log.w(TAG, where + ": " + message, e);
        String text = message + (e == null ? "" : ": " + e.getMessage());
        long now = System.currentTimeMillis();
        // the same error over and over (a sync failing on every change) is kept once a
        // minute, and sent at most every 30 seconds, so it can't slow the phone down
        synchronized (DeviceReport.class) {
            // one of each kind ("Sync", "Leak"…) a minute at most, whatever its wording
            Long last = lastOfKind.get(where);
            if (last != null && now - last < 60_000) return;
            lastOfKind.put(where, now);
        }
        keep(c, Devices.Problem.of(now, where, text, e == null ? "" : trace(e)), false);
        if (now - lastSent > 30_000) send(c.getApplicationContext());
    }

    private static final java.util.Map<String, Long> lastOfKind = new java.util.HashMap<>();

    private static synchronized void keep(Context c, Devices.Problem p, boolean now) {
        Devices.Report r = saved(c);
        r.add(p);
        SharedPreferences.Editor e = prefs(c).edit().putString("report", Json.write(Devices.toJson(r)));
        if (now) e.commit(); else e.apply();
    }

    private static Devices.Report saved(Context c) {
        try {
            return Devices.reportFromJson(prefs(c).getString("report", "{}"));
        } catch (RuntimeException e) {
            return new Devices.Report();
        }
    }

    private static String trace(Throwable e) {
        StringWriter w = new StringWriter();
        e.printStackTrace(new PrintWriter(w));
        return w.toString();
    }

    /** Builds this phone's report and sends it, then looks for settings from the manager. */
    public static void send(Context c) {
        Sync sync = Sync.get(c);
        if (!sync.isAvailable() || sync.code().isEmpty()) return;
        lastSent = System.currentTimeMillis();
        // adding up the photos' sizes takes a moment: done off the screen's thread
        Background.quick(() -> {
            try {
                upload(c, sync, build(c));
            } catch (RuntimeException e) {
                Log.w(TAG, "Check-in failed", e);
            }
        }, null);
    }

    private static void upload(Context c, Sync sync, Devices.Report r) {
        Map<String, Object> doc = new HashMap<>();
        doc.put("json", Json.write(Devices.toJson(r)));
        doc.put("updatedAt", FieldValue.serverTimestamp());
        try {
            sync.collection("photodata").document(Devices.REPORT_PREFIX + r.id).set(doc)
                    .addOnFailureListener(e -> Log.w(TAG, "Check-in failed", e));
            sync.collection("photodata").document(Devices.WANTED_PREFIX + r.id).get()
                    .addOnSuccessListener(snap -> {
                        String json = snap.getString("json");
                        if (json == null) return;
                        try {
                            Devices.Wanted w = Devices.wantedFromJson(json);
                            if (Devices.shouldApply(w, prefs(c).getLong("appliedSeq", 0))) apply(c, w);
                        } catch (RuntimeException e) {
                            Log.w(TAG, "Couldn't read settings from the manager", e);
                        }
                    });
        } catch (RuntimeException e) {
            Log.w(TAG, "Check-in failed", e);
        }
    }

    private static Devices.Report build(Context c) {
        Devices.Report r = saved(c);
        r.id = id(c);
        r.name = name(c);
        r.model = Build.MANUFACTURER + " " + Build.MODEL;
        r.android = "Android " + Build.VERSION.RELEASE + " (SDK " + Build.VERSION.SDK_INT + ")";
        try {
            r.appVersion = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
        } catch (Exception ignored) {
            r.appVersion = "";
        }
        r.firstSeen = prefs(c).getLong("firstSeen", System.currentTimeMillis());
        r.lastSeen = System.currentTimeMillis();
        r.syncStatus = Sync.get(c).status();
        r.demo = Store.isDemo();
        r.notifications = NotificationManagerCompat.from(c).areNotificationsEnabled()
                && (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(c,
                Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED);
        r.camera = ContextCompat.checkSelfPermission(c, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED;
        r.photoBytes = size(new File(c.getFilesDir(), "photos"));
        r.freeBytes = c.getFilesDir().getUsableSpace();
        KitchenData d = Store.get(c);
        r.recipes = d.recipes.size();
        r.awaiting = ClaudeQueue.waiting(d);
        r.appliedSeq = prefs(c).getLong("appliedSeq", 0);
        Runtime rt = Runtime.getRuntime();
        r.memoryUsed = rt.totalMemory() - rt.freeMemory();
        r.memoryMax = rt.maxMemory();
        r.slowFrames.clear();
        r.slowFrames.putAll(Lag.counts());
        r.settings.clear();
        r.settings.put("theme", Themes.KEYS[Themes.index(c)]);
        r.settings.put("handsFree", StepsActivity.handsFree(c));
        r.settings.put("reminderMode", ReminderScheduler.mode(c));
        r.settings.put("reminderMinutes", ReminderScheduler.minutes(c));
        r.settings.put("updateAlerts", Updates.alertsOn(c));
        r.settings.put("pricing", PriceSource.pricingOn(c));
        return r;
    }

    /** Settings the manager sent for this phone. Only the ones it filled in change. */
    private static void apply(Context c, Devices.Wanted w) {
        Map<String, Object> s = w.settings;
        Object name = s.get("name");
        if (name instanceof String) prefs(c).edit().putString("name", ((String) name).trim()).apply();
        Object theme = s.get("theme");
        if (theme instanceof String) {
            for (int i = 0; i < Themes.KEYS.length; i++) if (Themes.KEYS[i].equals(theme)) Themes.choose(c, i);
        }
        Object hands = s.get("handsFree");
        if (hands instanceof Boolean) StepsActivity.setHandsFree(c, (Boolean) hands);
        Object mode = s.get("reminderMode");
        Object minutes = s.get("reminderMinutes");
        if (mode instanceof String) {
            int m = minutes instanceof Number ? ((Number) minutes).intValue() : ReminderScheduler.minutes(c);
            ReminderScheduler.set(c, (String) mode, m);
        }
        Object clear = s.get("clearProblemsBefore");
        if (clear instanceof Number) {
            long before = ((Number) clear).longValue();
            synchronized (DeviceReport.class) {
                Devices.Report r = saved(c);
                r.problems.removeIf(p -> p.at <= before);
                prefs(c).edit().putString("report", Json.write(Devices.toJson(r))).apply();
            }
        }
        prefs(c).edit().putLong("appliedSeq", w.seq).apply();
        send(c); // tell the manager they're in
    }

    private static long size(File f) {
        if (f == null || !f.exists()) return 0;
        if (f.isFile()) return f.length();
        long total = 0;
        File[] files = f.listFiles();
        if (files != null) for (File x : files) total += size(x);
        return total;
    }
}
