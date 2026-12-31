package com.yorkeskitchen.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Which ingredients a set of recipes have in common, so you can see at a glance that the
 * chilli, the fajitas and the curry all use onions and peppers (less waste, a shorter list).
 *
 * Meat and fish are left out (one recipe being chicken and another beef doesn't matter), and so
 * are the household's staples (salt, oil and so on), which every recipe uses anyway.
 */
public final class SharedIngredients {
    private SharedIngredients() {}

    /** One ingredient and the recipes (ids, in the order given) that use it. */
    public static final class Shared {
        public String name;
        public final List<String> recipeIds = new ArrayList<>();

        Shared(String name) { this.name = name; }
    }

    /**
     * Ingredients used by at least two of {@code recipes}, most shared first (then A to Z).
     * Names are matched loosely, so "onion" and "2 onions, chopped" count as the same thing.
     */
    public static List<Shared> between(List<Recipe> recipes, List<String> staples) {
        Map<String, Shared> byKey = new LinkedHashMap<>();
        for (Recipe r : recipes) {
            for (Ingredient i : r.ingredients) {
                String name = i.name == null ? "" : i.name.trim();
                if (name.isEmpty() || Names.isStaple(name, staples)) continue;
                if (Aisles.MEAT.equals(Aisles.of(name, i.unit))) continue;
                String key = IngredientBook.key(name);
                if (key.isEmpty()) continue;
                String shown = name.toLowerCase(java.util.Locale.ROOT);
                Shared s = byKey.computeIfAbsent(key, k -> new Shared(shown));
                if (shown.length() < s.name.length()) s.name = shown;   // "onion" rather than "onions"
                if (!s.recipeIds.contains(r.id)) s.recipeIds.add(r.id);
            }
        }
        List<Shared> out = new ArrayList<>();
        for (Shared s : byKey.values()) if (s.recipeIds.size() >= 2) out.add(s);
        out.sort((a, b) -> a.recipeIds.size() != b.recipeIds.size()
                ? b.recipeIds.size() - a.recipeIds.size() : a.name.compareTo(b.name));
        return out;
    }

    /** The shared ingredient names one recipe has with the others, for a line under its name. */
    public static List<String> namesFor(String recipeId, List<Shared> shared) {
        List<String> out = new ArrayList<>();
        for (Shared s : shared) if (s.recipeIds.contains(recipeId)) out.add(s.name);
        return out;
    }
}
