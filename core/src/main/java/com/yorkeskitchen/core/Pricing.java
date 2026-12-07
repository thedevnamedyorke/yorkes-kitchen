package com.yorkeskitchen.core;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Rough cost of a recipe from the prices you've paid (shared by Trolley Trends).
 * Each ingredient is matched to a product you've bought, and costed by how much of
 * the pack the recipe uses. Ingredients with no match are left out and the result
 * says how many were priced, so it's always "about".
 */
public final class Pricing {
    private Pricing() {}

    /** A product you've bought and its average price per item. */
    public static class Price {
        public String product = "";
        public int pence;
        public int times;
        public String lastBought = "";

        public Price() {}

        public Price(String product, int pence, int times) {
            this.product = product;
            this.pence = pence;
            this.times = times;
        }
    }

    public static class Cost {
        public int pence;
        public int priced;
        public int total;
        public int serves;

        public boolean any() { return priced > 0; }

        public int perServing() { return serves > 0 ? Math.round((float) pence / serves) : 0; }

        /** "About £3.40 · 85p a portion" plus "(6 of 8 priced)" when some are missing. */
        public String describe() {
            if (!any()) return "";
            StringBuilder sb = new StringBuilder("About ").append(money(pence));
            if (serves > 0) sb.append(" · ").append(money(perServing())).append(" a portion");
            if (priced < total) sb.append(" (").append(priced).append(" of ").append(total).append(" priced)");
            return sb.toString();
        }
    }

    /** 340 -> "£3.40", 85 -> "85p" */
    public static String money(int pence) {
        if (pence < 100) return pence + "p";
        return String.format(Locale.UK, "£%d.%02d", pence / 100, pence % 100);
    }

    // ---------- pack sizes ----------

    private static final Pattern MULTI = Pattern.compile("(\\d+)\\s*x\\s*(\\d+(?:\\.\\d+)?)\\s*(kg|g|ml|l|ltr|litre)\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern SIZE = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(kg|g|ml|cl|l|ltr|litre|litres)\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern COUNT = Pattern.compile("(\\d+)\\s*(?:pack|pk|x)\\b|\\bx\\s*(\\d+)\\b",
            Pattern.CASE_INSENSITIVE);

    /** Grams or millilitres in a pack ("Chopped Tomatoes 4 x 400G" -> 1600), or 0 if not given. */
    public static double packAmount(String product) {
        Matcher m = MULTI.matcher(product);
        if (m.find()) return Integer.parseInt(m.group(1)) * toBase(Double.parseDouble(m.group(2)), m.group(3));
        m = SIZE.matcher(product);
        if (m.find()) return toBase(Double.parseDouble(m.group(1)), m.group(2));
        return 0;
    }

    /** Items in a pack ("Free Range Eggs 6 Pack" -> 6), or 0 if not given. */
    public static int packCount(String product) {
        Matcher m = COUNT.matcher(product);
        if (m.find()) return Integer.parseInt(m.group(1) != null ? m.group(1) : m.group(2));
        return 0;
    }

    private static double toBase(double v, String unit) {
        switch (unit.toLowerCase(Locale.ROOT)) {
            case "kg": case "l": case "ltr": case "litre": case "litres": return v * 1000;
            case "cl": return v * 10;
            default: return v;
        }
    }

    /** Grams/ml for an ingredient amount, or 0 if it isn't a weight or volume. */
    static double needed(Ingredient i) {
        if (i.quantity == null) return 0;
        switch (i.unit) {
            case "g": case "ml": return i.quantity;
            case "kg": case "l": return i.quantity * 1000;
            case "tsp": return i.quantity * 5;
            case "tbsp": return i.quantity * 15;
            case "cup": return i.quantity * 240;
            case "oz": return i.quantity * 28;
            case "lb": return i.quantity * 454;
            case "clove": return i.quantity * 5;
            case "pinch": return i.quantity * 0.5;
            case "handful": return i.quantity * 30;
            case "slice": return i.quantity * 35;
            case "rasher": return i.quantity * 25;
            default: return 0;
        }
    }

    /** Rough weight of one of something, for "2 onions" against "Onions 1kg". */
    private static final Map<String, Integer> EACH_GRAMS = new HashMap<>();

    static {
        String[] pairs = {"onion:150", "red onion:150", "garlic:5", "pepper:160", "carrot:80", "potato:200",
                "sweet potato:250", "tomato:90", "courgette:200", "aubergine:250", "lemon:100", "lime:70",
                "egg:60", "chicken breast:150", "chicken thigh:100", "salmon fillet:120", "cod fillet:130",
                "mushroom:20", "leek:200", "apple:150", "banana:120", "avocado:170", "chilli:15",
                "spring onion:15", "cucumber:300", "broccoli:350", "cauliflower:600", "sausage:60",
                "steak:225", "pork chop:180", "tortilla:60", "wrap:60", "pitta:60", "bread roll:70"};
        for (String p : pairs) {
            String[] kv = p.split(":");
            EACH_GRAMS.put(kv[0], Integer.parseInt(kv[1]));
        }
    }

    static int eachGrams(String ingredientName) {
        String n = Names.normalise(ingredientName);
        int best = 100, bestLen = 0;
        for (Map.Entry<String, Integer> e : EACH_GRAMS.entrySet()) {
            if (n.contains(e.getKey()) && e.getKey().length() > bestLen) {
                best = e.getValue();
                bestLen = e.getKey().length();
            }
        }
        return best;
    }

    // ---------- matching ----------

    /** Shop and range names that say nothing about what the product is. */
    private static final List<String> SHOP_WORDS = java.util.Arrays.asList(
            "tesco", "sainsbury", "sainsburys", "asda", "morrison", "morrisons", "waitrose", "aldi", "lidl",
            "iceland", "ocado", "co", "op", "m", "s", "by", "finest", "taste", "difference", "extra", "special",
            "essential", "stockwell", "hubbard", "everyday", "value", "british", "organic", "premium", "loose",
            "pack", "pk", "multipack", "approx");

    /** Words about the shape or part, not what to buy: "garlic cloves" is bought as "garlic". */
    private static final List<String> FORM_WORDS = java.util.Arrays.asList(
            "clove", "bulb", "sprig", "stalk", "stick", "leaf", "leave", "piece", "chunk", "wedge", "zest",
            "juice", "knob", "head", "floret", "ring", "strip", "cube", "dice", "thigh fillet");

    /** The words of an ingredient that a product has to contain. */
    public static List<String> matchWords(String ingredientName) {
        List<String> want = new java.util.ArrayList<>(Names.tokens(ingredientName));
        List<String> trimmed = new java.util.ArrayList<>(want);
        trimmed.removeAll(FORM_WORDS);
        return trimmed.isEmpty() ? want : trimmed;
    }

    /** Products ranked by how well they fit the ingredient, best first (for choosing by hand). */
    public static List<Price> candidates(String ingredientName, List<Price> prices) {
        List<String> want = matchWords(ingredientName);
        List<Price> out = new java.util.ArrayList<>(prices);
        java.util.Map<Price, Integer> score = new java.util.HashMap<>();
        for (Price p : prices) {
            List<String> have = Names.tokens(p.product);
            int hits = 0;
            for (String w : want) if (have.contains(w)) hits++;
            score.put(p, hits);
        }
        out.sort((a, b) -> score.get(b) != score.get(a).intValue() ? score.get(b) - score.get(a)
                : a.product.compareToIgnoreCase(b.product));
        return out;
    }

    /** The product that best matches the ingredient, or null. Every word of the ingredient must be in it. */
    public static Price match(String ingredientName, List<Price> prices) {
        List<String> want = matchWords(ingredientName);
        if (want.isEmpty()) return null;
        Price best = null;
        double bestScore = 0;
        for (Price p : prices) {
            List<String> have = new java.util.ArrayList<>(Names.tokens(p.product));
            have.removeAll(SHOP_WORDS);
            if (have.isEmpty() || !have.containsAll(want)) continue;
            // fewer extra words is a closer match ("chopped tomatoes" over "tomato & basil soup")
            double score = (double) want.size() / have.size() + Math.min(p.times, 20) / 1000.0;
            if (score > bestScore) {
                bestScore = score;
                best = p;
            }
        }
        return best;
    }

    /** What the ingredient costs out of the pack it matched. */
    static double costOf(Ingredient i, Price p) {
        double pack = packAmount(p.product);
        int count = packCount(p.product);
        double need = needed(i);
        String name = i.name.isEmpty() ? i.text : i.name;

        if (isPackUnit(i.unit)) return (i.quantity == null ? 1 : i.quantity) * p.pence;
        if (need > 0 && pack > 0) return p.pence * Math.min(need / pack, 50);
        if (i.quantity != null && i.unit.isEmpty()) {
            if (count > 0) return p.pence * i.quantity / count;
            if (pack > 0) return p.pence * Math.min(i.quantity * eachGrams(name) / pack, 50);
            return p.pence * i.quantity; // sold loose, priced each
        }
        // "salt to taste", "a splash of milk": a small share of the pack
        return p.pence * 0.1;
    }

    private static boolean isPackUnit(String unit) {
        switch (unit) {
            case "tin": case "pack": case "jar": case "bag": case "pot": case "bottle": case "sachet": case "bunch":
                return true;
            default:
                return false;
        }
    }

    /** One ingredient's share of the cost, for showing next to it. */
    public static class Line {
        public Ingredient ingredient;
        /** The product it was matched to, or null if not priced. */
        public Price product;
        public int pence;
        /** Salt, oil and the like: always in the cupboard, so not priced. */
        public boolean staple;
        /** Normalised ingredient name, the key for PriceOverride. */
        public String key = "";
        /** You set this one by hand. */
        public boolean manual;
        /** You chose not to price it. */
        public boolean skipped;

        public boolean priced() { return product != null; }
    }

    /** Every ingredient with its price, in recipe order. */
    public static List<Line> breakdown(Recipe r, List<Price> prices, List<String> staples) {
        return breakdown(r, prices, staples, null);
    }

    /** Same, using your own fixes first (see PriceOverride). */
    public static List<Line> breakdown(Recipe r, List<Price> prices, List<String> staples,
                                       Map<String, PriceOverride> overrides) {
        List<Line> out = new java.util.ArrayList<>();
        for (Ingredient i : r.ingredients) {
            Line l = new Line();
            l.ingredient = i;
            String name = i.name.isEmpty() ? i.text : i.name;
            l.key = Names.normalise(name);
            l.staple = Names.isStaple(name, staples);
            PriceOverride o = overrides == null ? null : overrides.get(l.key);
            if (o != null) {
                l.manual = true;
                if (o.ignore) {
                    l.skipped = true;
                } else if (!o.product.isEmpty()) {
                    l.product = byName(o.product, prices);
                } else if (o.pence > 0) {
                    l.product = ownPrice(o);
                }
            } else if (!l.staple && prices != null) {
                l.product = match(name, prices);
            }
            if (l.product != null) l.pence = (int) Math.round(costOf(i, l.product));
            out.add(l);
        }
        return out;
    }

    private static Price byName(String product, List<Price> prices) {
        if (prices == null) return null;
        for (Price p : prices) if (p.product.equalsIgnoreCase(product)) return p;
        return null;
    }

    /** Your own price as a product, so pack sizes work the same way: "500g" or "4" items. */
    static Price ownPrice(PriceOverride o) {
        String pack = o.pack.trim();
        String product = pack.matches("\\d+") ? "Your price " + pack + " pack" : "Your price " + pack;
        return new Price(product.trim(), o.pence, 0);
    }

    public static Cost cost(Recipe r, List<Price> prices, List<String> staples) {
        return cost(r, prices, staples, null);
    }

    public static Cost cost(Recipe r, List<Price> prices, List<String> staples, Map<String, PriceOverride> overrides) {
        Cost c = new Cost();
        c.serves = r.serves;
        boolean own = overrides != null && !overrides.isEmpty();
        if ((prices == null || prices.isEmpty()) && !own) return c;
        for (Line l : breakdown(r, prices, staples, overrides)) {
            if ((l.staple && !l.priced()) || l.skipped) continue;
            c.total++;
            if (!l.priced()) continue;
            c.priced++;
            c.pence += l.pence;
        }
        return c;
    }
}
