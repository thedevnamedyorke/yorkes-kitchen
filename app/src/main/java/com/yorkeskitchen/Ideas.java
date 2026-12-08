package com.yorkeskitchen;

import android.app.Activity;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.media.AudioAttributes;
import android.net.Uri;
import android.os.Build;
import android.util.Log;

import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;

import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.ListenerRegistration;
import com.yorkeskitchen.core.Json;
import com.yorkeskitchen.core.Suggestion;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * "Suggest a feature": ideas sent from this phone to the desktop manager, where they're
 * approved or rejected (see core Suggestion). While the app is open it listens to this
 * phone's ideas; when one changes, it shows a big message with a sound
 * ({@link IdeaNewsActivity}), or a notification if the app is in the background.
 */
public final class Ideas {
    private Ideas() {}

    private static final String TAG = "Ideas";
    private static final String PREFS = "ideas";
    private static final String CHANNEL = "idea-news";
    private static final Map<String, ListenerRegistration> watching = new HashMap<>();
    /** The screen showing now, to put the big message over; null when the app is in the background. */
    private static WeakReference<Activity> top = new WeakReference<>(null);

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** Called by every screen as it opens and closes, so news goes on the screen in front. */
    static void shown(Activity a) {
        top = new WeakReference<>(a);
        watch(a.getApplicationContext());
    }

    static void hidden(Activity a) {
        if (top.get() == a) top = new WeakReference<>(null);
    }

    /** This phone's ideas, newest first, as last seen (works offline). */
    public static List<Suggestion> mine(Context c) {
        List<Suggestion> out = new ArrayList<>();
        for (Object v : prefs(c).getAll().values()) {
            if (!(v instanceof String)) continue;
            try { out.add(Suggestion.fromJson((String) v)); } catch (RuntimeException ignored) { }
        }
        out.sort((a, b) -> Long.compare(b.createdAt, a.createdAt));
        return out;
    }

    /** Sends an idea to the household's desktop manager. False if it can't (no household). */
    public static boolean send(Context c, String text) {
        Sync sync = Sync.get(c);
        if (!sync.isAvailable() || sync.code().isEmpty()) return false;
        Suggestion s = Suggestion.of(text, DeviceReport.name(c), DeviceReport.id(c), System.currentTimeMillis());
        String json = Json.write(Suggestion.toJson(s));
        Map<String, Object> doc = new HashMap<>();
        doc.put("json", json);
        doc.put("updatedAt", FieldValue.serverTimestamp());
        sync.collection("photodata").document(Suggestion.PREFIX + s.id).set(doc)
                .addOnFailureListener(e -> DeviceReport.problem(c, "Ideas", "Couldn't send an idea", e));
        prefs(c).edit().putString(s.id, json).apply();
        watch(c);
        return true;
    }

    /** Listens to each of this phone's ideas that could still change. */
    static synchronized void watch(Context context) {
        Context c = context.getApplicationContext();
        Sync sync = Sync.get(c);
        if (!sync.isAvailable() || sync.code().isEmpty()) return;
        for (Suggestion mine : mine(c)) {
            if (watching.containsKey(mine.id)) continue;
            if (Suggestion.DONE.equals(mine.status) || Suggestion.REJECTED.equals(mine.status)) continue; // settled
            try {
                watching.put(mine.id, sync.collection("photodata").document(Suggestion.PREFIX + mine.id)
                        .addSnapshotListener((snap, error) -> {
                            if (error != null || snap == null) return;
                            String json = snap.getString("json");
                            if (json != null) changed(c, json);
                        }));
            } catch (RuntimeException e) {
                Log.w(TAG, "Couldn't watch an idea", e);
            }
        }
    }

    /** An idea changed on the manager: keep it, and tell the owner if it's news. */
    private static void changed(Context c, String json) {
        Suggestion now;
        try { now = Suggestion.fromJson(json); } catch (RuntimeException e) { return; }
        String was = prefs(c).getString(now.id, null);
        Suggestion seen = was == null ? null : Suggestion.fromJson(was);
        prefs(c).edit().putString(now.id, json).apply();
        if (!now.isNewsSince(seen == null ? null : seen.status, seen == null ? null : seen.reply)) return;
        Activity a = top.get();
        if (a != null && !a.isFinishing()) {
            a.startActivity(IdeaNewsActivity.intent(a, now, true));
        } else {
            notify(c, now);
        }
    }

    private static void notify(Context c, Suggestion s) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(c,
                android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        // a channel's sound is fixed once made, so good and "not this time" news have one each
        boolean soft = Suggestion.REJECTED.equals(s.status);
        String channel = soft ? CHANNEL + "-soft" : CHANNEL;
        NotificationChannel ch = new NotificationChannel(channel,
                soft ? "Ideas that won't be added" : "News about your ideas", NotificationManager.IMPORTANCE_HIGH);
        ch.setSound(sound(c, s), new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build());
        nm.createNotificationChannel(ch);
        Intent open = IdeaNewsActivity.intent(c, s, false).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent tap = PendingIntent.getActivity(c, s.id.hashCode(), open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        nm.notify(s.id.hashCode(), new NotificationCompat.Builder(c, channel)
                .setSmallIcon(R.drawable.ic_launcher_monochrome)
                .setContentTitle(s.emoji() + " " + s.headline())
                .setContentText(s.text)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(s.text + (s.reply.isEmpty() ? "" : "\n\n" + s.reply)))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(tap)
                .setAutoCancel(true)
                .build());
    }

    /** The chime: bright for good news, gentle for "not this time". */
    static Uri sound(Context c, Suggestion s) {
        int raw = Suggestion.REJECTED.equals(s.status) ? R.raw.idea_soft : R.raw.idea_good;
        return Uri.parse("android.resource://" + c.getPackageName() + "/" + raw);
    }
}
