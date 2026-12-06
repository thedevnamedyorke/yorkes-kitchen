package com.yorkeskitchen.core;

import java.util.ArrayList;
import java.util.List;

/** "What can I make with what's in the fridge and freezer?" */
public final class Kitchen {
    private Kitchen() {}

    public static class Suggestion {
        public Recipe recipe;
        public List<String> have = new ArrayList<>();
        public List<String> missing = new ArrayList<>();

        public int percent() {
            int total = have.size() + missing.size();
            return total == 0 ? 0 : Math.round(100f * have.size() / total);
        }
    }

    /**
     * Recipes ranked by how few things you'd need to buy. Staples are ignored.
     * Only recipes where you have at least one ingredient are returned.
     */
    public static List<Suggestion> whatCanIMake(KitchenData data) {
        List<Suggestion> out = new ArrayList<>();
        for (Recipe r : data.recipes) {
            Suggestion s = new Suggestion();
            s.recipe = r;
            for (Ingredient ing : r.ingredients) {
                String name = ing.name.isEmpty() ? ing.text : ing.name;
                if (Names.isStaple(name, data.settings.staples)) continue;
                if (have(data.pantry, name)) s.have.add(name); else s.missing.add(name);
            }
            if (!s.have.isEmpty()) out.add(s);
        }
        out.sort((a, b) -> {
            if (a.missing.size() != b.missing.size()) return Integer.compare(a.missing.size(), b.missing.size());
            if (a.have.size() != b.have.size()) return Integer.compare(b.have.size(), a.have.size());
            return a.recipe.name.compareToIgnoreCase(b.recipe.name);
        });
        return out;
    }

    public static boolean have(List<PantryItem> pantry, String ingredientName) {
        for (PantryItem p : pantry) if (Names.sameThing(p.name, ingredientName)) return true;
        return false;
    }
}
