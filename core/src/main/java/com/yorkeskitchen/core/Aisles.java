package com.yorkeskitchen.core;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Which part of the shop an ingredient is in, so the shopping list follows the aisles. */
public final class Aisles {
    public static final String VEG = "Fruit & veg";
    public static final String MEAT = "Meat & fish";
    public static final String DAIRY = "Dairy & eggs";
    public static final String BAKERY = "Bread & wraps";
    public static final String TINS = "Tins & jars";
    public static final String DRY = "Pasta, rice & dried";
    public static final String SAUCES = "Herbs, spices & sauces";
    public static final String FROZEN = "Frozen";
    public static final String OTHER = "Everything else";

    /** Order on the shopping list. */
    public static final List<String> ORDER = Arrays.asList(VEG, MEAT, DAIRY, BAKERY, DRY, TINS, SAUCES, FROZEN, OTHER);

    private static final Map<String, String> WORDS = new LinkedHashMap<>();

    static {
        put(FROZEN, "frozen");
        put(TINS, "tinned", "chopped tomatoes", "passata", "baked beans", "kidney beans", "black beans",
                "butter beans", "cannellini", "chickpea", "coconut milk", "sweetcorn", "tuna", "jar");
        put(SAUCES, "stock", "powder", "paste", "sauce", "vinegar", "oil", "ketchup", "mustard", "honey",
                "sweetener", "seasoning", "spice", "paprika", "cumin", "turmeric", "garam masala", "oregano",
                "mixed herbs", "dried", "cinnamon", "chilli flakes", "worcestershire", "puree", "mayonnaise",
                "salt", "pepper sauce", "sugar", "gravy", "bay lea");
        put(DRY, "pasta", "spaghetti", "penne", "fusilli", "tagliatelle", "lasagne sheets", "noodle", "rice",
                "couscous", "quinoa", "lentil", "split pea", "oats", "flour", "cornflour", "breadcrumbs", "nuts",
                "seeds", "almonds");
        put(BAKERY, "bread", "wrap", "tortilla", "pitta", "naan", "roll", "bagel", "baguette");
        put(DAIRY, "milk", "cheese", "cheddar", "mozzarella", "parmesan", "feta", "halloumi", "yogurt",
                "yoghurt", "quark", "fromage frais", "butter", "cream", "creme fraiche", "egg");
        put(MEAT, "chicken", "turkey", "beef", "pork", "lamb", "steak", "mince", "ham", "gammon", "bacon",
                "sausage", "chorizo", "fish", "salmon", "cod", "haddock", "prawn", "basa", "pollock", "mackerel",
                "sea bass", "trout", "quorn");
        put(VEG, "onion", "shallot", "garlic", "pepper", "tomato", "mushroom", "carrot", "courgette", "aubergine",
                "broccoli", "cauliflower", "spinach", "kale", "cabbage", "leek", "celery", "cucumber", "lettuce",
                "rocket", "salad", "beans", "mangetout", "sugar snap", "asparagus", "squash", "swede", "turnip",
                "beansprouts", "pak choi", "chilli", "coriander", "basil", "parsley", "mint", "ginger", "apple",
                "berries", "strawberr", "raspberr", "blueberr", "orange", "melon", "banana", "lemon", "lime",
                "potato", "radish", "beetroot", "fennel", "avocado", "peas", "sprouts", "herbs");
    }

    private static void put(String aisle, String... words) {
        for (String w : words) WORDS.putIfAbsent(w, aisle);
    }

    /** Best guess from the name; {@code unit} "tin" or "jar" means tins & jars. */
    public static String of(String name, String unit) {
        if ("tin".equals(unit) || "jar".equals(unit)) return TINS;
        String n = " " + name.toLowerCase(Locale.ROOT) + " ";
        String best = OTHER;
        int bestLen = 0;
        if (n.contains("frozen")) return FROZEN;
        // "chicken stock", "curry paste", "soy sauce" are with the sauces, whatever they're made of
        if (n.matches("(?s).*\\b(stock|sauce|powder|paste|seasoning|gravy)\\b.*")) return SAUCES;
        for (Map.Entry<String, String> e : WORDS.entrySet()) {
            String w = e.getKey();
            if (w.length() > bestLen && n.matches("(?s).*\\b" + java.util.regex.Pattern.quote(w) + ".*")) {
                best = e.getValue();
                bestLen = w.length();
            }
        }
        return best;
    }
}
