package com.yorkeskitchen.core;

import java.util.List;
import java.util.Map;

/**
 * Reading a recipe photo with Claude on the household's laptop (pc-reader/pc-reader.ps1).
 * A phone marks a recipe as waiting; when the laptop is on, the script asks Claude Code
 * (signed in with the household's Claude plan) to read the photo and puts Claude's answer
 * on the recipe, marked READ. A phone then fills the recipe in from it (apply), which
 * syncs to the other phones.
 *
 * The script only moves the photo and the answer; turning the answer into a recipe
 * happens here, in plain Java, so it's tested like the rest of the core. The
 * instructions Claude is given are in the script.
 */
public final class ClaudeCard {
    private ClaudeCard() {}

    /**
     * Fills in a recipe the laptop has read (status READ, Claude's answer in aiResult):
     * the answer is turned into ingredients and steps and merged in, or the status says
     * why it couldn't be. Returns true if the recipe changed (save it).
     */
    public static boolean apply(Recipe r, List<String> known) {
        if (!Recipe.AI_READ.equals(r.aiStatus)) return false;
        try {
            merge(r, fromAnswer(r.aiResult, known));
        } catch (IllegalArgumentException e) {
            r.aiStatus = "failed: " + e.getMessage();
        }
        r.aiResult = "";
        return true;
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
