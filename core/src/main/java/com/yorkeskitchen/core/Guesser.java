package com.yorkeskitchen.core;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Suggests a cuisine and main protein for a scanned recipe. The user can always change them. */
public final class Guesser {
    private Guesser() {}

    private static final Map<String, String[]> PROTEIN = new LinkedHashMap<>();
    private static final Map<String, String[]> CUISINE = new LinkedHashMap<>();

    static {
        PROTEIN.put("Seafood", new String[]{"prawn", "shrimp", "scallop", "mussel", "squid", "crab", "lobster"});
        PROTEIN.put("Fish", new String[]{"salmon", "cod", "haddock", "tuna", "basa", "pollock", "mackerel",
                "sea bass", "trout", "fish", "hake", "plaice", "sardine"});
        PROTEIN.put("Chicken", new String[]{"chicken"});
        PROTEIN.put("Turkey", new String[]{"turkey"});
        PROTEIN.put("Lamb", new String[]{"lamb"});
        PROTEIN.put("Pork", new String[]{"pork", "bacon", "gammon", "ham", "sausage", "chorizo", "pancetta"});
        PROTEIN.put("Beef", new String[]{"beef", "steak", "mince", "brisket"});

        CUISINE.put("Indian", new String[]{"curry", "tikka", "masala", "korma", "dhal", "dal", "biryani", "bhuna",
                "jalfrezi", "naan", "balti", "madras", "rogan", "tandoori", "saag", "paneer", "bhaji", "turmeric"});
        CUISINE.put("Thai", new String[]{"thai", "lemongrass", "fish sauce", "pad thai", "green curry",
                "red curry", "massaman", "lime leaves", "coconut"});
        CUISINE.put("Chinese", new String[]{"stir fry", "stir-fry", "soy sauce", "chow mein", "sweet and sour",
                "five spice", "hoisin", "kung pao", "szechuan", "fried rice", "egg fried", "chinese", "oyster sauce"});
        CUISINE.put("Japanese", new String[]{"teriyaki", "katsu", "miso", "ramen", "sushi", "udon", "japanese"});
        CUISINE.put("Mexican", new String[]{"fajita", "taco", "burrito", "enchilada", "chilli con carne", "salsa",
                "nacho", "quesadilla", "tortilla", "mexican", "jalapeno", "refried"});
        CUISINE.put("Italian", new String[]{"pasta", "spaghetti", "lasagne", "lasagna", "risotto", "bolognese",
                "carbonara", "penne", "gnocchi", "pizza", "parmesan", "pesto", "arrabbiata", "tagliatelle",
                "italian", "mozzarella", "linguine", "ragu"});
        CUISINE.put("Middle Eastern", new String[]{"shawarma", "falafel", "kofta", "tagine", "harissa",
                "hummus", "za'atar", "zaatar", "couscous", "sumac"});
        CUISINE.put("Mediterranean", new String[]{"feta", "greek", "souvlaki", "gyros", "paella", "tzatziki",
                "olives", "halloumi"});
        CUISINE.put("American", new String[]{"burger", "bbq", "mac and cheese", "hot dog", "pulled pork",
                "buffalo", "cajun", "sloppy joe", "meatloaf"});
        CUISINE.put("British", new String[]{"shepherd", "cottage pie", "sausage and mash", "roast", "stew",
                "hotpot", "fish and chips", "pie", "full english", "toad in the hole", "casserole", "gravy",
                "yorkshire", "bubble and squeak", "scouse"});
    }

    /** Main protein from the ingredients, picked from the user's own list. "" if none fit. */
    public static String protein(Recipe r, List<String> choices) {
        StringBuilder all = new StringBuilder(r.name.toLowerCase(Locale.ROOT)).append(' ');
        for (Ingredient i : r.ingredients) all.append(i.name.toLowerCase(Locale.ROOT)).append(' ');
        // "fish sauce" and "minced garlic" don't tell us the protein
        String text = all.toString().replace("fish sauce", " ").replace("oyster sauce", " ");
        if (text.contains("quorn")) return pick("Vegetarian", choices);
        for (Map.Entry<String, String[]> e : PROTEIN.entrySet()) {
            for (String k : e.getValue()) {
                if (text.matches("(?s).*\\b" + java.util.regex.Pattern.quote(k) + "(s|es)?\\b.*")) {
                    String p = pick(e.getKey(), choices);
                    if (!p.isEmpty()) return p;
                }
            }
        }
        return pick("Vegetarian", choices);
    }

    /** Best cuisine by keywords in the name (worth more) and ingredients. "" if nothing fits. */
    public static String cuisine(Recipe r, List<String> choices) {
        String name = r.name.toLowerCase(Locale.ROOT);
        StringBuilder ing = new StringBuilder();
        for (Ingredient i : r.ingredients) ing.append(i.text.toLowerCase(Locale.ROOT)).append(' ');
        String ingredients = ing.toString();
        String best = "";
        int bestScore = 0;
        for (Map.Entry<String, String[]> e : CUISINE.entrySet()) {
            int score = 0;
            for (String k : e.getValue()) {
                if (name.contains(k)) score += 3;
                if (ingredients.contains(k)) score += 1;
            }
            if (score > bestScore && !pick(e.getKey(), choices).isEmpty()) {
                bestScore = score;
                best = pick(e.getKey(), choices);
            }
        }
        return best;
    }

    private static String pick(String wanted, List<String> choices) {
        for (String c : choices) if (c.equalsIgnoreCase(wanted)) return c;
        return "";
    }
}
