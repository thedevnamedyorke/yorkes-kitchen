package com.yorkeskitchen.core;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Picks the artwork for a recipe that has no photo of the finished dish yet:
 * a food emoji from the name (or protein) and one of a set of colour pairs,
 * chosen from the cuisine so similar dishes look alike.
 */
public final class RecipeLook {
    private RecipeLook() {}

    /** Colour pairs (top-left to bottom-right), as 0xRRGGBB. */
    public static final int[][] PALETTES = {
            {0xFF8A5B, 0xE8335E}, // raspberry
            {0xFFD36B, 0xFF6B3D}, // mango
            {0x7CE0A0, 0x1FA39A}, // mint
            {0x4FD1C5, 0x1E5FC8}, // ocean
            {0xB59CFF, 0x5B45D6}, // grape
            {0xF6A6C1, 0xB83280}, // berry
            {0xC6E36A, 0x2E8B57}, // herb
            {0xFFB88C, 0xB4472B}, // paprika
    };

    private static final Map<String, String> DISH = new LinkedHashMap<>();
    private static final Map<String, String> PROTEIN = new LinkedHashMap<>();

    static {
        // most specific first
        dish("🍕", "pizza");
        dish("🍔", "burger");
        dish("🌮", "taco", "fajita", "burrito", "enchilada", "quesadilla", "nacho");
        dish("🍣", "sushi");
        dish("🍜", "noodle", "chow mein", "ramen", "pad thai", "udon", "stir fry", "stir-fry", "pho");
        dish("🍝", "pasta", "spaghetti", "bolognese", "lasagne", "lasagna", "carbonara", "penne",
                "tagliatelle", "linguine", "macaroni", "gnocchi", "ragu");
        dish("🍛", "curry", "tikka", "masala", "korma", "dhal", "dal", "biryani", "bhuna", "jalfrezi",
                "madras", "balti", "katsu");
        dish("🍲", "soup", "broth", "chowder");
        dish("🥘", "stew", "casserole", "hotpot", "chilli", "chili", "tagine", "goulash", "paella");
        dish("🥧", "pie", "quiche");
        dish("🥗", "salad");
        dish("🍳", "omelette", "frittata", "egg", "shakshuka", "breakfast");
        dish("🥪", "sandwich", "wrap", "toastie", "panini");
        dish("🍚", "rice", "risotto");
        dish("🥔", "jacket potato", "mash", "chips", "wedges");
        dish("🍰", "cake", "dessert", "cheesecake", "trifle", "pudding");

        PROTEIN.put("chicken", "🍗");
        PROTEIN.put("beef", "🥩");
        PROTEIN.put("steak", "🥩");
        PROTEIN.put("pork", "🥓");
        PROTEIN.put("bacon", "🥓");
        PROTEIN.put("sausage", "🌭");
        PROTEIN.put("lamb", "🍖");
        PROTEIN.put("turkey", "🍗");
        PROTEIN.put("fish", "🐟");
        PROTEIN.put("salmon", "🐟");
        PROTEIN.put("seafood", "🍤");
        PROTEIN.put("prawn", "🍤");
        PROTEIN.put("vegetarian", "🥦");
        PROTEIN.put("vegan", "🥕");
    }

    private static void dish(String emoji, String... words) {
        for (String w : words) DISH.put(w, emoji);
    }

    public static String emoji(Recipe r) {
        String name = " " + r.name.toLowerCase(Locale.ROOT) + " ";
        for (Map.Entry<String, String> e : DISH.entrySet()) {
            if (name.matches("(?s).*\\b" + java.util.regex.Pattern.quote(e.getKey()) + "(s|es)?\\b.*")) return e.getValue();
        }
        for (Map.Entry<String, String> e : PROTEIN.entrySet()) {
            if (name.contains(e.getKey())) return e.getValue();
        }
        String p = PROTEIN.get(r.protein.toLowerCase(Locale.ROOT));
        return p != null ? p : "🍽️";
    }

    /** Same cuisine, same colours; no cuisine, decided by the name. */
    public static int[] palette(Recipe r) {
        String key = r.cuisine.isEmpty() ? r.name : r.cuisine;
        int h = key.toLowerCase(Locale.ROOT).hashCode();
        return PALETTES[Math.floorMod(h, PALETTES.length)];
    }
}
