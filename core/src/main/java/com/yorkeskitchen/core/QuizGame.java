package com.yorkeskitchen.core;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * "Who said it?": a game for two phones. Each question is about food and home
 * ("Pineapple on pizza?"). Each of you answers it for yourself, and guesses what the other
 * answered. A point for every right guess; at the end, who knows who best.
 *
 * The two of you play at your own speed: a question's answers are shown as soon as you've
 * both answered it. The rules are all here (tested); the app's QuizLive only sends the
 * pieces through the household sync.
 */
public final class QuizGame {

    /** One question and its answers to pick from. */
    public static final class Question {
        public final String id, text;
        public final List<String> options;

        Question(String id, String text, String... options) {
            this.id = id;
            this.text = text;
            this.options = List.of(options);
        }
    }

    /** The questions, all invented for the app. Ids stay the same so old games still read. */
    public static final List<Question> BANK = List.of(
            new Question("q1", "Pineapple on pizza?", "Yes, love it", "Absolutely not"),
            new Question("q2", "Best crisp flavour?", "Salt & vinegar", "Cheese & onion", "Ready salted", "Prawn cocktail"),
            new Question("q3", "The perfect Sunday dinner is…", "Roast chicken", "Roast beef", "Roast pork", "Nut roast"),
            new Question("q4", "Chips: what goes on them?", "Salt & vinegar", "Ketchup", "Mayo", "Gravy"),
            new Question("q5", "Breakfast on a lazy Saturday?", "Full English", "Bacon sandwich", "Pancakes", "Just coffee"),
            new Question("q6", "How spicy do you like a curry?", "Korma, please", "Tikka masala", "Madras", "Vindaloo, bring it on"),
            new Question("q7", "Takeaway night: what are we having?", "Chinese", "Indian", "Pizza", "Fish & chips"),
            new Question("q8", "Tea or coffee?", "Tea", "Coffee", "Neither", "Both, all day"),
            new Question("q9", "How do you take your tea?", "Milk, no sugar", "Milk and sugar", "Black", "I don't drink tea"),
            new Question("q10", "Steak: how should it be cooked?", "Rare", "Medium", "Well done", "No steak for me"),
            new Question("q11", "Best pudding?", "Sticky toffee", "Apple crumble", "Cheesecake", "Chocolate brownie"),
            new Question("q12", "Mushrooms?", "Love them", "Only cooked", "Pick them out", "Never"),
            new Question("q13", "Who's the better cook in this house?", "Me", "The other one", "We're equal", "The microwave"),
            new Question("q14", "Who leaves more washing up?", "Me", "The other one", "We're as bad as each other"),
            new Question("q15", "Brown sauce or ketchup?", "Brown sauce", "Ketchup", "Both", "Neither"),
            new Question("q16", "Favourite thing on a pizza?", "Pepperoni", "Ham & pineapple", "Mushroom", "Just cheese"),
            new Question("q17", "Eggs, how?", "Fried", "Scrambled", "Poached", "Boiled with soldiers"),
            new Question("q18", "Late-night snack?", "Toast", "Crisps", "Chocolate", "Cheese & crackers"),
            new Question("q19", "Marmite?", "Love it", "Hate it", "Never tried it"),
            new Question("q20", "Best meal of the day?", "Breakfast", "Lunch", "Dinner", "Snacks count"),
            new Question("q21", "Coriander tastes like…", "Fresh and lovely", "Soap"),
            new Question("q22", "Christmas dinner: the best bit?", "Roast potatoes", "Pigs in blankets", "Stuffing", "Sprouts (really)"),
            new Question("q23", "Gravy: how much?", "A drizzle", "A good pour", "Drowning in it"),
            new Question("q24", "Fizzy drink of choice?", "Cola", "Lemonade", "Orange", "Sparkling water"),
            new Question("q25", "Cereal goes…", "Milk first", "Cereal first", "Dry, no milk", "I don't eat cereal"),
            new Question("q26", "Fanciest thing you'd cook to impress?", "Beef Wellington", "Homemade pasta", "A curry from scratch", "Reservations"),
            new Question("q27", "Olives?", "Love them", "Green only", "Black only", "No thanks"),
            new Question("q28", "Chocolate: which kind?", "Milk", "Dark", "White", "Anything with caramel"),
            new Question("q29", "Cheese on toast or beans on toast?", "Cheese on toast", "Beans on toast", "Cheese AND beans"),
            new Question("q30", "Burger order?", "Plain cheeseburger", "Everything on it", "Chicken burger", "Veggie burger"),
            new Question("q31", "Ice cream flavour?", "Vanilla", "Chocolate", "Strawberry", "Mint choc chip"),
            new Question("q32", "Who's more likely to eat the last biscuit?", "Me", "The other one", "The dogs"),
            new Question("q33", "Favourite cuisine?", "Italian", "Indian", "Chinese", "Mexican"),
            new Question("q34", "Prawns?", "Love them", "In a curry only", "Prawn cocktail only", "Never"),
            new Question("q35", "Sandwich bread?", "White", "Brown", "Seeded", "Wrap instead"),
            new Question("q36", "Weeknight dinner should take…", "Under 20 minutes", "About half an hour", "An hour is fine", "Whatever it takes"),
            new Question("q37", "Leftovers for lunch?", "Yes please", "Only if they're good", "Never"),
            new Question("q38", "Who does the food shop better?", "Me", "The other one", "Online, obviously"),
            new Question("q39", "Pasta shape?", "Spaghetti", "Penne", "Fusilli", "Tagliatelle"),
            new Question("q40", "Toast is best with…", "Butter", "Jam", "Peanut butter", "Marmite"),
            new Question("q41", "Picnic or barbecue?", "Picnic", "Barbecue", "Neither, too many wasps"),
            new Question("q42", "Best sandwich filling?", "Cheese & pickle", "BLT", "Chicken mayo", "Tuna"),
            new Question("q43", "Something new on a menu: try it?", "Always", "Sometimes", "Stick to what I know"),
            new Question("q44", "Soup: chunky or smooth?", "Chunky", "Smooth", "Don't care, bread's the point"),
            new Question("q45", "Biggest cooking crime?", "Burnt toast", "Overcooked pasta", "Unsalted chips", "Raw-ish chicken"));

    public static Question question(String id) {
        for (Question q : BANK) if (q.id.equals(id)) return q;
        return null;
    }

    public String id = Ids.newId();
    /** Who started it (player id and name). */
    public String by = "", byName = "";
    /** Who joined: the second (and last) player. */
    public String joined = "", joinedName = "";
    public List<String> questions = new ArrayList<>();
    public long startedAt;
    /** Ended for everyone (finished and recorded, or stopped). */
    public boolean done;
    /** The result went in the history (once). */
    public boolean recorded;

    public static QuizGame start(Random random, int count, String byId, String byName, long now) {
        QuizGame g = new QuizGame();
        g.by = byId;
        g.byName = byName == null ? "" : byName;
        g.startedAt = now;
        List<Question> shuffled = new ArrayList<>(BANK);
        Collections.shuffle(shuffled, random);
        for (int i = 0; i < Math.min(count, shuffled.size()); i++) g.questions.add(shuffled.get(i).id);
        return g;
    }

    /** One player's answers: for themselves, and their guesses of the other's. */
    public static final class Player {
        public String id = "", name = "", game = "";
        /** question id → option picked for themselves */
        public Map<String, Integer> mine = new LinkedHashMap<>();
        /** question id → option they think the other picked */
        public Map<String, Integer> guess = new LinkedHashMap<>();

        public boolean answered(String qid) {
            return mine.containsKey(qid) && guess.containsKey(qid);
        }
    }

    /** A new player may join if the game has room (two players) and it isn't over. */
    public boolean canJoin(String playerId) {
        if (done) return false;
        return by.equals(playerId) || joined.isEmpty() || joined.equals(playerId);
    }

    public boolean isPlayer(String playerId) {
        return by.equals(playerId) || joined.equals(playerId);
    }

    /** The other player's id, or "" if nobody has joined yet. */
    public String otherOf(String playerId) {
        return by.equals(playerId) ? joined : by;
    }

    /** The other player's name, for questions like "What did Emily say?" */
    public String nameOf(String playerId) {
        String n = by.equals(playerId) ? byName : joinedName;
        return n.isEmpty() ? "the other player" : n;
    }

    /** The first question this player still has to answer, or -1 when they've answered them all. */
    public int next(Player p) {
        for (int i = 0; i < questions.size(); i++) if (!p.answered(questions.get(i))) return i;
        return -1;
    }

    /** Records an answer and a guess. False if it's not their game or the question isn't in it. */
    public boolean answer(Player p, String qid, int mine, int guess) {
        Question q = question(qid);
        if (done || q == null || !questions.contains(qid) || !p.game.equals(id)) return false;
        if (mine < 0 || mine >= q.options.size() || guess < 0 || guess >= q.options.size()) return false;
        p.mine.put(qid, mine);
        p.guess.put(qid, guess);
        return true;
    }

    /** Both have answered this question, so it can be revealed. */
    public static boolean revealed(Player a, Player b, String qid) {
        return a != null && b != null && a.answered(qid) && b.answered(qid);
    }

    /** Points for {@code guesser}: questions where they guessed what {@code other} said. */
    public int score(Player guesser, Player other) {
        int n = 0;
        for (String q : questions) {
            if (revealed(guesser, other, q) && guesser.guess.get(q).equals(other.mine.get(q))) n++;
        }
        return n;
    }

    /** Questions where you both gave the same answer for yourselves. */
    public int agreed(Player a, Player b) {
        int n = 0;
        for (String q : questions) if (revealed(a, b, q) && a.mine.get(q).equals(b.mine.get(q))) n++;
        return n;
    }

    /** Both players have answered everything. */
    public boolean over(Player a, Player b) {
        return a != null && b != null && next(a) < 0 && next(b) < 0;
    }

    /** What the score says about you, for the results screen. */
    public static String verdict(int score, int total) {
        if (total == 0) return "";
        double p = (double) score / total;
        if (p >= 0.9) return "Soulmates. Spooky.";
        if (p >= 0.7) return "You know them really well";
        if (p >= 0.5) return "Not bad at all";
        if (p >= 0.3) return "Room for improvement";
        return "Have you two actually met?";
    }

    // ---------- the history: past games' scores ----------

    /** One finished game. */
    public static final class Result {
        public long at;
        public String nameA = "", nameB = "";
        public int scoreA, scoreB, total;
    }

    /** Wins for each name across the history; a draw counts for neither. */
    public static Map<String, Integer> wins(List<Result> history) {
        Map<String, Integer> out = new LinkedHashMap<>();
        for (Result r : history) {
            out.putIfAbsent(r.nameA, 0);
            out.putIfAbsent(r.nameB, 0);
            if (r.scoreA > r.scoreB) out.merge(r.nameA, 1, Integer::sum);
            else if (r.scoreB > r.scoreA) out.merge(r.nameB, 1, Integer::sum);
        }
        return out;
    }

    public Result result(Player a, Player b, long now) {
        Result r = new Result();
        r.at = now;
        r.nameA = a.name.isEmpty() ? nameOf(b.id) : a.name;
        r.nameB = b.name.isEmpty() ? nameOf(a.id) : b.name;
        r.scoreA = score(a, b);
        r.scoreB = score(b, a);
        r.total = questions.size();
        return r;
    }

    // ---------- json ----------

    public String toJson() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("by", by);
        m.put("byName", byName);
        m.put("joined", joined);
        m.put("joinedName", joinedName);
        m.put("questions", questions);
        m.put("startedAt", startedAt);
        m.put("done", done);
        m.put("recorded", recorded);
        return Json.write(m);
    }

    public static QuizGame fromJson(String json) {
        Map<String, Object> m = Json.obj(Json.parse(json));
        QuizGame g = new QuizGame();
        g.id = Json.str(m, "id", g.id);
        g.by = Json.str(m, "by", "");
        g.byName = Json.str(m, "byName", "");
        g.joined = Json.str(m, "joined", "");
        g.joinedName = Json.str(m, "joinedName", "");
        Object q = m.get("questions");
        if (q instanceof List) for (Object o : (List<?>) q) g.questions.add(String.valueOf(o));
        g.startedAt = number(m.get("startedAt"));
        g.done = Boolean.TRUE.equals(m.get("done"));
        g.recorded = Boolean.TRUE.equals(m.get("recorded"));
        return g;
    }

    public static String playerJson(Player p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", p.id);
        m.put("name", p.name);
        m.put("game", p.game);
        m.put("mine", p.mine);
        m.put("guess", p.guess);
        return Json.write(m);
    }

    public static Player playerFromJson(String json) {
        Map<String, Object> m = Json.obj(Json.parse(json));
        Player p = new Player();
        p.id = Json.str(m, "id", "");
        p.name = Json.str(m, "name", "");
        p.game = Json.str(m, "game", "");
        readAnswers(m.get("mine"), p.mine);
        readAnswers(m.get("guess"), p.guess);
        return p;
    }

    private static void readAnswers(Object o, Map<String, Integer> into) {
        if (!(o instanceof Map)) return;
        for (Map.Entry<String, Object> e : Json.obj(o).entrySet()) {
            if (e.getValue() instanceof Number) into.put(e.getKey(), ((Number) e.getValue()).intValue());
        }
    }

    public static String historyJson(Collection<Result> history) {
        List<Object> list = new ArrayList<>();
        for (Result r : history) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("at", r.at);
            m.put("nameA", r.nameA);
            m.put("nameB", r.nameB);
            m.put("scoreA", r.scoreA);
            m.put("scoreB", r.scoreB);
            m.put("total", r.total);
            list.add(m);
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("results", list);
        return Json.write(m);
    }

    public static List<Result> historyFromJson(String json) {
        List<Result> out = new ArrayList<>();
        if (json == null || json.isEmpty()) return out;
        Object list = Json.obj(Json.parse(json)).get("results");
        if (!(list instanceof List)) return out;
        for (Object o : (List<?>) list) {
            Map<String, Object> m = Json.obj(o);
            Result r = new Result();
            r.at = number(m.get("at"));
            r.nameA = Json.str(m, "nameA", "");
            r.nameB = Json.str(m, "nameB", "");
            r.scoreA = (int) number(m.get("scoreA"));
            r.scoreB = (int) number(m.get("scoreB"));
            r.total = (int) number(m.get("total"));
            out.add(r);
        }
        return out;
    }

    private static long number(Object o) {
        return o instanceof Number ? ((Number) o).longValue() : 0;
    }
}
