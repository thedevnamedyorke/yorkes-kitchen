package com.yorkeskitchen;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;

import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.ListenerRegistration;
import com.yorkeskitchen.core.Json;
import com.yorkeskitchen.core.RecipeAsk;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * "New ideas": requests for brand-new recipes (core RecipeAsk) and their answers, shared
 * between the household's phones. The laptop's reader answers them with Claude.
 *
 * In the household's "photodata" collection, which phones only read by name:
 *   asks          the list of requests ({"ids": [...]}, newest last)
 *   ask-ID        one request, and the answer once it's in
 * While the app is open it listens to them; when an answer arrives, a notification says so.
 */
public final class NewIdeas {
    private static final String TAG = "NewIdeas";
    private static final String COLLECTION = "photodata";
    private static final String CHANNEL = "new-ideas";
    /** Requests kept in the list (older ones drop off). */
    private static final int KEEP = 15;

    // holds the app's context only, never a screen's
    @android.annotation.SuppressLint("StaticFieldLeak")
    private static NewIdeas instance;

    public static synchronized NewIdeas get(Context c) {
        if (instance == null) instance = new NewIdeas(c.getApplicationContext());
        return instance;
    }

    public interface Listener {
        void changed();
    }

    private final Context app;
    private final Map<String, RecipeAsk> asks = new LinkedHashMap<>();
    private List<String> ids = new ArrayList<>();
    private final Map<String, ListenerRegistration> watching = new HashMap<>();
    private final List<Listener> listeners = new CopyOnWriteArrayList<>();
    private String code = "";

    private NewIdeas(Context app) {
        this.app = app;
    }

    public boolean connected() {
        Sync s = Sync.get(app);
        return s.isAvailable() && !s.code().isEmpty();
    }

    /** The requests, newest first. */
    public List<RecipeAsk> all() {
        List<RecipeAsk> out = new ArrayList<>();
        for (int i = ids.size() - 1; i >= 0; i--) {
            RecipeAsk a = asks.get(ids.get(i));
            if (a != null) out.add(a);
        }
        return out;
    }

    public RecipeAsk find(String id) {
        return asks.get(id);
    }

    /** Sends a request: the laptop picks it up next time it checks. */
    public void send(RecipeAsk a) {
        asks.put(a.id, a);
        ids.add(a.id);
        put(RecipeAsk.PREFIX + a.id, a.toJson());
        // added to the shared list in one step, so two phones asking at once both get in
        DocumentReference index = ref(RecipeAsk.INDEX);
        com.google.firebase.firestore.FirebaseFirestore.getInstance().runTransaction(t -> {
            DocumentSnapshot snap = t.get(index);
            List<String> now = idsFrom(snap.exists() ? snap.getString("json") : null);
            if (!now.contains(a.id)) now.add(a.id);
            while (now.size() > KEEP) now.remove(0);
            Map<String, Object> doc = new HashMap<>();
            doc.put("json", idsJson(now));
            doc.put("updatedAt", FieldValue.serverTimestamp());
            t.set(index, doc);
            return null;
        }).addOnFailureListener(e -> DeviceReport.problem(app, "New ideas", "Couldn't send a request", e));
        watchAsk(a.id);
        changed();
    }

    /** Marks a recipe from an answer as added or binned, for both phones. */
    public void decide(RecipeAsk a, String recipeName, boolean added) {
        List<String> list = added ? a.added : a.binned;
        if (!list.contains(recipeName)) list.add(recipeName);
        DocumentReference doc = ref(RecipeAsk.PREFIX + a.id);
        com.google.firebase.firestore.FirebaseFirestore.getInstance().runTransaction(t -> {
            DocumentSnapshot snap = t.get(doc);
            RecipeAsk fresh = snap.exists() && snap.getString("json") != null ? RecipeAsk.fromJson(snap.getString("json")) : a;
            List<String> l = added ? fresh.added : fresh.binned;
            if (!l.contains(recipeName)) l.add(recipeName);
            Map<String, Object> m = new HashMap<>();
            m.put("json", fresh.toJson());
            m.put("updatedAt", FieldValue.serverTimestamp());
            t.set(doc, m);
            return null;
        }).addOnFailureListener(e -> DeviceReport.problem(app, "New ideas", "Couldn't save a choice", e));
        changed();
    }

    /** Takes a request off the list (and its recipes with it). */
    public void remove(RecipeAsk a) {
        asks.remove(a.id);
        ids.remove(a.id);
        ListenerRegistration r = watching.remove(RecipeAsk.PREFIX + a.id);
        if (r != null) r.remove();
        ref(RecipeAsk.PREFIX + a.id).delete();
        DocumentReference index = ref(RecipeAsk.INDEX);
        com.google.firebase.firestore.FirebaseFirestore.getInstance().runTransaction(t -> {
            DocumentSnapshot snap = t.get(index);
            List<String> now = idsFrom(snap.exists() ? snap.getString("json") : null);
            now.remove(a.id);
            Map<String, Object> doc = new HashMap<>();
            doc.put("json", idsJson(now));
            doc.put("updatedAt", FieldValue.serverTimestamp());
            t.set(index, doc);
            return null;
        });
        changed();
    }

    // ---------- listening ----------

    /** Called as screens open: listens while the app is open. */
    synchronized void watch() {
        if (!connected()) return;
        String now = Sync.get(app).code();
        if (!now.equals(code)) {
            for (ListenerRegistration r : watching.values()) r.remove();
            watching.clear();
            asks.clear();
            ids = new ArrayList<>();
            code = now;
        }
        listenTo(RecipeAsk.INDEX, json -> {
            ids = idsFrom(json);
            for (String id : ids) watchAsk(id);
            changed();
        });
    }

    private void watchAsk(String id) {
        listenTo(RecipeAsk.PREFIX + id, json -> {
            if (json == null) {
                asks.remove(id);
            } else {
                RecipeAsk before = asks.get(id);
                RecipeAsk a = RecipeAsk.fromJson(json);
                asks.put(id, a);
                // the answer has just arrived (not when the app opens and finds it already there)
                if (before != null && before.waiting() && !a.waiting()) notifyReady(a);
            }
            changed();
        });
    }

    private interface Received {
        void json(String json);
    }

    private void listenTo(String doc, Received then) {
        if (watching.containsKey(doc)) return;
        try {
            watching.put(doc, ref(doc).addSnapshotListener((snap, error) -> {
                if (error != null || snap == null) return;
                try {
                    then.json(snap.exists() ? snap.getString("json") : null);
                } catch (RuntimeException e) {
                    Log.w(TAG, "Couldn't read " + doc, e);
                }
            }));
        } catch (RuntimeException e) {
            Log.w(TAG, "Couldn't listen to " + doc, e);
        }
    }

    private static List<String> idsFrom(String json) {
        List<String> out = new ArrayList<>();
        if (json == null) return out;
        try {
            Object list = Json.obj(Json.parse(json)).get("ids");
            if (list instanceof List) for (Object o : (List<?>) list) out.add(String.valueOf(o));
        } catch (RuntimeException ignored) {
            // an unreadable list: start again
        }
        return out;
    }

    private static String idsJson(List<String> ids) {
        Map<String, Object> m = new HashMap<>();
        m.put("ids", ids);
        return Json.write(m);
    }

    private DocumentReference ref(String doc) {
        return Sync.get(app).collection(COLLECTION).document(doc);
    }

    private void put(String doc, String json) {
        if (!connected()) return;
        Map<String, Object> m = new HashMap<>();
        m.put("json", json);
        m.put("updatedAt", FieldValue.serverTimestamp());
        ref(doc).set(m).addOnFailureListener(e -> DeviceReport.problem(app, "New ideas", "Couldn't send " + doc, e));
    }

    // ---------- screens and notifications ----------

    public void listen(Listener l) {
        listeners.add(l);
    }

    public void stopListening(Listener l) {
        listeners.remove(l);
    }

    private boolean changePending;

    /** Tells the screens, once, however many requests arrive together (opening the tab brings them all). */
    private void changed() {
        if (changePending) return;
        changePending = true;
        new Handler(Looper.getMainLooper()).post(() -> {
            changePending = false;
            for (Listener l : listeners) l.changed();
        });
    }

    private void notifyReady(RecipeAsk a) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(app,
                android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return;
        NotificationManager nm = (NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, "New recipe ideas", NotificationManager.IMPORTANCE_DEFAULT));
        Intent open = new Intent(app, MainActivity.class)
                .putExtra(MainActivity.EXTRA_TAB, R.id.nav_ideas)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent tap = PendingIntent.getActivity(app, a.id.hashCode(), open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        int n = a.recipes(List.of()).size();
        nm.notify(a.id.hashCode(), new NotificationCompat.Builder(app, CHANNEL)
                .setSmallIcon(R.drawable.ic_launcher_monochrome)
                .setContentTitle(a.failed() ? "Couldn't come up with new recipes" : "✨ " + n + " new recipe ideas")
                .setContentText(a.failed() ? a.status.replaceFirst("^failed:\\s*", "") : a.summary())
                .setContentIntent(tap)
                .setAutoCancel(true)
                .build());
    }
}
