package com.yorkeskitchen;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;

import com.yorkeskitchen.core.Ids;
import com.yorkeskitchen.core.MatchGame;
import com.yorkeskitchen.core.Recipe;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Swipe to match, live between the household's phones.
 *
 * Through the household sync ("state" collection):
 *   match            the game: deck, how many matches we're after, who started it
 *   match-PLAYERID   one player's swipes; each phone only ever writes its own
 *   match-picks      which matches go on the week: one list, shared by every phone
 *
 * Everything else (what counts as a match, when it's over) is the tested rules in
 * core/MatchGame. Screens listen with {@link #listen}; when a new match appears this
 * tells them (or posts a notification if nobody's looking).
 */
public final class MatchLive {
    public static final String PREFIX = "match";
    private static final String GAME = "match";
    private static final String PICKS = "match-picks";
    /** Which matches go on the week, as every phone sees it; null until someone sets them. */
    private List<String> picks;
    private static final String CHANNEL = "match";
    private static final int NOTIFY_ID = 4200;

    // Holds only the app's context (never a screen's), which lives as long as the app does,
    // so this isn't the leak lint warns about.
    @android.annotation.SuppressLint("StaticFieldLeak")
    private static MatchLive instance;

    public static synchronized MatchLive get(Context c) {
        if (instance == null) instance = new MatchLive(c.getApplicationContext());
        return instance;
    }

    public interface Listener {
        /** Something changed (progress, players). */
        void changed();

        /** A recipe everyone said yes to, just now. */
        void matched(String recipeId);
    }

    private final Context app;
    private final SharedPreferences prefs;
    private MatchGame game;
    private final Map<String, MatchGame.Player> players = new LinkedHashMap<>();
    private final Set<String> announced = new HashSet<>();
    private final List<Listener> listeners = new CopyOnWriteArrayList<>();

    private MatchLive(Context app) {
        this.app = app;
        this.prefs = app.getSharedPreferences("match", Context.MODE_PRIVATE);
        if (prefs.getString("me", "").isEmpty()) prefs.edit().putString("me", Ids.newId()).apply();
    }

    // ---------- who's playing ----------

    public String myId() {
        return prefs.getString("me", "");
    }

    public String myName() {
        return prefs.getString("name", "");
    }

    public void setMyName(String name) {
        prefs.edit().putString("name", name.trim()).apply();
    }

    public MatchGame game() {
        return game;
    }

    /** Everyone with swipes in the current game, me first. */
    public List<MatchGame.Player> players() {
        List<MatchGame.Player> out = new ArrayList<>();
        if (game == null) return out;
        MatchGame.Player me = me();
        out.add(me);
        for (MatchGame.Player p : game.players(players.values())) if (!p.id.equals(me.id)) out.add(p);
        return out;
    }

    public MatchGame.Player me() {
        MatchGame.Player p = players.get(myId());
        if (p == null || game == null || !game.id.equals(p.game)) {
            p = new MatchGame.Player();
            p.id = myId();
            p.name = myName();
            if (game != null) p.game = game.id;
            players.put(p.id, p);
        }
        return p;
    }

    /** A game is on and not finished. */
    public boolean live() {
        return game != null && !game.done;
    }

    public List<String> matches() {
        return game == null ? new ArrayList<>() : game.matches(players());
    }

    /** The shared picks; the first "target" matches until someone changes them. */
    public List<String> picks() {
        if (game == null) return new ArrayList<>();
        if (picks == null) return game.defaultPicks(players());
        return new ArrayList<>(picks);
    }

    /** Ticks or unticks a match for everyone. False if that would be more than the target. */
    public boolean setPicked(String recipeId, boolean on) {
        if (game == null) return false;
        List<String> p = picks();
        if (!game.pick(p, recipeId, on)) return false;
        picks = p;
        Sync.get(app).putMatchPiece(PICKS, MatchGame.picksJson(game.id, p));
        changed();
        return true;
    }

    // ---------- playing ----------

    public void start(List<Recipe> pool, int target) {
        game = MatchGame.start(pool, target, new Random(), myId(), myName(), System.currentTimeMillis());
        announced.clear();
        picks = null;
        MatchGame.Player me = me();
        me.likes.clear();
        me.nopes.clear();
        me.game = game.id;
        Sync s = Sync.get(app);
        s.putMatchPiece(GAME, game.toJson());
        s.putMatchPiece(PREFIX + "-" + me.id, MatchGame.playerJson(me));
        changed();
    }

    /** Joining sends my (empty) swipe sheet, so the others see I'm in. */
    public void join() {
        if (game == null) return;
        MatchGame.Player me = me();
        me.name = myName();
        Sync.get(app).putMatchPiece(PREFIX + "-" + me.id, MatchGame.playerJson(me));
        cancelNotification();
        changed();
    }

    public void swipe(String recipeId, boolean yes) {
        if (!live()) return;
        MatchGame.Player me = me();
        me.name = myName();
        if (!game.swipe(me, recipeId, yes)) return;
        Sync.get(app).putMatchPiece(PREFIX + "-" + me.id, MatchGame.playerJson(me));
        checkForMatches();
        changed();
    }

    /** Ends the game for everyone (after taking the results, or to stop it). */
    public void finish() {
        finish("");
    }

    /** Ends it; {@code addedBy} is set when the picks were added to the week. */
    public void finish(String addedBy) {
        if (game == null) return;
        game.done = true;
        game.addedBy = addedBy;
        Sync.get(app).putMatchPiece(GAME, game.toJson());
        cancelNotification();
        changed();
    }

    /**
     * Clears the game away on every phone (the game, everyone's swipes and the picks), for
     * when one gets stuck or you want a fresh start.
     */
    public void reset() {
        Sync s = Sync.get(app);
        for (String player : new ArrayList<>(players.keySet())) s.deleteMatchPiece(PREFIX + "-" + player);
        s.deleteMatchPiece(PREFIX + "-" + myId());
        s.deleteMatchPiece(PICKS);
        s.deleteMatchPiece(GAME);
        game = null;
        players.clear();
        announced.clear();
        picks = null;
        cancelNotification();
        changed();
    }

    /** Adds the shared picks to this week's plan and ends the game. Returns how many were added. */
    public int addPicksToPlan() {
        List<String> chosen = picks();
        com.yorkeskitchen.core.KitchenData d = Store.get(app);
        if (d.plan == null) {
            d.plan = new com.yorkeskitchen.core.WeekPlan();
            d.plan.createdOn = java.time.LocalDate.now().toString();
        }
        int n = 0;
        for (String id : chosen) {
            if (d.recipe(id) == null) continue;
            boolean already = false;
            for (com.yorkeskitchen.core.PlannedMeal m : d.plan.meals) already |= m.recipeId.equals(id);
            if (already) continue;
            d.plan.meals.add(new com.yorkeskitchen.core.PlannedMeal(id));
            n++;
        }
        Store.save(app);
        finish(myName().isEmpty() ? "someone" : myName());
        return n;
    }

    // ---------- from the sync ----------

    void received(String id, String json) {
        try {
            if (GAME.equals(id)) {
                if (json == null) { game = null; changed(); return; }
                MatchGame g = MatchGame.fromJson(json);
                boolean isNew = game == null || !game.id.equals(g.id);
                game = g;
                if (isNew) { announced.clear(); picks = null; }
                // someone else started a game: ask this phone to join
                if (g.done) cancelNotification();
                else if (!g.by.equals(myId()) && !me().swiped(firstCard())
                        && Invites.firstTime(app, "match", g.id, g.startedAt)) {
                    if (listeners.isEmpty()) notifyJoin(g);
                }
            } else if (PICKS.equals(id)) {
                List<String> p = json == null || game == null ? null : game.picksFromJson(json);
                if (p != null) picks = p;
            } else {
                String player = id.substring(PREFIX.length() + 1);
                if (player.equals(myId()) && players.containsKey(player)) return; // my own, already here
                if (json == null) players.remove(player);
                else players.put(player, MatchGame.playerFromJson(json));
            }
            checkForMatches();
            changed();
        } catch (RuntimeException ignored) {
            // a piece we can't read (e.g. from a newer version): leave it
        }
    }

    private String firstCard() {
        return game == null || game.deck.isEmpty() ? "" : game.deck.get(0);
    }

    private void checkForMatches() {
        if (game == null) return;
        for (String r : matches()) {
            if (!announced.add(game.id + "/" + r)) continue;
            if (listeners.isEmpty()) {
                Recipe rec = Store.get(app).recipe(r);
                notify("It's a match! 🎉", (rec == null ? "A recipe" : rec.name) + ": you both said yes.");
            }
            for (Listener l : listeners) l.matched(r);
        }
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
        android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
        h.post(() -> { for (Listener l : listeners) l.changed(); });
    }

    private void notifyJoin(MatchGame g) {
        String who = g.byName.isEmpty() ? "Someone" : g.byName;
        notify("💘 " + who + " started Swipe to match", "Tap to join and pick this week's meals together.");
    }

    private void notify(String title, String text) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(app,
                android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return;
        NotificationManager nm = (NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Swipe to match", NotificationManager.IMPORTANCE_HIGH));
        Intent open = new Intent(app, MatchActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent tap = PendingIntent.getActivity(app, NOTIFY_ID, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        nm.notify(NOTIFY_ID, new NotificationCompat.Builder(app, CHANNEL)
                .setSmallIcon(R.drawable.ic_launcher_monochrome)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(tap)
                .setAutoCancel(true)
                .build());
    }

    private void cancelNotification() {
        ((NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE)).cancel(NOTIFY_ID);
    }
}
