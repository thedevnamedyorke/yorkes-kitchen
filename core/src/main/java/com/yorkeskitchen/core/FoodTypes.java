package com.yorkeskitchen.core;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Slimming World food types for ingredients: Speed, Free, Healthy Extra or not free.
 * A best guess from the name; you can change any of them when adding a recipe.
 * These lists are our own rough guide, not an official one.
 */
public final class FoodTypes {
    public static final String SPEED = "speed";
    public static final String FREE = "free";
    public static final String EXTRA = "extra";
    public static final String NOT_FREE = "notfree";

    /** In the order shown when choosing. */
    public static final String[] ALL = {SPEED, FREE, EXTRA, NOT_FREE};

    private FoodTypes() {}

    public static String label(String type) {
        switch (type) {
            case SPEED: return "Speed";
            case FREE: return "Free";
            case EXTRA: return "Healthy Extra";
            case NOT_FREE: return "Not free";
            default: return "Not set";
        }
    }

    /** One or two letters for small badges. */
    public static String badge(String type) {
        switch (type) {
            case SPEED: return "S";
            case FREE: return "F";
            case EXTRA: return "HE";
            case NOT_FREE: return "!";
            default: return "";
        }
    }

    // Checked in this order, so "coconut milk" is found before "milk".
    private static final Map<String, String> WORDS = new LinkedHashMap<>();

    static {
        put(NOT_FREE, "coconut milk", "coconut cream", "cream cheese", "double cream", "single cream",
                "creme fraiche", "crème fraîche", "olive oil", "oil", "butter", "sugar", "honey", "mayonnaise",
                "mayo", "chocolate", "wine", "beer", "cornflour", "flour", "breadcrumbs", "pesto", "ketchup",
                "bbq sauce", "sweet chilli sauce", "chorizo", "sausage", "bacon", "full fat", "cream");
        put(EXTRA, "cheddar", "mozzarella", "parmesan", "feta", "halloumi", "cheese", "milk", "wholemeal bread",
                "bread", "wrap", "tortilla", "pitta", "oats", "porridge", "weetabix", "nuts", "seeds", "almonds");
        put(FREE, "fat free", "quark", "fromage frais", "egg", "chicken", "turkey", "beef", "pork", "lamb",
                "steak", "mince", "ham", "gammon", "fish", "salmon", "cod", "haddock", "tuna", "prawn", "basa",
                "pollock", "mackerel", "pasta", "spaghetti", "penne", "noodle", "rice", "couscous", "quinoa",
                "potato", "sweet potato", "baked beans", "kidney beans", "black beans", "butter beans",
                "cannellini", "chickpea", "lentil", "split pea", "peas", "sweetcorn", "banana", "stock",
                "soy sauce", "worcestershire", "vinegar", "mustard", "tomato puree", "passata", "quorn",
                "herbs", "spice", "paprika", "cumin", "coriander seed", "turmeric", "garam masala",
                "curry powder", "chilli powder", "ginger", "lemon juice", "lime juice", "sweetener");
        put(SPEED, "onion", "shallot", "spring onion", "garlic", "red pepper", "green pepper", "yellow pepper",
                "orange pepper", "bell pepper", "peppers", "tomato", "chopped tomatoes", "mushroom", "carrot",
                "courgette", "aubergine", "broccoli", "cauliflower", "spinach", "kale", "cabbage", "leek",
                "celery", "cucumber", "lettuce", "rocket", "salad", "green beans", "runner beans", "mangetout",
                "sugar snap", "asparagus", "butternut squash", "squash", "swede", "turnip", "beansprouts",
                "pak choi", "chilli", "fresh coriander", "basil", "parsley", "apple", "berries", "strawberr",
                "raspberr", "blueberr", "orange", "melon", "grapefruit", "pineapple", "mango", "lemon", "lime",
                "radish", "beetroot", "fennel", "okra", "sprouts", "artichoke", "watercress", "red cabbage");
    }

    private static void put(String type, String... words) {
        for (String w : words) WORDS.put(w, type);
    }

    /** Best guess, or "" if we can't tell. The longest matching word wins. */
    public static String guess(String ingredientName) {
        String n = " " + ingredientName.toLowerCase(Locale.ROOT) + " ";
        String best = "";
        int bestLen = 0;
        for (Map.Entry<String, String> e : WORDS.entrySet()) {
            String w = e.getKey();
            if (w.length() > bestLen && n.matches("(?s).*\\b" + java.util.regex.Pattern.quote(w) + ".*")) {
                best = e.getValue();
                bestLen = w.length();
            }
        }
        return best;
    }

    /** The ingredient's type: what was chosen, or else the guess. */
    public static String of(Ingredient i) {
        if (!i.foodType.isEmpty()) return i.foodType;
        return guess(i.name.isEmpty() ? i.text : i.name);
    }

    /** Percentage of a recipe's ingredients (staples left out) that are Speed foods. */
    public static int speedPercent(Recipe r, List<String> staples) {
        int speed = 0, total = 0;
        for (Ingredient i : r.ingredients) {
            String name = i.name.isEmpty() ? i.text : i.name;
            if (Names.isStaple(name, staples)) continue;
            total++;
            if (SPEED.equals(of(i))) speed++;
        }
        return total == 0 ? 0 : Math.round(100f * speed / total);
    }

    /** Counts per type for a recipe, e.g. for "5 Speed · 3 Free · 1 Healthy Extra". */
    public static Map<String, Integer> counts(Recipe r, List<String> staples) {
        Map<String, Integer> out = new LinkedHashMap<>();
        for (String t : ALL) out.put(t, 0);
        for (Ingredient i : r.ingredients) {
            String name = i.name.isEmpty() ? i.text : i.name;
            if (Names.isStaple(name, staples)) continue;
            String t = of(i);
            if (out.containsKey(t)) out.put(t, out.get(t) + 1);
        }
        return out;
    }
}
