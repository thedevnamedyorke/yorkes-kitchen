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
 * One phone starts a game: a shuffled deck of recipes and how many meals you're after.
 * Everyone swipes through the same deck on their own phone: right for "yes please",
 * left for "not this week". A recipe everyone has swiped right on is a match. The game
 * is over when there are enough matches, or everyone has seen every card.
 *
 * The game and each player's swipes are separate pieces (each phone only ever writes
 * its own), so two people swiping at once never overwrite each other. This class is
 * the rules and the save format; the app sends the pieces through the household sync.
 */
public final class MatchGame {
    public String id = Ids.newId();
    /** Who started it: their player id and name. */
    public String by = "", byName = "";
    /** How many matches we're after. */
    public int target = 4;
    public final List<String> deck = new ArrayList<>();
    /** Ended (the results were taken, or someone stopped it). */
    public boolean done;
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

    /** A new game from these recipes, in a random order, for this player. */
    public static MatchGame start(List<Recipe> pool, int target, Random random, String playerId, String name, long now) {
        MatchGame g = new MatchGame();
        g.by = playerId;
        g.byName = name;
        g.target = Math.max(1, target);
        g.startedAt = now;
        List<Recipe> shuffled = new ArrayList<>(pool);
        Collections.shuffle(shuffled, random);
        for (Recipe r : shuffled) g.deck.add(r.id);
        return g;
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

    /** The next card for this player, or null when they've seen them all. */
    public String next(Player me) {
        for (String r : deck) if (!me.swiped(r)) return r;
        return null;
    }

    /** Recording a swipe; true if it's new. */
    public boolean swipe(Player me, String recipeId, boolean yes) {
        if (!deck.contains(recipeId) || me.swiped(recipeId)) return false;
        me.game = id;
        (yes ? me.likes : me.nopes).add(recipeId);
        return true;
    }

    /** Enough matches, or everyone (at least two) has been through the whole deck. */
    public boolean over(Iterable<Player> all) {
        if (done) return true;
        List<Player> ps = players(all);
        if (matches(ps).size() >= target) return true;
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
        return Json.write(m);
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
