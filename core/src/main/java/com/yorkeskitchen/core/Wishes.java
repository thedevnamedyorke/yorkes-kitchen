package com.yorkeskitchen.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * What you typed in the wizard's "Anything to avoid or want?" box, e.g.
 * "no mushrooms, something quick, chicken".
 *
 *  - "no X", "not X", "without X", "avoid X": leave out recipes with X in them;
 *  - "quick", "fast", "easy": recipes ready in 30 minutes or less come first;
 *  - anything else ("chicken", "curry", "pasta"): recipes with it come first.
 *
 * Plain words matched against the recipe's name, cuisine, main protein and
 * ingredients, ignoring plurals ("mushroom" also finds "mushrooms").
 */
public final class Wishes {
    public final List<String> avoid = new ArrayList<>();
    public final List<String> want = new ArrayList<>();
    public boolean quick;

    private static final List<String> NO = Arrays.asList(
            "no ", "not ", "without ", "avoid ", "nothing with ", "don't want ", "dont want ", "hate ", "no more ");
    private static final List<String> FILLER = Arrays.asList(
            "something ", "some ", "a ", "an ", "want ", "with ", "more ", "please", "maybe ", "like ", "i'd like ", "fancy ");
    private static final List<String> DAYS = Arrays.asList(
            "monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday", "tonight", "this week");

    public static Wishes parse(String text) {
        Wishes w = new Wishes();
        if (text == null) return w;
        for (String raw : text.toLowerCase(Locale.ROOT).split("[,;\\n.]|\\band\\b|\\bbut\\b")) {
            String p = raw.trim().replaceAll("\\s+", " ");
            for (String d : DAYS) p = p.replace(" on " + d, "").replace(d, "").trim();
            if (p.isEmpty()) continue;
            boolean no = false;
            for (String n : NO) {
                if (p.startsWith(n)) {
                    p = p.substring(n.length()).trim();
                    no = true;
                    break;
                }
            }
            p = p.replaceFirst("^any ", "");
            if (no) {
                if (!p.isEmpty()) w.avoid.add(p);
                continue;
            }
            for (int changed = 1; changed > 0; ) {
                changed = 0;
                for (String f : FILLER) {
                    if (p.startsWith(f)) { p = p.substring(f.length()).trim(); changed++; }
                }
            }
            if (p.matches(".*\\b(quick|fast|easy|speedy)\\b.*")) {
                w.quick = true;
                p = p.replaceAll("\\b(quick|fast|easy|speedy)\\b", "").trim();
            }
            if (!p.isEmpty()) w.want.add(p);
        }
        return w;
    }

    public boolean isEmpty() {
        return avoid.isEmpty() && want.isEmpty() && !quick;
    }

    /** True if the recipe has something you'd rather avoid. */
    public boolean rulesOut(Recipe r) {
        String all = words(r);
        for (String a : avoid) if (has(all, a)) return true;
        return false;
    }

    /** How well it fits what you want: higher is better, 0 for no match. */
    public int score(Recipe r) {
        String all = words(r);
        int s = 0;
        for (String w : want) if (has(all, w)) s += 2;
        if (quick && r.totalMinutes() > 0 && r.totalMinutes() <= 30) s++;
        return s;
    }

    /** "Leaving out mushrooms · Looking for quick, chicken", for the wizard to show. */
    public String summary() {
        List<String> parts = new ArrayList<>();
        if (!avoid.isEmpty()) parts.add("Leaving out " + String.join(", ", avoid));
        List<String> looking = new ArrayList<>();
        if (quick) looking.add("quick");
        looking.addAll(want);
        if (!looking.isEmpty()) parts.add("Looking for " + String.join(", ", looking));
        return String.join(" · ", parts);
    }

    private static String words(Recipe r) {
        StringBuilder sb = new StringBuilder(" ");
        sb.append(r.name).append(' ').append(r.cuisine).append(' ').append(r.protein).append(' ');
        for (Ingredient i : r.ingredients) sb.append(i.name).append(' ').append(i.text).append(' ');
        return " " + IngredientBook.key(sb.toString()) + " ";
    }

    private static boolean has(String allKey, String term) {
        String k = IngredientBook.key(term);
        return !k.isEmpty() && allKey.contains(" " + k + " ");
    }
}
