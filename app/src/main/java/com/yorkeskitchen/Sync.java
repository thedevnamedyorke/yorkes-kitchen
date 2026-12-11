package com.yorkeskitchen;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentChange;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.WriteBatch;
import com.yorkeskitchen.core.KitchenData;
import com.yorkeskitchen.core.SyncParts;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Keeps every phone in the household in step through Cloud Firestore.
 *
 * Firestore layout: households/{code}/{collection}/{id} with a "json" field,
 * where collection is recipes, history, pantry, prepared or state.
 *
 * The phone still keeps its own copy (Store), so the app works offline;
 * Firestore queues changes and sends them when there's signal.
 */
public final class Sync {
    private static final String TAG = "Sync";
    private static final String PREFS = "sync";
    private static final String KEY_CODE = "household";
    private static final String KEY_ASKED = "asked";

    // Holds only the app's context (never a screen's), which lives as long as the app does,
    // so this isn't the leak lint warns about.
    @android.annotation.SuppressLint("StaticFieldLeak")
    private static Sync instance;

    private final Context app;
    private final List<ListenerRegistration> registrations = new ArrayList<>();
    /** What we last sent or received, per collection and id, so we only send real changes. */
    private final Map<String, Map<String, String>> known = new HashMap<>();
    private final Set<String> firstSnapshotSeen = new HashSet<>();
    private final Set<String> serverConfirmed = new HashSet<>();
    private final List<Runnable> onChange = new CopyOnWriteArrayList<>();
    private final Handler main = new Handler(Looper.getMainLooper());
    private boolean ready;
    private String status = "";

    private final PhotoSync photos;

    private Sync(Context context) {
        app = context.getApplicationContext();
        photos = new PhotoSync(app, this);
    }

    static void runOnMain(Runnable r) {
        new Handler(Looper.getMainLooper()).post(r);
    }

    /** Tells open screens something changed. */
    void changed() {
        notifyChanged();
    }

    public static synchronized Sync get(Context context) {
        if (instance == null) instance = new Sync(context);
        return instance;
    }

    /** False if this build was made without the Firebase settings file. */
    public boolean isAvailable() {
        return !FirebaseApp.getApps(app).isEmpty();
    }

    private SharedPreferences prefs() {
        return app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** The household this phone belongs to, or "" if it isn't syncing. */
    public String code() {
        return prefs().getString(KEY_CODE, "");
    }

    public boolean hasAskedOnce() {
        return prefs().getBoolean(KEY_ASKED, false);
    }

    public void setAskedOnce() {
        prefs().edit().putBoolean(KEY_ASKED, true).apply();
    }

    public String status() {
        return status;
    }

    /** Links this phone to a household and starts syncing. */
    public void join(String code) {
        stop();
        prefs().edit().putString(KEY_CODE, code).putBoolean(KEY_ASKED, true).apply();
        start();
    }

    /** Stops syncing. Everything stays on this phone. */
    public void leave() {
        stop();
        prefs().edit().remove(KEY_CODE).apply();
        status = "";
        notifyChanged();
    }

    public interface Check { void result(boolean exists, String error); }

    /** Turns Firebase's errors into something that says what to fix. */
    public static String explain(Exception e) {
        String m = e == null || e.getMessage() == null ? "" : e.getMessage();
        if (m.contains("PERMISSION_DENIED") || m.contains("insufficient permissions")) {
            return "Firebase turned it down: the database rules need publishing "
                    + "(Firestore Database → Rules, see firestore.rules in the repo).";
        }
        if (m.contains("ADMIN_ONLY_OPERATION") || m.contains("restricted to administrators")) {
            return "Anonymous sign-in is switched off in Firebase "
                    + "(Authentication → Sign-in method → Anonymous → Enable).";
        }
        if (m.contains("UNAVAILABLE") || m.contains("network")) {
            return "No connection to Firebase. Check you're online.";
        }
        return m;
    }

    /** Looks up a household before joining, so a typo doesn't start an empty kitchen. */
    public void checkExists(String code, Check check) {
        if (!isAvailable()) { check.result(false, "Sync isn't set up in this version of the app"); return; }
        Runnable look = () -> FirebaseFirestore.getInstance()
                .collection("households").document(code)
                .collection(SyncParts.STATE).document(SyncParts.STATE_ID).get()
                .addOnSuccessListener(doc -> check.result(doc.exists(), null))
                .addOnFailureListener(e -> check.result(false, explain(e)));
        FirebaseAuth auth = FirebaseAuth.getInstance();
        if (auth.getCurrentUser() != null) look.run();
        else auth.signInAnonymously()
                .addOnSuccessListener(r -> look.run())
                .addOnFailureListener(e -> check.result(false, explain(e)));
    }

    public void addListener(Runnable r) { onChange.add(r); }

    public void removeListener(Runnable r) { onChange.remove(r); }

    /** Redraws open screens: once, a moment after a burst of changes, not once per change. */
    private void notifyChanged() {
        main.removeCallbacks(redraw);
        main.postDelayed(redraw, 150);
    }

    private final Runnable redraw = () -> { for (Runnable r : new ArrayList<>(onChange)) r.run(); };

    /** Saves on this phone: once, a moment after a burst of changes from the other phone. */
    private final Runnable saveSoon = this::saveLocalNow;

    private void saveLocalNow() { Store.saveLocal(app); }

    /** Call when the app starts. Does nothing if not set up. */
    public void start() {
        if (!isAvailable() || code().isEmpty() || !registrations.isEmpty() || Store.isDemo()) return;
        status = "Connecting…";
        FirebaseAuth auth = FirebaseAuth.getInstance();
        if (auth.getCurrentUser() != null) {
            listen();
        } else {
            auth.signInAnonymously()
                    .addOnSuccessListener(r -> listen())
                    .addOnFailureListener(e -> {
                        status = "Couldn't connect: " + explain(e);
                        Log.w(TAG, "Sign-in failed", e);
                        notifyChanged();
                    });
        }
    }

    /** Stops listening for a while (demo mode), keeping the household code. */
    public void pause() {
        stop();
        status = "Paused while demo mode is on";
        notifyChanged();
    }

    private void stop() {
        for (ListenerRegistration r : registrations) r.remove();
        registrations.clear();
        known.clear();
        firstSnapshotSeen.clear();
        serverConfirmed.clear();
        ready = false;
    }

    /** Writes one "match…" piece of a Swipe to match game (see MatchLive). */
    void putMatchPiece(String id, String json) {
        if (!ready || code().isEmpty()) return;
        Map<String, Object> doc = new HashMap<>();
        doc.put("json", json);
        doc.put("updatedAt", FieldValue.serverTimestamp());
        collection(SyncParts.STATE).document(id).set(doc).addOnFailureListener(e -> Log.w(TAG, "Match send failed", e));
    }

    void deleteMatchPiece(String id) {
        if (!ready || code().isEmpty()) return;
        collection(SyncParts.STATE).document(id).delete();
    }

    /** True once connected to the household, so a live game can be played. */
    boolean isLive() {
        return ready && !code().isEmpty();
    }

    CollectionReference collection(String name) {
        return FirebaseFirestore.getInstance()
                .collection("households").document(code()).collection(name);
    }

    private void listen() {
        if (!registrations.isEmpty()) return;
        for (String name : SyncParts.COLLECTIONS) {
            // INCLUDE: also hear when the server confirms, so the status can say "Up to date"
            registrations.add(collection(name).addSnapshotListener(
                    com.google.firebase.firestore.MetadataChanges.INCLUDE, (snap, error) -> {
                if (error != null) {
                    status = "Sync problem: " + explain(error);
                    Log.w(TAG, "Listen failed for " + name, error);
                    DeviceReport.problem(app, "Sync", "Couldn't receive " + name, error);
                    notifyChanged();
                    return;
                }
                if (snap != null) received(name, snap);
            }));
        }
        registrations.add(collection("photos").addSnapshotListener((snap, error) -> {
            if (error == null && snap != null) photos.received(snap);
        }));
    }

    private void received(String name, QuerySnapshot snap) {
        KitchenData d = Store.get(app);
        Map<String, String> seen = known.computeIfAbsent(name, k -> new HashMap<>());
        boolean changed = false;
        Map<String, String> local = null; // what this phone already has, worked out if needed
        // recipes waiting for Claude on the laptop: to tell the user when they come back read
        java.util.Set<String> wereWaiting = SyncParts.RECIPES.equals(name)
                ? ClaudeQueue.waitingIds(d) : java.util.Collections.emptySet();
        for (DocumentChange change : snap.getDocumentChanges()) {
            String id = change.getDocument().getId();
            // Swipe to match: the game and each player's swipes live in "state" as "match…"
            // pieces. They're not part of the kitchen, so they never go into "known" (and
            // so are never deleted by a push); MatchLive keeps them.
            if (SyncParts.STATE.equals(name) && id.startsWith(MatchLive.PREFIX)) {
                MatchLive.get(app).received(id, change.getType() == DocumentChange.Type.REMOVED
                        ? null : change.getDocument().getString("json"));
                continue;
            }
            if (change.getType() == DocumentChange.Type.REMOVED) {
                if (seen.remove(id) != null || !ready) {
                    SyncParts.apply(d, name, id, null);
                    changed = true;
                }
                continue;
            }
            String json = change.getDocument().getString("json");
            if (json == null || json.equals(seen.get(id))) continue; // our own change coming back
            if (local == null) {
                Map<String, String> parts = SyncParts.split(d).get(name);
                local = parts == null ? new HashMap<>() : parts;
            }
            if (json.equals(local.get(id))) { // already the same here (e.g. opening the app)
                seen.put(id, json);
                continue;
            }
            try {
                SyncParts.apply(d, name, id, json);
                seen.put(id, json);
                changed = true;
            } catch (RuntimeException e) {
                Log.w(TAG, "Skipped a piece we couldn't read: " + name + "/" + id, e);
            }
        }
        if (changed) {
            main.removeCallbacks(saveSoon);
            main.postDelayed(saveSoon, 300);
        }
        if (changed && SyncParts.RECIPES.equals(name)) {
            photos.recipesArrived();
            ClaudeQueue.afterSync(app, wereWaiting);
        }

        // Only start sending once the server has answered for everything, so a phone
        // that's been offline can't overwrite newer changes with its old copy.
        if (!ready && !snap.getMetadata().isFromCache()) {
            firstSnapshotSeen.add(name);
            if (firstSnapshotSeen.containsAll(SyncParts.COLLECTIONS)) {
                // Everything from the household is here. Now send anything only this phone had.
                ready = true;
                push(d);
            }
        }
        boolean fromServer = !snap.getMetadata().isFromCache();
        if (fromServer) serverConfirmed.add(name);
        String was = status;
        status = serverConfirmed.containsAll(SyncParts.COLLECTIONS)
                ? (snap.getMetadata().hasPendingWrites() ? "Sending changes…" : "Up to date")
                : "Waiting for a connection…";
        // Every save sends two messages per collection ("sending", then "sent"). Redrawing
        // every open screen for each of them, when nothing on them had changed, was a big
        // part of the lag: only redraw when the kitchen or the status line actually changed.
        if (changed || !status.equals(was)) notifyChanged();
    }

    /** Sends what changed since last time. Called by Store.save. */
    public void push(KitchenData d) {
        if (!ready || code().isEmpty()) return;
        Map<String, Map<String, String>> now = SyncParts.split(d);
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        List<WriteBatch> batches = new ArrayList<>();
        WriteBatch batch = db.batch();
        int ops = 0;
        for (String name : SyncParts.COLLECTIONS) {
            Map<String, String> seen = known.computeIfAbsent(name, k -> new HashMap<>());
            Map<String, String> pieces = now.get(name);
            for (Map.Entry<String, String> e : pieces.entrySet()) {
                if (e.getValue().equals(seen.get(e.getKey()))) continue;
                Map<String, Object> doc = new HashMap<>();
                doc.put("json", e.getValue());
                doc.put("updatedAt", FieldValue.serverTimestamp());
                batch.set(collection(name).document(e.getKey()), doc);
                seen.put(e.getKey(), e.getValue());
                if (++ops % 400 == 0) { batches.add(batch); batch = db.batch(); }
            }
            for (String id : new ArrayList<>(seen.keySet())) {
                if (pieces.containsKey(id)) continue;
                batch.delete(collection(name).document(id));
                seen.remove(id);
                if (++ops % 400 == 0) { batches.add(batch); batch = db.batch(); }
            }
        }
        photos.push(d);
        if (ops == 0) return;
        batches.add(batch);
        for (WriteBatch b : batches) {
            b.commit().addOnFailureListener(e -> {
                status = "Couldn't send changes: " + explain(e);
                Log.w(TAG, "Push failed", e);
                DeviceReport.problem(app, "Sync", "Couldn't send changes", e);
                notifyChanged();
            });
        }
    }
}
