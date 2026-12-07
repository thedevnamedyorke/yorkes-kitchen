package com.yorkeskitchen.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Adds up the ingredients of the planned meals and marks what you already have. */
public final class ShoppingList {
    private ShoppingList() {}

    public static List<ShoppingItem> build(KitchenData data) {
        List<Recipe> recipes = new ArrayList<>();
        if (data.plan != null) {
            for (PlannedMeal m : data.plan.meals) {
                if (m.isCooked()) continue;
                Recipe r = data.recipe(m.recipeId);
                // scaled to the people eating, doubled for batch cooking
                if (r != null) recipes.add(Portions.scaled(r, Portions.factor(r, m, data.settings)));
            }
        }
        return build(recipes, data.pantry, data.settings);
    }

    public static List<ShoppingItem> build(List<Recipe> recipes, List<PantryItem> pantry, Settings settings) {
        Map<String, ShoppingItem> byKey = new LinkedHashMap<>();
        Map<String, Map<String, Double>> totals = new LinkedHashMap<>();
        for (Recipe r : recipes) {
            for (Ingredient ing : r.ingredients) {
                String name = ing.name.isEmpty() ? ing.text : ing.name;
                if (name.trim().isEmpty() || Names.isStaple(name, settings.staples)) continue;
                String key = Names.normalise(name);
                if (key.isEmpty()) continue;
                ShoppingItem item = byKey.get(key);
                if (item == null) {
                    item = new ShoppingItem();
                    item.key = key;
                    item.name = name.trim();
                    item.aisle = Aisles.of(name, ing.unit);
                    byKey.put(key, item);
                    totals.put(key, new LinkedHashMap<>());
                }
                if (!item.recipes.contains(r.name)) item.recipes.add(r.name);
                if (ing.quantity != null) {
                    String unit = baseUnit(ing.unit);
                    double q = ing.quantity * factor(ing.unit);
                    totals.get(key).merge(unit, q, Double::sum);
                }
            }
        }
        List<ShoppingItem> out = new ArrayList<>();
        for (ShoppingItem item : byKey.values()) {
            List<String> parts = new ArrayList<>();
            for (Map.Entry<String, Double> e : totals.get(item.key).entrySet()) {
                parts.add(prettyAmount(e.getValue(), e.getKey()));
            }
            if (!parts.isEmpty()) {
                item.amount = parts.get(0);
                item.extras.addAll(parts.subList(1, parts.size()));
            }
            for (PantryItem p : pantry) {
                if (Names.sameThing(p.name, item.name)) {
                    item.owned = true;
                    item.ownedWhere = p.location + (p.amount.isEmpty() ? "" : " (" + p.amount + ")");
                    break;
                }
            }
            out.add(item);
        }
        // follow the shop: fruit & veg first, frozen last
        out.sort((a, b) -> Integer.compare(Aisles.ORDER.indexOf(a.aisle), Aisles.ORDER.indexOf(b.aisle)));
        return out;
    }

    /** Plain text for pasting into a supermarket app or a message. */
    public static String toText(List<ShoppingItem> items, java.util.Set<String> ticked, String header) {
        StringBuilder sb = new StringBuilder();
        if (header != null && !header.isEmpty()) sb.append(header).append("\n");
        String aisle = null;
        for (ShoppingItem i : items) {
            if (i.owned || ticked.contains(i.key)) continue;
            if (!i.aisle.equals(aisle)) {
                aisle = i.aisle;
                sb.append('\n').append(aisle).append('\n');
            }
            sb.append("• ").append(i.display()).append('\n');
        }
        return sb.toString().trim();
    }

    static String baseUnit(String unit) {
        if (unit.equals("kg")) return "g";
        if (unit.equals("l")) return "ml";
        return unit;
    }

    static double factor(String unit) {
        return unit.equals("kg") || unit.equals("l") ? 1000.0 : 1.0;
    }

    static String prettyAmount(double q, String unit) {
        if (unit.equals("g") && q >= 1000) return IngredientParser.formatAmount(q / 1000.0, "kg");
        if (unit.equals("ml") && q >= 1000) return IngredientParser.formatAmount(q / 1000.0, "l");
        return IngredientParser.formatAmount(q, unit);
    }
}
