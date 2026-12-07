package com.yorkeskitchen.core;

import java.util.List;
import java.util.Map;

/**
 * Reading a recipe photo with Claude on the household's laptop (the "PC reader" in
 * pc-reader/). A phone marks a recipe as waiting; when the laptop is on, it asks Claude
 * Code (signed in with the household's Claude plan) to read the photo, and puts the
 * result back into the recipe, which syncs to the phones.
 *
 * This class holds the instructions given to Claude and turns its answer into recipe
 * fields. Plain Java, so it's tested like the rest of the core.
 */
public final class ClaudeCard {
    private ClaudeCard() {}

    /** The instructions, naming the photo files Claude should open. */
    public static String prompt(List<String> photoFiles, int householdSize) {
        int people = householdSize > 0 ? householdSize : 2;
        StringBuilder files = new StringBuilder();
        for (String f : photoFiles) files.append("- ").append(f).append('\n');
        return "Open these photos with the Read tool. They are one recipe (a recipe card or a page; "
                + "several photos are its pages in order):\n" + files
                + "Read the recipe and reply with only a JSON object, no other text, in this shape:\n"
                + "{\"name\": \"\", \"serves\": 0, \"prepMinutes\": 0, \"cookMinutes\": 0,\n"
                + " \"ingredients\": [{\"amount\": \"\", \"name\": \"\", \"prep\": \"\"}],\n"
                + " \"method\": [\"\"], \"notes\": \"\"}\n"
                + "Rules:\n"
                + "- name: the recipe's title in Title Case, not a recipe number.\n"
                + "- If amounts are given for different numbers of portions (columns like \"2 portions\" and "
                + "\"4 portions\"), use the column for " + people + " portions if there is one, otherwise the "
                + "first column, and set serves to that number. Otherwise serves is what the recipe says.\n"
                + "- ingredients: one per item. amount is the quantity and unit as written (\"140g\", \"2 tsp\", "
                + "\"1\", \"a handful\"), or \"\" if none. name is what you'd buy, lower case and singular where "
                + "natural (\"onion\", \"basmati rice\", \"chopped tomatoes\" for a tin). prep is how to prepare it "
                + "if it says (\"chopped\", \"deseeded and sliced\"), else \"\". Leave out allergen notes like "
                + "\"(soya)\". Include items from a \"you'll also need\" list.\n"
                + "- method: one entry per step, in order, without step numbers, bullets or sub-headings.\n"
                + "- prepMinutes / cookMinutes: if given (a single total time goes in cookMinutes), else 0.\n"
                + "- notes: tips or serving suggestions, else \"\". Leave out nutrition badges and syns.\n"
                + "- Fix obvious misreadings, but don't invent anything that isn't in the photo.\n"
                + "- If there's no recipe in the photos, reply {\"error\": \"why\"}.";
    }

    /**
     * The recipe in Claude's answer (text that contains one JSON object), with ingredient
     * names tidied to the household's spellings. Throws IllegalArgumentException, with a
     * reason, if there's no recipe in it.
     */
    public static Recipe fromAnswer(String answer, List<String> known) {
        String t = answer == null ? "" : answer;
        int start = t.indexOf('{'), end = t.lastIndexOf('}');
        if (start < 0 || end <= start) throw new IllegalArgumentException("no recipe in Claude's answer");
        Map<String, Object> m = Json.obj(Json.parse(t.substring(start, end + 1)));
        if (m.containsKey("error")) throw new IllegalArgumentException(Json.str(m, "error", "no recipe found"));

        Recipe r = new Recipe();
        r.name = RecipeTextParser.tidyTitle(Json.str(m, "name", "").trim());
        r.serves = Json.integer(m, "serves", 0);
        r.prepMinutes = Json.integer(m, "prepMinutes", 0);
        r.cookMinutes = Json.integer(m, "cookMinutes", 0);
        r.notes = Json.str(m, "notes", "").trim();
        Object ings = m.get("ingredients");
        if (ings instanceof List) {
            for (Object o : (List<?>) ings) {
                Map<String, Object> i = Json.obj(o);
                String name = Json.str(i, "name", "").trim();
                if (name.isEmpty()) continue;
                r.ingredients.add(IngredientBook.of(Json.str(i, "amount", ""), name, Json.str(i, "prep", ""), known));
            }
        }
        Object steps = m.get("method");
        if (steps instanceof List) {
            for (Object o : (List<?>) steps) {
                String s = o == null ? "" : String.valueOf(o).trim();
                if (!s.isEmpty()) r.method.add(s);
            }
        }
        if (r.ingredients.isEmpty() && r.method.isEmpty()) throw new IllegalArgumentException("no recipe found in the photo");
        return r;
    }

    /**
     * Puts what Claude read into the waiting recipe. Only if nobody has checked it
     * meanwhile: then the phone's quick read is replaced, and it's left "to check".
     * Keeps the recipe's id, photos, rating, collections and anything else of the
     * household's. Returns false (and changes nothing but the status) if it was
     * already checked by someone.
     */
    public static boolean merge(Recipe waiting, Recipe read) {
        if (waiting.checked) {
            waiting.aiStatus = Recipe.AI_DONE;
            return false;
        }
        if (!read.name.isEmpty()) waiting.name = read.name;
        if (read.serves > 0) waiting.serves = read.serves;
        if (read.prepMinutes > 0) waiting.prepMinutes = read.prepMinutes;
        if (read.cookMinutes > 0) waiting.cookMinutes = read.cookMinutes;
        if (!read.ingredients.isEmpty()) {
            waiting.ingredients.clear();
            waiting.ingredients.addAll(read.ingredients);
        }
        if (!read.method.isEmpty()) {
            waiting.method.clear();
            waiting.method.addAll(read.method);
        }
        if (!read.notes.isEmpty() && !waiting.notes.contains(read.notes)) {
            waiting.notes = waiting.notes.isEmpty() ? read.notes : waiting.notes + "\n" + read.notes;
        }
        waiting.aiStatus = Recipe.AI_DONE;
        waiting.checked = false;
        return true;
    }
}
