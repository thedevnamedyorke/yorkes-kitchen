package com.yorkeskitchen.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Swipe to match: a live game between the phones in a household.
 *
 * One phone starts a game: a deck of recipes and how many meals you're after.
 * Everyone swipes through the same recipes, each phone in its own random order: right
 * for "yes please", left for "not this week". A recipe everyone has swiped right on is
 * a match. Everyone plays to the end of the deck; then you pick which matches go on the
 * week (the first "target" of them ticked to start with), so there are spares to swap in.
 *
 * The game and each player's swipes are separate pieces (each phone only ever writes
 * its own), so two people swiping at once never overwrite each other. This class is
 * the rules and the save format; the app sends the pieces through the household sync.
 */
public final class MatchGame {
    public String id = Ids.newId();
    /** Who started it: their player id and name. */
    public String by = "", byName = "";
    /** How many meals we're after: that many matches are ticked on the results to start with. */
    public int target = 4;
    public final List<String> deck = new ArrayList<>();
    /** Ended (the results were taken, or someone stopped it). */
    public boolean done;
    /** Who added the picks to the week, when that's how it ended. */
    public String addedBy = "";
    public long startedAt;

    /** One person's swipes in one game. */
    public static final class Player {
        public String id = "", name = "", game = "";
        public final Set<String> likes = new LinkedHashSet<>();
        public final Set<String> nopes = new LinkedHashSet<>();

        public int seen() {
            return likes.size() + nopes.size();
        }

        public boolean swiped(String recipeId) {
            return likes.contains(recipeId) || nopes.contains(recipeId);
        }
    }

    /** A new game from these recipes (puddings left out: it's for main meals), for this player. */
    public static MatchGame start(List<Recipe> pool, int target, Random random, String playerId, String name, long now) {
        MatchGame g = new MatchGame();
        g.by = playerId;
        g.byName = name;
        g.target = Math.max(1, target);
        g.startedAt = now;
        List<Recipe> shuffled = new ArrayList<>(pool);
        Collections.shuffle(shuffled, random);
        for (Recipe r : shuffled) if (!isPudding(r) && !r.awaitingPhoto()) g.deck.add(r.id);
        return g;
    }

    /** A dessert: its cuisine, main ingredient or a collection says so ("Desserts", "Puddings"…). */
    public static boolean isPudding(Recipe r) {
        StringBuilder sb = new StringBuilder(r.cuisine).append(' ').append(r.protein);
        for (String c : r.collections) sb.append(' ').append(c);
        return sb.toString().toLowerCase(java.util.Locale.ROOT).matches(".*\\b(desserts?|deserts?|puddings?|sweets?|cakes?|bakes?)\\b.*");
    }

    /** The players actually in this game (a swipe sheet from an older game doesn't count). */
    public List<Player> players(Iterable<Player> all) {
        List<Player> out = new ArrayList<>();
        for (Player p : all) if (id.equals(p.game)) out.add(p);
        return out;
    }

    /** Recipes everyone in the game has said yes to, in deck order. Needs two players. */
    public List<String> matches(Iterable<Player> all) {
        List<Player> ps = players(all);
        List<String> out = new ArrayList<>();
        if (ps.size() < 2) return out;
        for (String r : deck) {
            boolean everyone = true;
            for (Player p : ps) everyone &= p.likes.contains(r);
            if (everyone) out.add(r);
        }
        return out;
    }

    /** This player's order of the deck: shuffled, the same every time for them, different for each player. */
    public List<String> orderFor(String playerId) {
        List<String> order = new ArrayList<>(deck);
        Collections.shuffle(order, new Random((id + "/" + playerId).hashCode()));
        return order;
    }

    /** The next card for this player, or null when they've seen them all. */
    public String next(Player me) {
        for (String r : orderFor(me.id)) if (!me.swiped(r)) return r;
        return null;
    }

    /** Recording a swipe; true if it's new. */
    public boolean swipe(Player me, String recipeId, boolean yes) {
        if (!deck.contains(recipeId) || me.swiped(recipeId)) return false;
        me.game = id;
        (yes ? me.likes : me.nopes).add(recipeId);
        return true;
    }

    /** Everyone (at least two) has been through the whole deck, or the game was ended. */
    public boolean over(Iterable<Player> all) {
        if (done) return true;
        List<Player> ps = players(all);
        if (ps.size() < 2) return false;
        for (Player p : ps) if (p.seen() < deck.size()) return false;
        return true;
    }

    // ---------- saving ----------

    public String toJson() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("by", by);
        m.put("byName", byName);
        m.put("target", target);
        m.put("deck", new ArrayList<Object>(deck));
        m.put("done", done);
        m.put("startedAt", startedAt);
        if (!addedBy.isEmpty()) m.put("addedBy", addedBy);
        return Json.write(m);
    }

    // ---------- the shared picks: which matches go on the week ----------

    /**
     * The matches that go on the week, the same list on every phone: the first "target"
     * matches to start with. Anyone can swap one for a spare, but never more than target.
     */
    public List<String> defaultPicks(Iterable<Player> all) {
        List<String> m = matches(all);
        return new ArrayList<>(m.subList(0, Math.min(target, m.size())));
    }

    /** Ticks or unticks a match. False (and no change) if it would go over the target. */
    public boolean pick(List<String> picks, String recipeId, boolean on) {
        if (!on) return picks.remove(recipeId) || true;
        if (picks.contains(recipeId)) return true;
        if (picks.size() >= target) return false;
        picks.add(recipeId);
        return true;
    }

    public static String picksJson(String gameId, List<String> picks) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("game", gameId);
        m.put("picks", new ArrayList<Object>(picks));
        return Json.write(m);
    }

    /** The picks in this piece, or null if they're for a different game. */
    public List<String> picksFromJson(String json) {
        Map<String, Object> m = Json.obj(Json.parse(json));
        if (!id.equals(Json.str(m, "game", ""))) return null;
        return Json.strings(m, "picks");
    }

    public static MatchGame fromJson(String json) {
        Map<String, Object> m = Json.obj(Json.parse(json));
        MatchGame g = new MatchGame();
        g.id = Json.str(m, "id", g.id);
        g.by = Json.str(m, "by", "");
        g.byName = Json.str(m, "byName", "");
        g.target = Json.integer(m, "target", 4);
        g.done = Json.bool(m, "done", false);
        g.startedAt = Json.lng(m, "startedAt", 0);
        g.addedBy = Json.str(m, "addedBy", "");
        Object deck = m.get("deck");
        if (deck instanceof List) for (Object o : (List<?>) deck) g.deck.add(String.valueOf(o));
        return g;
    }

    public static String playerJson(Player p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", p.id);
        m.put("name", p.name);
        m.put("game", p.game);
        m.put("likes", new ArrayList<Object>(p.likes));
        m.put("nopes", new ArrayList<Object>(p.nopes));
        return Json.write(m);
    }

    public static Player playerFromJson(String json) {
        Map<String, Object> m = Json.obj(Json.parse(json));
        Player p = new Player();
        p.id = Json.str(m, "id", "");
        p.name = Json.str(m, "name", "");
        p.game = Json.str(m, "game", "");
        Object likes = m.get("likes"), nopes = m.get("nopes");
        if (likes instanceof List) for (Object o : (List<?>) likes) p.likes.add(String.valueOf(o));
        if (nopes instanceof List) for (Object o : (List<?>) nopes) p.nopes.add(String.valueOf(o));
        return p;
    }
}
