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
        Wishes wishes = Wishes.parse(c.wishes);
        for (Recipe r : data.recipes) {
            if (r.awaitingPhoto()) continue; // only a photo so far: nothing to cook from
            if (wishes.rulesOut(r)) continue;
            if (!c.cuisines.isEmpty() && !containsIgnoreCase(c.cuisines, r.cuisine)) continue;
            if (!c.proteins.isEmpty() && !hasAnyMain(r, c.proteins)) continue; // desserts aren't "Vegetarian" mains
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

    /**
     * Like {@link #suggest(List, int, Random)}, but recipes that fit what was asked for
     * in the wizard's box ("something quick, chicken") are picked first.
     */
    public static List<Recipe> suggest(List<Recipe> pool, int count, Random random, String wishesText) {
        Wishes w = Wishes.parse(wishesText);
        if (w.want.isEmpty() && !w.quick) return suggest(pool, count, random);
        List<Recipe> best = new ArrayList<>(), rest = new ArrayList<>();
        int top = 0;
        for (Recipe r : pool) top = Math.max(top, w.score(r));
        for (Recipe r : pool) (top > 0 && w.score(r) == top ? best : rest).add(r);
        List<Recipe> out = suggest(best, count, random);
        out.addAll(suggest(rest, count - out.size(), random));
        return out;
    }

    /** Another recipe from the pool that isn't already chosen, or null if there are none. */
    public static Recipe swap(List<Recipe> pool, List<Recipe> chosen, Random random) {
        List<Recipe> left = new ArrayList<>();
        for (Recipe r : pool) if (!chosen.contains(r)) left.add(r);
        return left.isEmpty() ? null : weightedPick(left, random);
    }

    /**
     * "Plan it for me": picks {@code count} meals for the days from {@code start}, one a day.
     * Favourites and high ratings come up more, meals that use what's in the kitchen come
     * first in the week, and it avoids the same cuisine or meat two days running.
     */
    public static List<PlannedMeal> autoWeek(KitchenData d, int count, LocalDate start, Random random) {
        WizardChoices c = new WizardChoices();
        List<Recipe> pool = matches(d, c, start);
        if (pool.size() < count) {
            c.allowRecent = true;
            pool = matches(d, c, start);
        }
        java.util.Map<String, Integer> useUp = new java.util.HashMap<>();
        for (Kitchen.Suggestion s : Kitchen.whatCanIMake(d)) useUp.put(s.recipe.id, s.percent());

        List<Recipe> left = new ArrayList<>(pool);
        List<Recipe> picked = new ArrayList<>();
        while (picked.size() < count && !left.isEmpty()) {
            Recipe prev = picked.isEmpty() ? null : picked.get(picked.size() - 1);
            double total = 0;
            double[] w = new double[left.size()];
            for (int i = 0; i < left.size(); i++) {
                Recipe r = left.get(i);
                double x = weight(r) * (1 + useUp.getOrDefault(r.id, 0) / 50.0);
                if (prev != null && !r.cuisine.isEmpty() && r.cuisine.equalsIgnoreCase(prev.cuisine)) x *= 0.3;
                if (prev != null && !r.protein.isEmpty() && r.protein.equalsIgnoreCase(prev.protein)) x *= 0.5;
                w[i] = x;
                total += x;
            }
            double roll = random.nextDouble() * total;
            int chosen = left.size() - 1;
            for (int i = 0; i < left.size(); i++) {
                roll -= w[i];
                if (roll <= 0) { chosen = i; break; }
            }
            picked.add(left.remove(chosen));
        }
        // use up the fridge early in the week
        picked.sort((a, b) -> Integer.compare(useUp.getOrDefault(b.id, 0), useUp.getOrDefault(a.id, 0)));
        List<PlannedMeal> out = new ArrayList<>();
        for (int i = 0; i < picked.size(); i++) {
            PlannedMeal m = new PlannedMeal(picked.get(i).id);
            m.day = start.plusDays(i).toString();
            out.add(m);
        }
        return out;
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

    private static boolean hasAnyMain(Recipe r, java.util.Collection<String> mains) {
        for (String m : mains) if (r.hasMain(m)) return true;
        return false;
    }
}
