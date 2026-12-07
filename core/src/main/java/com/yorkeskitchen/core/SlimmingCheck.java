package com.yorkeskitchen.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * How Slimming World friendly a recipe looks, from its ingredients' food types,
 * with swaps for the ones that aren't free. A rough guide of our own, not official.
 *
 *   GREAT: everything is Free, Speed or a Healthy Extra
 *   NEARLY: one or two easy swaps
 *   SWAPS: three or more, or something hard to swap
 */
public final class SlimmingCheck {
    public static final String GREAT = "great", NEARLY = "nearly", SWAPS = "swaps";

    public String level = GREAT;
    /** Ingredients that aren't free, as written in the recipe. */
    public List<String> notFree = new ArrayList<>();
    /** "olive oil → low-calorie cooking spray" */
    public List<String> swaps = new ArrayList<>();
    public int speedPercent;

    private static final Map<String, String> SWAP = new LinkedHashMap<>();

    static {
        SWAP.put("coconut milk", "reduced-fat coconut milk, or fat-free yogurt stirred in at the end");
        SWAP.put("coconut cream", "fat-free Greek yogurt");
        SWAP.put("double cream", "fat-free Greek yogurt or quark");
        SWAP.put("single cream", "fat-free fromage frais");
        SWAP.put("creme fraiche", "fat-free fromage frais");
        SWAP.put("crème fraîche", "fat-free fromage frais");
        SWAP.put("cream cheese", "quark, or light soft cheese as a Healthy Extra");
        SWAP.put("cream", "fat-free Greek yogurt or quark");
        SWAP.put("olive oil", "low-calorie cooking spray");
        SWAP.put("oil", "low-calorie cooking spray");
        SWAP.put("butter", "low-calorie cooking spray");
        SWAP.put("sugar", "sweetener");
        SWAP.put("honey", "sweetener, or a little honey measured");
        SWAP.put("mayonnaise", "fat-free yogurt with a squeeze of lemon");
        SWAP.put("mayo", "fat-free yogurt with a squeeze of lemon");
        SWAP.put("pesto", "a measured spoon of reduced-fat pesto");
        SWAP.put("breadcrumbs", "crumbs from your Healthy Extra wholemeal bread");
        SWAP.put("flour", "a little cornflour, measured");
        SWAP.put("cornflour", "a little cornflour, measured");
        SWAP.put("bacon", "bacon medallions with the fat cut off");
        SWAP.put("sausage", "reduced-fat sausages");
        SWAP.put("chorizo", "smoked paprika with lean pork for the flavour");
        SWAP.put("chocolate", "low-calorie hot chocolate powder");
        SWAP.put("wine", "stock with a splash of vinegar");
        SWAP.put("ketchup", "passata with a little sweetener and vinegar");
    }

    /** Things that can't really be swapped without changing the dish. */
    private static final String[] HARD = {"pastry", "puff pastry", "nutella", "caramel", "fried in oil", "deep fry"};

    public static SlimmingCheck of(Recipe r, List<String> staples) {
        SlimmingCheck c = new SlimmingCheck();
        c.speedPercent = FoodTypes.speedPercent(r, staples);
        boolean hard = false;
        for (Ingredient i : r.ingredients) {
            String name = i.name.isEmpty() ? i.text : i.name;
            String lower = i.text.toLowerCase(Locale.ROOT);
            for (String h : HARD) if (lower.contains(h)) hard = true;
            if (!FoodTypes.NOT_FREE.equals(FoodTypes.of(i))) continue;
            // spray oil is fine even though "oil" isn't
            if (lower.contains("cooking spray") || lower.contains("frylight") || lower.contains("spray oil")) continue;
            c.notFree.add(name);
            String swap = swapFor(lower);
            if (swap != null) c.swaps.add(name + " → " + swap);
            else hard = true;
        }
        if (c.notFree.isEmpty() && !hard) c.level = GREAT;
        else if (c.notFree.size() <= 2 && !hard) c.level = NEARLY;
        else c.level = SWAPS;
        return c;
    }

    private static String swapFor(String lower) {
        String best = null;
        int bestLen = 0;
        for (Map.Entry<String, String> e : SWAP.entrySet()) {
            if (lower.contains(e.getKey()) && e.getKey().length() > bestLen) {
                best = e.getValue();
                bestLen = e.getKey().length();
            }
        }
        return best;
    }

    /** One line for a badge: "✓ SW-friendly", "Nearly: 1 swap", "⚠ 4 things to swap". */
    public String headline() {
        switch (level) {
            case GREAT: return "✓ SW-friendly · " + speedPercent + "% Speed";
            case NEARLY: return "Nearly SW-friendly · " + notFree.size() + (notFree.size() == 1 ? " swap" : " swaps");
            default: return "⚠ " + Math.max(notFree.size(), 1) + (notFree.size() == 1 ? " thing" : " things") + " to swap";
        }
    }
}
