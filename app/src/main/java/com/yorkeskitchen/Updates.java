package com.yorkeskitchen;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.FileProvider;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.yorkeskitchen.core.Json;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Tells you when there's a new version and installs it.
 *
 * Main route: Firebase App Distribution. Once you've signed in as a tester (Settings →
 * App updates, one time), it checks on every start, downloads and opens the installer.
 * It works when the GitHub repo is private. See docs/updates-setup.md.
 *
 * Fallback while not signed in: the public GitHub release page, downloaded into the
 * app's own cache. Either way, leftover APKs are deleted next time the app starts.
 */
public final class Updates {
    private static final String LATEST = "https://api.github.com/repos/thedevnamedyorke/yorkes-kitchen/releases/latest";
    private static final ExecutorService BACKGROUND = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private Updates() {}

    public static class Release {
        public String version = "";
        public String apkUrl = "";
        public long size;
    }

    /** Deletes downloaded updates and old camera pictures. Call when the app starts. */
    public static void cleanUp(Context c) {
        deleteOld(new File(c.getCacheDir(), "updates"), 0);
        // any APK left by an update, wherever it was saved
        for (File dir : new File[]{c.getCacheDir(), c.getFilesDir(), c.getExternalFilesDir(null), c.getExternalCacheDir()}) {
            deleteApks(dir, 2);
        }
        // photos are copied into the app's own folder when used, so these are just leftovers
        deleteOld(new File(c.getCacheDir(), "scans"), 24L * 60 * 60 * 1000);
    }

    private static void deleteApks(File dir, int depth) {
        if (dir == null || depth < 0) return;
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File f : files) {
            if (f.isDirectory() && !f.getName().equals("photos")) deleteApks(f, depth - 1);
            else if (f.getName().endsWith(".apk")) f.delete();
        }
    }

    // ---------- Firebase App Distribution ----------

    /** True once this phone has signed in to get update alerts. */
    public static boolean alertsOn(Context c) {
        if (!Sync.get(c).isAvailable()) return false;
        try {
            return com.google.firebase.appdistribution.FirebaseAppDistribution.getInstance().isTesterSignedIn();
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * Signs in (first time only, opens a Google sign-in page), then looks for an update
     * and offers it. Firebase shows its own "New version available" box and progress.
     */
    public static void firebaseUpdate(Activity a, boolean saySo) {
        try {
            com.google.firebase.appdistribution.FirebaseAppDistribution fad =
                    com.google.firebase.appdistribution.FirebaseAppDistribution.getInstance();
            if (saySo) {
                fad.signInTester()
                        .onSuccessTask(v -> fad.checkForNewRelease())
                        .addOnSuccessListener(release -> {
                            if (release == null) Ui.toast(a, "You've got the latest version");
                            else fad.updateIfNewReleaseAvailable();
                        })
                        .addOnFailureListener(e -> Ui.toast(a, "Couldn't check for updates: " + e.getMessage()));
            } else {
                fad.updateIfNewReleaseAvailable();
            }
        } catch (RuntimeException e) {
            if (saySo) Ui.toast(a, "Update alerts aren't set up yet (see docs/updates-setup.md)");
        }
    }

    private static void deleteOld(File dir, long olderThanMs) {
        File[] files = dir.listFiles();
        if (files == null) return;
        long cutoff = System.currentTimeMillis() - olderThanMs;
        for (File f : files) if (olderThanMs == 0 || f.lastModified() < cutoff) f.delete();
    }

    public static String installedVersion(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "0";
        }
    }

    /** True if {@code a} is a later version than {@code b}, e.g. 0.1.10 > 0.1.9. */
    static boolean newer(String a, String b) {
        String[] x = a.split("\\."), y = b.split("\\.");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int p = i < x.length ? parse(x[i]) : 0, q = i < y.length ? parse(y[i]) : 0;
            if (p != q) return p > q;
        }
        return false;
    }

    private static int parse(String s) {
        try {
            return Integer.parseInt(s.replaceAll("\\D", ""));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** Looks for an update. Shows a prompt if there is one; if {@code saySo}, also says when there isn't. */
    public static void check(Activity a, boolean saySo) {
        if (alertsOn(a)) {
            firebaseUpdate(a, saySo);
            return;
        }
        BACKGROUND.execute(() -> {
            Release r = latest();
            MAIN.post(() -> {
                if (a.isFinishing()) return;
                if (r != null && newer(r.version, installedVersion(a))) {
                    offer(a, r);
                } else if (saySo) {
                    Ui.toast(a, r == null ? "Couldn't check for updates right now" : "You've got the latest version");
                }
            });
        });
    }

    private static Release latest() {
        try {
            HttpURLConnection con = (HttpURLConnection) new URL(LATEST).openConnection();
            con.setConnectTimeout(8000);
            con.setReadTimeout(8000);
            con.setRequestProperty("Accept", "application/vnd.github+json");
            if (con.getResponseCode() != 200) return null;
            String body;
            try (InputStream in = con.getInputStream()) {
                body = Store.readText(in);
            }
            Map<String, Object> m = Json.obj(Json.parse(body));
            Release r = new Release();
            r.version = Json.str(m, "tag_name", "").replaceFirst("^v", "");
            for (Object o : Json.arr(m.get("assets"))) {
                Map<String, Object> asset = Json.obj(o);
                if (Json.str(asset, "name", "").endsWith(".apk")) {
                    r.apkUrl = Json.str(asset, "browser_download_url", "");
                    r.size = Json.lng(asset, "size", 0);
                }
            }
            return r.apkUrl.isEmpty() ? null : r;
        } catch (Exception e) {
            return null;
        }
    }

    private static void offer(Activity a, Release r) {
        new MaterialAlertDialogBuilder(a)
                .setTitle("Update available")
                .setMessage("Version " + r.version + " is ready (you have " + installedVersion(a) + "). "
                        + "It downloads about " + (r.size / (1024 * 1024)) + " MB and keeps all your recipes.")
                .setPositiveButton("Update now", (d, w) -> download(a, r))
                .setNegativeButton("Later", null)
                .show();
    }

    private static void download(Activity a, Release r) {
        // Android needs your OK, once, for this app to install updates
        if (!a.getPackageManager().canRequestPackageInstalls()) {
            new MaterialAlertDialogBuilder(a)
                    .setTitle("One-time permission")
                    .setMessage("Android needs you to allow Yorke's Kitchen to install its own updates. "
                            + "Switch it on, come back, and tap Update now again.")
                    .setPositiveButton("Open settings", (d, w) -> a.startActivity(
                            new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                    Uri.parse("package:" + a.getPackageName()))))
                    .setNegativeButton("Cancel", null)
                    .show();
            return;
        }

        LinearLayout form = Ui.form(a);
        TextView label = new TextView(a);
        label.setText("Downloading " + r.version + "…");
        form.addView(label);
        LinearProgressIndicator bar = new LinearProgressIndicator(a);
        bar.setMax(100);
        form.addView(bar);
        AlertDialog dialog = new MaterialAlertDialogBuilder(a).setView(form).setCancelable(false).show();

        File dir = new File(a.getCacheDir(), "updates");
        dir.mkdirs();
        File apk = new File(dir, "yorkes-kitchen-" + r.version + ".apk");
        BACKGROUND.execute(() -> {
            boolean ok = false;
            try {
                HttpURLConnection con = (HttpURLConnection) new URL(r.apkUrl).openConnection();
                con.setInstanceFollowRedirects(true);
                con.setConnectTimeout(15000);
                con.setReadTimeout(30000);
                long total = con.getContentLengthLong() > 0 ? con.getContentLengthLong() : r.size;
                try (InputStream in = con.getInputStream(); OutputStream out = new FileOutputStream(apk)) {
                    byte[] buf = new byte[64 * 1024];
                    long done = 0;
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        out.write(buf, 0, n);
                        done += n;
                        int pct = total > 0 ? (int) (100 * done / total) : 0;
                        MAIN.post(() -> bar.setProgressCompat(pct, true));
                    }
                }
                ok = true;
            } catch (Exception e) {
                apk.delete();
            }
            boolean success = ok;
            MAIN.post(() -> {
                dialog.dismiss();
                if (!success) {
                    Ui.toast(a, "The download didn't finish. Try again on Wi-Fi.");
                    return;
                }
                Uri uri = FileProvider.getUriForFile(a, a.getPackageName() + ".files", apk);
                a.startActivity(new Intent(Intent.ACTION_VIEW)
                        .setDataAndType(uri, "application/vnd.android.package-archive")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK));
            });
        });
    }
}
