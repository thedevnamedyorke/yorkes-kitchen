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
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.ListenerRegistration;
import com.yorkeskitchen.core.QuizGame;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * "Who said it?", live between two phones. The rules are core/QuizGame; this sends the
 * pieces through the household's "photodata" collection, which phones only read by name
 * (so older versions of the app never touch them):
 *   quiz             the game: questions, who started it, who joined
 *   quiz-PLAYERID    one player's answers and guesses; each phone only writes its own
 *   quiz-history     past games' scores, for the all-time table
 *
 * While the app is open it listens to the game; if the other phone starts one, this
 * phone gets a notification (or the game screen updates if it's open).
 */
public final class QuizLive {
    private static final String TAG = "QuizLive";
    private static final String COLLECTION = "photodata";
    private static final String GAME = "quiz";
    private static final String HISTORY = "quiz-history";
    private static final String CHANNEL = "quiz";
    private static final int NOTIFY_ID = 4300;

    // Holds only the app's context (never a screen's), which lives as long as the app does,
    // so this isn't the leak lint warns about.
    @android.annotation.SuppressLint("StaticFieldLeak")
    private static QuizLive instance;

    public static synchronized QuizLive get(Context c) {
        if (instance == null) instance = new QuizLive(c.getApplicationContext());
        return instance;
    }

    public interface Listener {
        void changed();
    }

    private final Context app;
    private QuizGame game;
    private final Map<String, QuizGame.Player> players = new HashMap<>();
    private List<QuizGame.Result> history = new ArrayList<>();
    /** Questions asked in earlier games, so new games pick others (kept with the history). */
    private java.util.Set<String> asked = new java.util.LinkedHashSet<>();
    private final List<Listener> listeners = new CopyOnWriteArrayList<>();
    private final Map<String, ListenerRegistration> watching = new HashMap<>();
    private String code = "";

    private QuizLive(Context app) {
        this.app = app;
    }

    // ---------- who's playing (the same id and name as Swipe to match) ----------

    public String myId() {
        return MatchLive.get(app).myId();
    }

    public String myName() {
        return MatchLive.get(app).myName();
    }

    public QuizGame game() {
        return game;
    }

    public List<QuizGame.Result> history() {
        return history;
    }

    /** My answers in the current game (an empty sheet if I haven't started). */
    public QuizGame.Player me() {
        QuizGame.Player p = players.get(myId());
        if (p == null || game == null || !game.id.equals(p.game)) {
            p = new QuizGame.Player();
            p.id = myId();
            p.name = myName();
            if (game != null) p.game = game.id;
            players.put(p.id, p);
        }
        return p;
    }

    /** The other player's answers, or null if nobody has joined. */
    public QuizGame.Player other() {
        if (game == null) return null;
        String id = game.otherOf(myId());
        if (id.isEmpty()) return null;
        QuizGame.Player p = players.get(id);
        return p != null && game.id.equals(p.game) ? p : null;
    }

    public boolean connected() {
        Sync s = Sync.get(app);
        return s.isAvailable() && !s.code().isEmpty();
    }

    // ---------- playing ----------

    public void start(int questions) {
        asked = new java.util.LinkedHashSet<>(QuizGame.stillAsked(asked, questions));
        // your own recipes make questions too ("Which would you rather have tonight?")
        List<String> recipes = new ArrayList<>();
        for (com.yorkeskitchen.core.Recipe r : Store.get(app).recipes) {
            if (!r.awaitingPhoto() && !r.isPudding() && !r.name.isEmpty()) recipes.add(r.name.replace('|', '/'));
        }
        game = QuizGame.start(new Random(), questions, myId(), myName(), System.currentTimeMillis(), asked, recipes);
        asked.addAll(game.questions);
        put(HISTORY, QuizGame.historyJson(history, asked));
        QuizGame.Player me = me();
        me.mine.clear();
        me.guess.clear();
        me.game = game.id;
        put(GAME, game.toJson());
        put(GAME + "-" + me.id, QuizGame.playerJson(me));
        watchPlayers();
        changed();
    }

    /** Joins the game as the second player. False if it already has two. */
    public boolean join() {
        if (game == null || !game.canJoin(myId())) return false;
        if (!game.isPlayer(myId())) {
            game.joined = myId();
            game.joinedName = myName();
            put(GAME, game.toJson());
        }
        QuizGame.Player me = me();
        me.name = myName();
        put(GAME + "-" + me.id, QuizGame.playerJson(me));
        cancelNotification();
        watchPlayers();
        changed();
        return true;
    }

    public void answer(String qid, int mine, int guess) {
        if (game == null) return;
        QuizGame.Player me = me();
        me.name = myName();
        if (!game.answer(me, qid, mine, guess)) return;
        put(GAME + "-" + me.id, QuizGame.playerJson(me));
        recordIfOver();
        changed();
    }

    /** Ends the game for both phones and clears it away, ready for a new one. Scores are kept. */
    public void reset() {
        if (game != null) {
            delete(GAME + "-" + game.by);
            if (!game.joined.isEmpty()) delete(GAME + "-" + game.joined);
        }
        delete(GAME + "-" + myId());
        delete(GAME);
        game = null;
        players.clear();
        cancelNotification();
        changed();
    }


    /** Clears the all-time scores. */
    public void resetScores() {
        history = new ArrayList<>();
        put(HISTORY, QuizGame.historyJson(history, asked)); // the asked questions are kept
        changed();
    }

    /** When both have finished, the phone that started the game adds it to the history, once. */
    private void recordIfOver() {
        QuizGame.Player other = other();
        if (game == null || game.recorded || !game.by.equals(myId()) || !game.over(me(), other)) return;
        game.recorded = true;
        history.add(game.result(me(), other, System.currentTimeMillis()));
        put(HISTORY, QuizGame.historyJson(history, asked));
        put(GAME, game.toJson());
    }

    // ---------- listening ----------

    /** Called as screens open: listens to the game while the app is open. */
    synchronized void watch() {
        if (!connected()) return;
        String now = Sync.get(app).code();
        if (!now.equals(code)) { // a different household: start again
            for (ListenerRegistration r : watching.values()) r.remove();
            watching.clear();
            game = null;
            players.clear();
            code = now;
        }
        listenTo(GAME, json -> {
            if (json == null) {
                game = null;
                players.clear();
            } else {
                QuizGame g = QuizGame.fromJson(json);
                game = g;
                watchPlayers();
                if (g.done || g.recorded || g.isPlayer(myId())) cancelNotification();
                else if (g.canJoin(myId()) && Invites.firstTime(app, "quiz", g.id, g.startedAt)) {
                    if (listeners.isEmpty()) notifyStarted(g);
                }
                recordIfOver();
            }
            changed();
        });
        listenTo(HISTORY, json -> {
            history = json == null ? new ArrayList<>() : QuizGame.historyFromJson(json);
            asked = QuizGame.askedFromJson(json);
            changed();
        });
    }

    private void watchPlayers() {
        if (game == null) return;
        for (String id : new String[]{game.by, game.joined}) {
            if (id.isEmpty()) continue;
            listenTo(GAME + "-" + id, json -> {
                if (json == null) {
                    if (!id.equals(myId())) players.remove(id);
                } else {
                    QuizGame.Player p = QuizGame.playerFromJson(json);
                    QuizGame.Player here = players.get(id);
                    // my own sheet comes back too (after the app restarts, that's how my
                    // answers return); never let an older copy undo answers made here
                    boolean older = id.equals(myId()) && here != null && here.game.equals(p.game)
                            && here.mine.size() > p.mine.size();
                    if (!older) players.put(id, p);
                }
                recordIfOver();
                changed();
            });
        }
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

    private DocumentReference ref(String doc) {
        return Sync.get(app).collection(COLLECTION).document(doc);
    }

    private void put(String doc, String json) {
        if (!connected()) return;
        Map<String, Object> m = new HashMap<>();
        m.put("json", json);
        m.put("updatedAt", FieldValue.serverTimestamp());
        ref(doc).set(m).addOnFailureListener(e -> DeviceReport.problem(app, "Who said it?", "Couldn't send " + doc, e));
    }

    private void delete(String doc) {
        if (!connected()) return;
        ref(doc).delete();
    }

    // ---------- screens and notifications ----------

    public void listen(Listener l) {
        listeners.add(l);
        cancelNotification();
    }

    public void stopListening(Listener l) {
        listeners.remove(l);
    }

    private void changed() {
        new Handler(Looper.getMainLooper()).post(() -> { for (Listener l : listeners) l.changed(); });
    }

    private void notifyStarted(QuizGame g) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(app,
                android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return;
        NotificationManager nm = (NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Who said it?", NotificationManager.IMPORTANCE_HIGH));
        Intent open = new Intent(app, QuizActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent tap = PendingIntent.getActivity(app, NOTIFY_ID, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        String who = g.byName.isEmpty() ? "Someone" : g.byName;
        nm.notify(NOTIFY_ID, new NotificationCompat.Builder(app, CHANNEL)
                .setSmallIcon(R.drawable.ic_launcher_monochrome)
                .setContentTitle("🤔 " + who + " started Who said it?")
                .setContentText("How well do you know each other? Tap to play.")
                .setContentIntent(tap)
                .setAutoCancel(true)
                .build());
    }

    private void cancelNotification() {
        ((NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE)).cancel(NOTIFY_ID);
    }
}
