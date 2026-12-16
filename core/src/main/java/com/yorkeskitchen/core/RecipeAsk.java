package com.yorkeskitchen.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * "New ideas": a request for brand-new recipes, made with the wizard on a phone (meal,
 * meat or veggie, cuisine, time…). The laptop's reader (pc-reader.ps1) gives
 * {@link #prompt()} to Claude and puts the answer back here; the phones then show the
 * recipes on the New ideas tab, to add to the household's recipes or bin.
 *
 * Kept in the household's "photodata" collection as "ask-&lt;id&gt;", listed in the "asks"
 * document (see Devices for why there). The instructions are made here, not in the
 * laptop script, so they're tested and the script stays simple.
 */
public final class RecipeAsk {
    public static final String PREFIX = "ask-";
    public static final String INDEX = "asks";
    public static final String WAITING = "waiting";
    public static final String DONE = "done";
    /** Recipes per ask. */
    public static final int COUNT = 3;
    /** At most this many existing names go in the instructions (to keep them short). */
    static final int MAX_AVOID = 400;

    public String id = Ids.newId();
    public String by = "";
    public long createdAt;

    // the answers
    /** "Dinner", "Lunch", "Fakeaway", "Batch cook", "Breakfast" */
    public String meal = "Dinner";
    /** "Meat", "Fish", "Veggie" or "Surprise me" */
    public String kind = "Surprise me";
    /** "Chicken", "Salmon", "Beans & lentils"… or "" for any */
    public String main = "";
    public String cuisine = "";
    /** 0: any time */
    public int maxMinutes;
    public int serves = 2;
    /** Only in older requests ("Syn-free", "A few syns"); the wizard no longer asks. */
    public String slimming = "";
    /** Things in the kitchen to use up. */
    public List<String> useUp = new ArrayList<>();
    public String extra = "";
    /** Recipes the household already has or has been offered: the new ones must differ. */
    public List<String> notLike = new ArrayList<>();

    // the result
    public String status = WAITING;
    /** Claude's answer (JSON). */
    public String answer = "";
    public long answeredAt;
    /** Names of recipes from this ask that were added, or binned. */
    public List<String> added = new ArrayList<>(), binned = new ArrayList<>();

    public boolean waiting() {
        return WAITING.equals(status);
    }

    public boolean failed() {
        return status.startsWith("failed");
    }

    /** "Dinner · Chicken · Italian · 30 min · Syn-free" */
    public String summary() {
        List<String> parts = new ArrayList<>();
        parts.add(meal);
        if (!main.isEmpty()) parts.add(main);
        else if (!kind.isEmpty() && !kind.equals("Surprise me")) parts.add(kind);
        if (!cuisine.isEmpty()) parts.add(cuisine);
        if (maxMinutes > 0) parts.add("under " + maxMinutes + " min");
        if (!slimming.isEmpty() && !slimming.equals("Don't mind")) parts.add(slimming);
        return String.join(" · ", parts);
    }

    /** The instructions for Claude. The answer's shape must match {@link #recipes}. */
    public String prompt() {
        StringBuilder p = new StringBuilder();
        p.append("Create ").append(COUNT).append(" brand-new, original recipes for a UK household. ")
                .append("Write each one yourself; don't copy or closely follow a recipe from a book, magazine or website.\n\n");
        p.append("What they want:\n");
        p.append("- Meal: ").append(meal).append('\n');
        if (!main.isEmpty()) p.append("- Main ingredient: ").append(main).append('\n');
        else if (kind.equals("Veggie")) p.append("- Vegetarian (no meat or fish)\n");
        else if (!kind.equals("Surprise me")) p.append("- ").append(kind).append('\n');
        if (!cuisine.isEmpty()) p.append("- Cuisine: ").append(cuisine).append('\n');
        if (maxMinutes > 0) p.append("- Ready in ").append(maxMinutes).append(" minutes or less, start to finish\n");
        p.append("- Serves ").append(serves).append('\n');
        switch (slimming) {
            case "Syn-free":
                p.append("- Syn-free on Slimming World: Free Foods only, low-calorie cooking spray instead of oil, no sugar, cream or butter\n");
                break;
            case "A few syns":
                p.append("- Low in Syns on Slimming World (no more than about 3 Syns a portion)\n");
                break;
            default:
                break;
        }
        if (!useUp.isEmpty()) p.append("- Use up some of: ").append(String.join(", ", useUp)).append('\n');
        if (!extra.trim().isEmpty()) p.append("- Also: ").append(extra.trim()).append('\n');
        p.append("- Keep them simple, for a weeknight: no more than 8 ingredients (not counting salt, pepper, water or ")
                .append("cooking spray), everyday supermarket ingredients, one pan or tray where possible, ")
                .append("and no more than 6 short steps of a sentence or two each\n");
        p.append("- The ").append(COUNT).append(" recipes should be different from each other\n");
        if (!notLike.isEmpty()) {
            p.append("\nThey already have these, so make something genuinely different, not a version of any of them:\n");
            int n = 0;
            for (String name : notLike) {
                if (n++ >= MAX_AVOID) break;
                p.append("- ").append(name).append('\n');
            }
        }
        p.append("\nReply with only a JSON object, no other text, in this shape:\n")
                .append("{\"recipes\": [{\"name\": \"\", \"cuisine\": \"\", \"protein\": \"\", \"serves\": 0, \"prepMinutes\": 0, \"cookMinutes\": 0,\n")
                .append("  \"ingredients\": [{\"amount\": \"\", \"name\": \"\", \"prep\": \"\"}], \"method\": [\"\"], \"notes\": \"\"}]}\n")
                .append("Rules: name in Title Case. Metric amounts (\"140g\", \"2 tsp\", \"1\"). Ingredient names are what you'd buy, ")
                .append("lower case and singular where natural (\"onion\", \"chopped tomatoes\" for a tin); prep is how to prepare it, else \"\". ")
                .append("method: one step per entry, no numbers. protein: the main ingredient (\"Chicken\", \"Beef\", \"Fish\", \"Vegetarian\"…). ")
                .append("notes: one sentence on what the finished dish is like (how it looks, tastes and feels to eat), ")
                .append("then one short serving tip.");
        return p.toString();
    }

    // the answer worked out once: tidying ingredient names against the household's is slow
    private List<Recipe> parsed;
    private String parsedFrom;
    private boolean parsedWithKnown;

    /**
     * The recipes in Claude's answer, ready to show (and to add). Bad entries are skipped.
     * Worked out once per answer and kept; treat the list as read-only (copy a recipe to change it).
     */
    public synchronized List<Recipe> recipes(List<String> known) {
        boolean withKnown = !known.isEmpty();
        if (parsed != null && java.util.Objects.equals(parsedFrom, answer) && (parsedWithKnown || !withKnown)) return parsed;
        parsed = java.util.Collections.unmodifiableList(parse(known));
        parsedFrom = answer;
        parsedWithKnown = withKnown;
        return parsed;
    }

    /** True once {@link #recipes} has been worked out for the current answer (so it's quick). */
    public synchronized boolean ready() {
        return parsed != null && parsedWithKnown && java.util.Objects.equals(parsedFrom, answer);
    }

    private List<Recipe> parse(List<String> known) {
        List<Recipe> out = new ArrayList<>();
        if (answer == null || answer.isEmpty()) return out;
        int start = answer.indexOf('{'), end = answer.lastIndexOf('}');
        if (start < 0 || end <= start) return out;
        Object list;
        try {
            list = Json.obj(Json.parse(answer.substring(start, end + 1))).get("recipes");
        } catch (RuntimeException e) {
            return out;
        }
        if (!(list instanceof List)) return out;
        int n = 0;
        for (Object o : (List<?>) list) {
            try {
                Map<String, Object> m = Json.obj(o);
                Recipe r = ClaudeCard.fromAnswer(Json.write(m), known);
                // the same id each time it's read, so "added" and "binned" stay with it
                r.id = id + "-" + n;
                r.cuisine = Json.str(m, "cuisine", "").trim();
                r.protein = Json.str(m, "protein", "").trim();
                if (!r.name.isEmpty()) out.add(r);
            } catch (RuntimeException ignored) {
                // one bad recipe doesn't lose the others
            }
            n++;
        }
        return out;
    }

    /** Still to decide: not added and not binned. */
    public boolean open(Recipe r) {
        return !added.contains(r.name) && !binned.contains(r.name);
    }

    /** Names to keep away from: the household's recipes and every idea offered before. */
    public static List<String> namesToAvoid(List<Recipe> recipes, List<RecipeAsk> earlier, List<String> known) {
        java.util.LinkedHashSet<String> out = new java.util.LinkedHashSet<>();
        for (Recipe r : recipes) if (!r.name.isEmpty() && !r.awaitingPhoto()) out.add(r.name);
        for (RecipeAsk a : earlier) for (Recipe r : a.recipes(known)) out.add(r.name);
        return new ArrayList<>(out);
    }

    // ---------- json ----------

    public String toJson() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("by", by);
        m.put("createdAt", createdAt);
        m.put("meal", meal);
        m.put("kind", kind);
        m.put("main", main);
        m.put("cuisine", cuisine);
        m.put("maxMinutes", maxMinutes);
        m.put("serves", serves);
        m.put("slimming", slimming);
        m.put("useUp", useUp);
        m.put("extra", extra);
        m.put("notLike", notLike);
        // written out for the laptop, which only needs to pass it on
        m.put("prompt", prompt());
        m.put("status", status);
        m.put("answer", answer);
        m.put("answeredAt", answeredAt);
        m.put("added", added);
        m.put("binned", binned);
        return Json.write(m);
    }

    public static RecipeAsk fromJson(String json) {
        Map<String, Object> m = Json.obj(Json.parse(json));
        RecipeAsk a = new RecipeAsk();
        a.id = Json.str(m, "id", a.id);
        a.by = Json.str(m, "by", "");
        a.createdAt = number(m.get("createdAt"));
        a.meal = Json.str(m, "meal", a.meal);
        a.kind = Json.str(m, "kind", a.kind);
        a.main = Json.str(m, "main", "");
        a.cuisine = Json.str(m, "cuisine", "");
        a.maxMinutes = (int) number(m.get("maxMinutes"));
        a.serves = Math.max(1, (int) number(m.get("serves")));
        a.slimming = Json.str(m, "slimming", a.slimming);
        strings(m.get("useUp"), a.useUp);
        a.extra = Json.str(m, "extra", "");
        strings(m.get("notLike"), a.notLike);
        a.status = Json.str(m, "status", WAITING);
        a.answer = Json.str(m, "answer", "");
        a.answeredAt = number(m.get("answeredAt"));
        strings(m.get("added"), a.added);
        strings(m.get("binned"), a.binned);
        return a;
    }

    private static void strings(Object o, List<String> into) {
        if (o instanceof List) for (Object x : (List<?>) o) if (x != null) into.add(String.valueOf(x));
    }

    private static long number(Object o) {
        return o instanceof Number ? ((Number) o).longValue() : 0;
    }

    /** The main-ingredient choices for each kind, for the wizard. */
    public static List<String> mains(String kind) {
        switch (kind.toLowerCase(Locale.ROOT)) {
            case "meat": return List.of("Chicken", "Beef", "Pork", "Lamb", "Turkey", "Mince", "Gammon", "Sausages");
            case "fish": return List.of("Salmon", "Cod", "Prawns", "Tuna", "Haddock", "Mackerel", "Basa");
            case "veggie": return List.of("Beans & lentils", "Eggs", "Halloumi", "Quorn", "Tofu", "Chickpeas", "Just veg");
            default: return List.of();
        }
    }
}
