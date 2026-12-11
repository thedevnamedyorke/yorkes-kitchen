package com.yorkeskitchen;

import android.content.Context;
import android.util.Log;

import com.yorkeskitchen.core.Codec;
import com.yorkeskitchen.core.KitchenData;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Keeps everything in one JSON file in the app's private storage.
 * Small enough (a few hundred recipes at most) to load and save in full each time.
 */
public final class Store {
    private static final String TAG = "Store";
    private static final String FILE = "kitchen.json";
    private static KitchenData data;
    /**
     * Demo mode: a made-up kitchen (core/DemoKitchen) to show the app off. While it's on,
     * nothing is saved to the phone or sent to the household, and the household sync is
     * paused, so your own recipes are untouched and come back when it's turned off.
     */
    private static boolean demo;

    private Store() {}

    public static synchronized boolean isDemo() {
        return demo;
    }

    public static synchronized void startDemo(Context context) {
        if (demo) return;
        get(context); // make sure the real kitchen is loaded before it's set aside
        Sync.get(context).pause();
        demo = true;
        data = com.yorkeskitchen.core.DemoKitchen.make(java.time.LocalDate.now());
        Sync.get(context).changed();
    }

    public static synchronized void endDemo(Context context) {
        if (!demo) return;
        demo = false;
        data = load(context.getApplicationContext()); // your own kitchen, as it was saved
        Sync.get(context).start();
        Sync.get(context).changed();
    }

    public static synchronized KitchenData get(Context context) {
        if (data == null) data = load(context.getApplicationContext());
        return data;
    }

    /** Replaces everything, e.g. after an import. */
    public static synchronized void replace(Context context, KitchenData newData) {
        data = newData;
        save(context);
    }

    /** How long after the last change a save happens, so a burst of changes is one save. */
    private static final long SAVE_AFTER_MS = 500;
    private static final android.os.Handler MAIN = new android.os.Handler(android.os.Looper.getMainLooper());
    // the app's context only (never a screen's), so not the leak lint warns about
    @android.annotation.SuppressLint("StaticFieldLeak")
    private static Context saveWith;
    private static final Runnable SAVE_NOW = () -> flush(null);

    /**
     * Saves on this phone and sends the changes to the rest of the household, half a second
     * after the last change. Ticking ten things off the shopping list used to save the whole
     * kitchen ten times (every recipe, written out and sent); now it's saved once.
     * Screens call {@link #flush} as they close, so nothing waits to be saved.
     */
    public static synchronized void save(Context context) {
        if (demo) return; // demo changes live only until demo mode is turned off
        saveWith = context.getApplicationContext();
        MAIN.removeCallbacks(SAVE_NOW);
        MAIN.postDelayed(SAVE_NOW, SAVE_AFTER_MS);
    }

    /** Saves straight away if a save is waiting (when a screen closes, or the app goes away). */
    public static synchronized void flush(Context context) {
        MAIN.removeCallbacks(SAVE_NOW);
        Context app = saveWith != null ? saveWith : context == null ? null : context.getApplicationContext();
        if (saveWith == null || app == null) return; // nothing waiting
        saveWith = null;
        if (demo) return;
        saveLocal(app);
        if (data != null) Sync.get(app).push(data);
    }

    /** The text of the newest save, so older ones still queued can be skipped. */
    private static String latestJson;

    /** Saves on this phone only. Used when the changes came from another phone. */
    public static synchronized void saveLocal(Context context) {
        if (data == null || demo) return;
        Context app = context.getApplicationContext();
        File dir = app.getFilesDir();
        File tmp = new File(dir, FILE + ".tmp");
        File file = new File(dir, FILE);
        // the plan may have changed, so the next meal reminder may have too
        ReminderScheduler.schedule(app);
        TonightWidget.refresh(app);
        // the text is made now (so it's exactly this moment's data); the file is written
        // in the background, in order, so the screen doesn't wait for the phone's storage
        String json = Codec.toJson(data);
        synchronized (Store.class) { latestJson = json; }
        Background.run(() -> {
            // a newer save is already waiting: only the newest needs writing
            String toWrite;
            synchronized (Store.class) {
                if (latestJson != json) return; // the same text object: a quick check
                toWrite = json;
            }
            try {
                writeText(tmp, toWrite);
                if (file.exists()) {
                    File backup = new File(dir, FILE + ".bak");
                    if (backup.exists()) backup.delete();
                    file.renameTo(backup);
                }
                if (!tmp.renameTo(file)) throw new IOException("Couldn't replace " + file);
            } catch (IOException e) {
                Log.e(TAG, "Save failed", e);
            }
        }, null);
    }

    private static KitchenData load(Context app) {
        File dir = app.getFilesDir();
        for (String name : new String[]{FILE, FILE + ".bak"}) {
            File f = new File(dir, name);
            if (!f.exists()) continue;
            try {
                return Codec.fromJson(readText(f));
            } catch (Exception e) {
                Log.e(TAG, "Couldn't read " + name, e);
                f.renameTo(new File(dir, name + ".broken-" + System.currentTimeMillis()));
            }
        }
        return new KitchenData();
    }

    public static String readText(File f) throws IOException {
        try (InputStream in = new FileInputStream(f)) {
            return readText(in);
        }
    }

    public static String readText(InputStream in) throws IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    public static void writeText(File f, String text) throws IOException {
        try (OutputStream out = new FileOutputStream(f)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        }
    }
}
