package com.yorkeskitchen.core;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Everything the app stores. Saved as one JSON file. */
public class KitchenData {
    public static final int FORMAT_VERSION = 1;

    public List<Recipe> recipes = new ArrayList<>();
    public WeekPlan plan;
    public List<HistoryEntry> history = new ArrayList<>();
    public List<PantryItem> pantry = new ArrayList<>();
    public List<PreparedMeal> prepared = new ArrayList<>();
    /** Shopping list lines ticked off, by key. */
    public Set<String> shoppingTicked = new LinkedHashSet<>();
    public Settings settings = new Settings();
    /** Your pricing fixes, by normalised ingredient name. Shared with the household. */
    public java.util.Map<String, PriceOverride> priceOverrides = new java.util.LinkedHashMap<>();

    public Recipe recipe(String id) {
        for (Recipe r : recipes) if (r.id.equals(id)) return r;
        return null;
    }

    public List<Recipe> planRecipes() {
        List<Recipe> out = new ArrayList<>();
        if (plan == null) return out;
        for (PlannedMeal m : plan.meals) {
            Recipe r = recipe(m.recipeId);
            if (r != null) out.add(r);
        }
        return out;
    }

    /** Most recent date this recipe was cooked, or null. */
    public String lastCooked(String recipeId) {
        String best = null;
        for (HistoryEntry h : history) {
            if (h.recipeId.equals(recipeId) && (best == null || h.date.compareTo(best) > 0)) best = h.date;
        }
        return best;
    }

    public int timesCooked(String recipeId) {
        int n = 0;
        for (HistoryEntry h : history) if (h.recipeId.equals(recipeId)) n++;
        return n;
    }
}
