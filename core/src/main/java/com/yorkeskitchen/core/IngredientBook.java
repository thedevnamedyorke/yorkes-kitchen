package com.yorkeskitchen.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The household's list of ingredient names, so "onion", "Onions" and "onions chopped"
 * all end up as one ingredient: "onion", with "chopped" kept as how to prepare it.
 *
 * Every ingredient has three parts: the amount ("1", "140g"), the ingredient ("onion")
 * and the prep ("chopped"). It's shown as "1 onion, chopped".
 */
public final class IngredientBook {
    private IngredientBook() {}

    /** Words that say how to prepare an ingredient, not what to buy. */
    private static final Set<String> PREP = new HashSet<>(Arrays.asList(
            "chopped", "diced", "sliced", "finely", "roughly", "thinly", "thickly", "peeled",
            "crushed", "grated", "halved", "quartered", "trimmed", "deseeded", "cubed", "shredded",
            "minced", "torn", "zested", "juiced", "beaten", "drained", "rinsed", "softened",
            "melted", "cut", "into", "wedges", "chunks", "strips", "pieces", "rings", "and",
            "squeezed", "pulled", "blitzed", "mashed", "spiralized", "spiralised", "washed"));

    /** Names where a prep word is part of what you buy: "chopped tomatoes" is a tin. */
    private static final Set<String> PRODUCTS = new HashSet<>(Arrays.asList(
            "chopped tomatoes", "crushed tomatoes", "chopped tomato", "minced beef", "minced pork",
            "minced lamb", "minced turkey", "crushed chillies", "crushed garlic", "grated parmesan",
            "sliced mushrooms", "diced beef", "diced lamb", "diced chicken", "diced pork",
            "sliced bread", "chopped garlic", "pulled pork", "mashed potato"));

    /**
     * Splits prep words off the name: "onions chopped" -> {"onions", "chopped"},
     * "finely sliced red onion" -> {"red onion", "finely sliced"}, while
     * "chopped tomatoes" (a tin) stays as it is.
     */
    public static String[] splitPrep(String name, String note) {
        String n = name.trim().replaceAll("\\s+", " ");
        String extra = "";
        if (n.isEmpty() || PRODUCTS.contains(n.toLowerCase(Locale.ROOT))) return new String[]{n, note};
        List<String> words = new ArrayList<>(Arrays.asList(n.split(" ")));
        // from the end: "onions chopped", "peppers deseeded and sliced"
        List<String> tail = new ArrayList<>();
        while (words.size() > 1 && PREP.contains(words.get(words.size() - 1).toLowerCase(Locale.ROOT))) {
            tail.add(0, words.remove(words.size() - 1));
        }
        // from the start: "finely chopped onion", but not "chopped tomatoes"
        List<String> head = new ArrayList<>();
        while (words.size() > 1 && PREP.contains(words.get(0).toLowerCase(Locale.ROOT))
                && !PRODUCTS.contains(String.join(" ", words).toLowerCase(Locale.ROOT))) {
            head.add(words.remove(0));
        }
        // a lone "and" left at either end isn't prep
        while (!tail.isEmpty() && tail.get(0).equalsIgnoreCase("and")) tail.remove(0);
        while (!head.isEmpty() && head.get(head.size() - 1).equalsIgnoreCase("and")) head.remove(head.size() - 1);
        List<String> prep = new ArrayList<>(head);
        prep.addAll(tail);
        extra = String.join(" ", prep).toLowerCase(Locale.ROOT);
        String rest = String.join(" ", words);
        String allNotes = extra.isEmpty() ? note : note == null || note.isEmpty() ? extra : extra + ", " + note;
        return new String[]{rest, allNotes == null ? "" : allNotes};
    }

    /**
     * Every ingredient name the household uses, most used first. Spellings that are the
     * same thing ("Onions", "onion") count as one, shown the way it's most often written.
     */
    public static List<String> known(KitchenData d) {
        Map<String, Map<String, Integer>> byKey = new LinkedHashMap<>();
        for (Recipe r : d.recipes) {
            for (Ingredient i : r.ingredients) count(byKey, i.name);
        }
        for (PantryItem p : d.pantry) count(byKey, p.name);
        List<String[]> rows = new ArrayList<>();
        Map<String, Integer> totals = new HashMap<>();
        for (Map.Entry<String, Map<String, Integer>> e : byKey.entrySet()) {
            String best = null;
            int bestCount = -1, total = 0;
            for (Map.Entry<String, Integer> s : e.getValue().entrySet()) {
                total += s.getValue();
                if (s.getValue() > bestCount) { best = s.getKey(); bestCount = s.getValue(); }
            }
            rows.add(new String[]{best});
            totals.put(best, total);
        }
        List<String> out = new ArrayList<>();
        for (String[] r : rows) out.add(r[0]);
        out.sort((a, b) -> totals.get(b) - totals.get(a) != 0 ? totals.get(b) - totals.get(a) : a.compareTo(b));
        return out;
    }

    private static void count(Map<String, Map<String, Integer>> byKey, String name) {
        String clean = clean(name);
        String key = key(clean);
        if (key.isEmpty()) return;
        byKey.computeIfAbsent(key, k -> new LinkedHashMap<>()).merge(clean, 1, Integer::sum);
    }

    /** Lower case, single spaces, no stray punctuation. */
    public static String clean(String name) {
        if (name == null) return "";
        return name.toLowerCase(Locale.ROOT).replaceAll("[\\s]+", " ").replaceAll("^[\\s,.;:-]+|[\\s,.;:-]+$", "").trim();
    }

    /** What two spellings must share to be the same ingredient: no plurals, no case. */
    // key() is asked for the same few hundred names over and over (every ingredient is compared
    // with every name the household uses), and working one out takes regular expressions
    private static final java.util.concurrent.ConcurrentHashMap<String, String> KEYS = new java.util.concurrent.ConcurrentHashMap<>();

    static String key(String name) {
        if (name == null) name = "";
        String k = KEYS.get(name);
        if (k != null) return k;
        k = workOutKey(name);
        if (KEYS.size() > 20000) KEYS.clear();   // never grows without end
        KEYS.put(name, k);
        return k;
    }

    private static String workOutKey(String name) {
        List<String> out = new ArrayList<>();
        for (String w : clean(name).replaceAll("[^a-z&\\s]", " ").split("\\s+")) {
            if (!w.isEmpty()) out.add(Names.singular(w));
        }
        return String.join(" ", out);
    }

    /**
     * The household's spelling of this ingredient: an exact match ignoring plurals and
     * case, else a near-miss typo ("tumeric" -> "turmeric"). New ingredients come back
     * cleaned up but otherwise as written.
     */
    public static String tidy(String name, List<String> known) {
        String clean = clean(name);
        String key = key(clean);
        if (key.isEmpty()) return clean;
        for (String k : known) if (key(k).equals(key)) return k;
        String best = null;
        int bestDist = Integer.MAX_VALUE;
        for (String k : known) {
            if (!typo(key, key(k))) continue;
            int d = distance(key, key(k), 2);
            if (d < bestDist) { bestDist = d; best = k; }
        }
        return best != null ? best : clean;
    }

    /** Tidies every ingredient: prep split off, the household's spelling, the line rebuilt. */
    public static void tidy(Recipe r, List<String> known) {
        for (Ingredient i : r.ingredients) tidy(i, known);
    }

    public static void tidy(Ingredient i, List<String> known) {
        if (i.name == null || i.name.isEmpty()) return;
        String[] split = splitPrep(i.name, i.note);
        i.name = tidy(split[0], known);
        i.note = split[1];
        i.text = line(i);
    }

    /** "1 onion, chopped", "140g basmati rice", "salt and black pepper". */
    public static String line(Ingredient i) {
        String amount = IngredientParser.formatAmount(i.quantity, i.unit);
        // "2 onions": a count above one reads as a plural, though the ingredient is "onion"
        String name = i.quantity != null && i.quantity > 1.05 && (i.unit == null || i.unit.isEmpty())
                ? plural(i.name) : i.name;
        String s = (amount.isEmpty() ? "" : amount + " ") + name;
        if (i.note != null && !i.note.isEmpty()) s += ", " + i.note;
        return s.trim();
    }

    /** "onion" -> "onions", "chilli" -> "chillies", "tomato" -> "tomatoes", "egg" -> "eggs". */
    static String plural(String name) {
        if (name == null || name.isEmpty()) return name;
        int cut = name.indexOf(',');
        String n = cut >= 0 ? name.substring(0, cut) : name;
        String rest = cut >= 0 ? name.substring(cut) : "";
        if (n.endsWith("s")) return name;
        String p;
        if (n.matches(".*[^aeiou]y")) p = n.substring(0, n.length() - 1) + "ies";
        else if (n.endsWith("i")) p = n + "es";
        else if (n.endsWith("tomato") || n.endsWith("potato")) p = n + "es";
        else if (n.endsWith("ch") || n.endsWith("sh") || n.endsWith("x")) p = n + "es";
        else p = n + "s";
        return p + rest;
    }

    /** An ingredient from its three parts, as typed in the boxes. */
    public static Ingredient of(String amount, String name, String prep, List<String> known) {
        Ingredient parsed = IngredientParser.parse((amount.trim() + " x").trim());
        Ingredient i = new Ingredient();
        i.quantity = parsed.quantity;
        i.unit = parsed.unit;
        if (i.quantity == null && !amount.trim().isEmpty()) {
            // "a handful", "pinch": keep the words with the name's note
            prep = prep.isEmpty() ? amount.trim() : amount.trim() + ", " + prep;
        }
        i.name = name;
        i.note = prep.trim();
        tidy(i, known);
        return i;
    }

    /** The amount as it goes in the amount box: "140g", "2 tsp", "1". */
    public static String amountText(Ingredient i) {
        return IngredientParser.formatAmount(i.quantity, i.unit);
    }

    /**
     * Spellings that look like the same ingredient, for tidying up: each list has two or
     * more names ("onion", "onions", "brown onion" is not included: that's a different thing).
     */
    public static List<List<String>> lookAlikes(KitchenData d) {
        List<String> names = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Recipe r : d.recipes) for (Ingredient i : r.ingredients) addName(names, seen, i.name);
        for (PantryItem p : d.pantry) addName(names, seen, p.name);
        // each name's key worked out once (it was once per pair, which made Settings slow)
        String[] keys = new String[names.size()];
        for (int i = 0; i < keys.length; i++) keys[i] = key(names.get(i));
        // only names whose keys start with the same letter can be look-alikes (see typo),
        // so each name is only compared with others in its letter's bucket
        Map<Character, List<Integer>> byLetter = new HashMap<>();
        for (int i = 0; i < keys.length; i++) {
            char first = keys[i].isEmpty() ? ' ' : keys[i].charAt(0);
            byLetter.computeIfAbsent(first, k -> new ArrayList<>()).add(i);
        }
        List<List<String>> groups = new ArrayList<>();
        boolean[] used = new boolean[names.size()];
        for (int a = 0; a < names.size(); a++) {
            if (used[a]) continue;
            List<String> g = new ArrayList<>();
            g.add(names.get(a));
            String ka = keys[a];
            for (int b : byLetter.get(ka.isEmpty() ? ' ' : ka.charAt(0))) {
                if (b <= a || used[b]) continue;
                String kb = keys[b];
                if (ka.equals(kb) || typo(ka, kb)) {
                    g.add(names.get(b));
                    used[b] = true;
                }
            }
            if (g.size() > 1) groups.add(g);
        }
        return groups;
    }

    private static void addName(List<String> names, Set<String> seen, String name) {
        if (name == null || name.trim().isEmpty()) return;
        String n = name.trim();
        if (seen.add(n)) names.add(n);
    }

    /** Renames an ingredient in every recipe and the kitchen. Returns how many were changed. */
    public static int rename(KitchenData d, List<String> from, String to) {
        int n = 0;
        for (Recipe r : d.recipes) {
            for (Ingredient i : r.ingredients) {
                if (from.contains(i.name) && !i.name.equals(to)) {
                    i.name = to;
                    i.text = line(i);
                    n++;
                }
            }
        }
        for (PantryItem p : d.pantry) {
            if (from.contains(p.name) && !p.name.equals(to)) {
                p.name = to;
                n++;
            }
        }
        return n;
    }

    /**
     * A likely misspelling of the same word: same first letter, long enough that a slip of
     * one letter (or two in long names) can't be a different food. "tomato" and "potato" are
     * not typos of each other; "tumeric" and "turmeric" are.
     */
    static boolean typo(String a, String b) {
        if (a.isEmpty() || b.isEmpty() || a.charAt(0) != b.charAt(0)) return false;
        int shorter = Math.min(a.length(), b.length());
        int allowed = shorter >= 10 ? 2 : shorter >= 7 ? 1 : 0;
        return allowed > 0 && distance(a, b, allowed) <= allowed;
    }

    /** Letters to change to get from one word to the other, stopping early past {@code max}. */
    static int distance(String a, String b, int max) {
        if (Math.abs(a.length() - b.length()) > max) return max + 1;
        int[] prev = new int[b.length() + 1], cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            int rowMin = cur[0];
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
                rowMin = Math.min(rowMin, cur[j]);
            }
            if (rowMin > max) return max + 1;
            int[] t = prev; prev = cur; cur = t;
        }
        return prev[b.length()];
    }
}
