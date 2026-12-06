package com.yorkeskitchen.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Makes ingredient names comparable: "2 Large Tomatoes, chopped" and "tomato" both
 * become "tomato", so the shopping list can add them up and the kitchen can match them.
 */
public final class Names {
    private Names() {}

    private static final Set<String> FILLER = new HashSet<>(Arrays.asList(
            "fresh", "chopped", "diced", "sliced", "finely", "roughly", "thinly", "large", "medium",
            "small", "lean", "extra", "skinless", "boneless", "tinned", "canned", "frozen", "dried",
            "ground", "peeled", "minced", "crushed", "grated", "halved", "quartered", "trimmed",
            "deseeded", "cubed", "shredded", "free", "fat", "low", "reduced", "light", "lighter",
            "lite", "of", "a", "an", "the", "and", "or", "to", "taste", "for", "serve", "serving",
            "optional", "plus", "few", "some", "whole", "approx", "about", "pre", "cooked",
            "uncooked", "raw", "ripe", "good", "quality", "baby", "mini", "x"));

    /** Lower case, no punctuation, no filler words, singular. */
    public static String normalise(String name) {
        return String.join(" ", tokens(name));
    }

    public static List<String> tokens(String name) {
        List<String> out = new ArrayList<>();
        if (name == null) return out;
        String s = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z\\s]", " ");
        for (String w : s.split("\\s+")) {
            if (w.isEmpty() || w.length() < 2 && !w.equals("x")) continue;
            if (FILLER.contains(w)) continue;
            out.add(singular(w));
        }
        return out;
    }

    static String singular(String w) {
        if (w.length() <= 3) return w;
        if (w.endsWith("ies")) return w.substring(0, w.length() - 3) + "y";
        if (w.endsWith("oes")) return w.substring(0, w.length() - 2);
        if (w.endsWith("ches") || w.endsWith("shes") || w.endsWith("sses") || w.endsWith("xes")) {
            return w.substring(0, w.length() - 2);
        }
        if (w.endsWith("ss") || w.endsWith("us") || w.endsWith("is")) return w;
        if (w.endsWith("s")) return w.substring(0, w.length() - 1);
        return w;
    }

    /**
     * True when one name is contained in the other, word for word:
     * "chicken" matches "chicken breast", "chopped tomatoes" matches "tomato",
     * but "chicken breast" does not match "chicken thigh".
     */
    public static boolean sameThing(String a, String b) {
        List<String> ta = tokens(a);
        List<String> tb = tokens(b);
        if (ta.isEmpty() || tb.isEmpty()) return false;
        return tb.containsAll(ta) || ta.containsAll(tb);
    }

    public static boolean isStaple(String ingredientName, List<String> staples) {
        List<String> t = tokens(ingredientName);
        if (t.isEmpty()) return true;
        for (String s : staples) {
            List<String> st = tokens(s);
            // a staple must cover the whole ingredient: "pepper" is a staple, "red pepper" is not
            if (!st.isEmpty() && st.containsAll(t)) return true;
        }
        // "salt and pepper", "salt & black pepper"
        String n = ingredientName.toLowerCase(Locale.ROOT);
        return n.matches(".*\\bsalt\\b.*") && n.matches(".*\\bpepper\\b.*") && t.size() <= 3;
    }
}
