package com.yorkeskitchen;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;

import com.yorkeskitchen.core.ClaudeRecipe;
import com.yorkeskitchen.core.Recipe;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Reads recipe photos with Claude, when a Claude API key has been set up in Settings.
 *
 * The key lives only on this phone (in its own private preferences file): it isn't in
 * the save file, the settings export or the household sync. It moves to another phone
 * only by showing it as a QR code. Without a key, or when it fails (offline, out of
 * credit), the recipe screens use the phone's own reader instead.
 */
public final class ClaudeReader {
    private ClaudeReader() {}

    private static final String PREFS = "claude";
    private static final String KEY = "api_key";
    /** Network calls can take a while: their own thread, so saves and photos don't wait. */
    private static final ExecutorService NET = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    public interface Done {
        void read(Recipe r);
        void failed(String why);
    }

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static String key(Context c) {
        return prefs(c).getString(KEY, "");
    }

    public static boolean on(Context c) {
        return !key(c).isEmpty();
    }

    public static void setKey(Context c, String key) {
        prefs(c).edit().putString(KEY, key == null ? "" : key.trim()).apply();
    }

    /** Reads these photo files (pages of one recipe) and hands back the recipe, on the screen's thread. */
    public static void read(Context c, List<String> photoPaths, Done done) {
        Context app = c.getApplicationContext();
        String key = key(app);
        int people = Store.get(app).settings.householdSize;
        List<String> known = com.yorkeskitchen.core.IngredientBook.known(Store.get(app));
        NET.execute(() -> {
            try {
                List<String> images = new ArrayList<>();
                for (String p : photoPaths) images.add(jpeg(p));
                String reply = post(key, ClaudeRecipe.request(images, people));
                Recipe r = ClaudeRecipe.fromReply(reply, known);
                MAIN.post(() -> done.read(r));
            } catch (Problem e) {
                MAIN.post(() -> done.failed(e.getMessage()));
            } catch (java.io.IOException e) {
                MAIN.post(() -> done.failed("couldn't reach Claude (no internet?)"));
            } catch (RuntimeException e) {
                MAIN.post(() -> done.failed(e.getMessage() == null ? "something went wrong" : e.getMessage()));
            }
        });
    }

    /** Checks the key works, with a tiny request. */
    public static void test(Context c, String key, java.util.function.Consumer<String> result) {
        NET.execute(() -> {
            String outcome;
            try {
                String body = "{\"model\":\"" + ClaudeRecipe.MODEL + "\",\"max_tokens\":5,"
                        + "\"messages\":[{\"role\":\"user\",\"content\":\"Say OK\"}]}";
                post(key, body);
                outcome = "";
            } catch (Problem e) {
                outcome = e.getMessage();
            } catch (Exception e) {
                outcome = "couldn't reach Claude (no internet?)";
            }
            String o = outcome;
            MAIN.post(() -> result.accept(o));
        });
    }

    private static final class Problem extends RuntimeException {
        Problem(String why) { super(why); }
    }

    private static String post(String key, String body) throws java.io.IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(ClaudeRecipe.URL).openConnection();
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(120000);
        conn.setDoOutput(true);
        conn.setRequestProperty("content-type", "application/json");
        conn.setRequestProperty("x-api-key", key);
        conn.setRequestProperty("anthropic-version", ClaudeRecipe.API_VERSION);
        try (OutputStream out = conn.getOutputStream()) {
            out.write(body.getBytes(StandardCharsets.UTF_8));
        }
        int code = conn.getResponseCode();
        InputStream in = code < 400 ? conn.getInputStream() : conn.getErrorStream();
        String reply = in == null ? "" : readAll(in);
        conn.disconnect();
        if (code >= 400) throw new Problem(ClaudeRecipe.problem(code, reply));
        return reply;
    }

    private static String readAll(InputStream in) throws java.io.IOException {
        try (InputStream i = in; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[16384];
            int n;
            while ((n = i.read(buf)) > 0) out.write(buf, 0, n);
            return out.toString("UTF-8");
        }
    }

    /** The photo, the right way up and at most 1568 pixels across (enough to read; cheaper to send). */
    private static String jpeg(String path) {
        Bitmap b = Photos.load(path, 1568);
        if (b == null) throw new Problem("couldn't open the photo");
        int longSide = Math.max(b.getWidth(), b.getHeight());
        if (longSide > 1568) {
            float f = 1568f / longSide;
            b = Bitmap.createScaledBitmap(b, Math.round(b.getWidth() * f), Math.round(b.getHeight() * f), true);
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        b.compress(Bitmap.CompressFormat.JPEG, 85, out);
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
    }
}
