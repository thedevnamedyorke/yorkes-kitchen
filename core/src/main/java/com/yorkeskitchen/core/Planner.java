package com.yorkeskitchen.core;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Picks meals for the week from the wizard's answers. */
public final class Planner {
    private Planner() {}

    /** Every recipe that fits the answers. */
    public static List<Recipe> matches(KitchenData data, WizardChoices c, LocalDate today) {
        List<Recipe> out = new ArrayList<>();
        LocalDate cutoff = today.minusDays(Math.max(0, data.settings.avoidRepeatDays));
        for (Recipe r : data.recipes) {
            if (!c.cuisines.isEmpty() && !containsIgnoreCase(c.cuisines, r.cuisine)) continue;
            if (!c.proteins.isEmpty() && !containsIgnoreCase(c.proteins, r.protein)) continue;
            // recipes with no time recorded are kept, so new scans aren't hidden
            if (c.maxMinutes > 0 && r.totalMinutes() > c.maxMinutes) continue;
            if (c.favouritesOnly && !r.favourite) continue;
            if (c.minRating > 0 && r.rating < c.minRating) continue;
            int times = data.timesCooked(r.id);
            if (c.novelty == WizardChoices.Novelty.NEW_ONLY && times > 0) continue;
            if (c.novelty == WizardChoices.Novelty.COOKED_BEFORE && times == 0) continue;
            if (!c.allowRecent) {
                String last = data.lastCooked(r.id);
                if (last != null && !last.isEmpty() && LocalDate.parse(last).isAfter(cutoff)) continue;
            }
            out.add(r);
        }
        return out;
    }

    /** Picks up to {@code count} different recipes, favourites and high ratings more likely. */
    public static List<Recipe> suggest(List<Recipe> pool, int count, Random random) {
        List<Recipe> left = new ArrayList<>(pool);
        List<Recipe> out = new ArrayList<>();
        while (out.size() < count && !left.isEmpty()) {
            Recipe pick = weightedPick(left, random);
            out.add(pick);
            left.remove(pick);
        }
        return out;
    }

    /** Another recipe from the pool that isn't already chosen, or null if there are none. */
    public static Recipe swap(List<Recipe> pool, List<Recipe> chosen, Random random) {
        List<Recipe> left = new ArrayList<>();
        for (Recipe r : pool) if (!chosen.contains(r)) left.add(r);
        return left.isEmpty() ? null : weightedPick(left, random);
    }

    static double weight(Recipe r) {
        return 1.0 + (r.favourite ? 2.0 : 0.0) + r.rating * 0.5;
    }

    private static Recipe weightedPick(List<Recipe> list, Random random) {
        double total = 0;
        for (Recipe r : list) total += weight(r);
        double x = random.nextDouble() * total;
        for (Recipe r : list) {
            x -= weight(r);
            if (x <= 0) return r;
        }
        return list.get(list.size() - 1);
    }

    private static boolean containsIgnoreCase(Iterable<String> set, String value) {
        for (String s : set) if (s.equalsIgnoreCase(value)) return true;
        return false;
    }
}
