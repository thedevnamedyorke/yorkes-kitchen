package com.yorkeskitchen.core;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Numbers from your history for the Stats screen. */
public final class Stats {
    public int totalCooked;
    public int cookedThisMonth;
    public int differentRecipes;
    public int neverTried;
    /** Average stars given when marking meals cooked, 0 if none rated. */
    public double averageRating;
    /** Weeks in a row (up to this week) with at least one meal cooked. */
    public int weekStreak;
    public int bestWeekStreak;
    /** Most cooked first: name -> times. */
    public Map<String, Integer> topMeals = new LinkedHashMap<>();
    public Map<String, Integer> byCuisine = new LinkedHashMap<>();
    public Map<String, Integer> byProtein = new LinkedHashMap<>();

    public static Stats of(KitchenData d, LocalDate today) {
        Stats s = new Stats();
        Map<String, Integer> byName = new LinkedHashMap<>();
        Set<String> recipeIds = new HashSet<>();
        Set<LocalDate> weeks = new HashSet<>();
        int rated = 0, starTotal = 0;
        for (HistoryEntry h : d.history) {
            LocalDate date;
            try {
                date = LocalDate.parse(h.date);
            } catch (RuntimeException e) {
                continue;
            }
            s.totalCooked++;
            if (date.getYear() == today.getYear() && date.getMonth() == today.getMonth()) s.cookedThisMonth++;
            weeks.add(date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)));
            byName.merge(h.recipeName, 1, Integer::sum);
            if (h.rating > 0) { rated++; starTotal += h.rating; }
            Recipe r = d.recipe(h.recipeId);
            if (r != null) {
                recipeIds.add(r.id);
                if (!r.cuisine.isEmpty()) s.byCuisine.merge(r.cuisine, 1, Integer::sum);
                if (!r.protein.isEmpty()) s.byProtein.merge(r.protein, 1, Integer::sum);
            }
        }
        s.differentRecipes = recipeIds.size();
        for (Recipe r : d.recipes) if (!recipeIds.contains(r.id)) s.neverTried++;
        s.averageRating = rated == 0 ? 0 : (double) starTotal / rated;
        s.topMeals = top(byName, 5);
        s.byCuisine = top(s.byCuisine, 6);
        s.byProtein = top(s.byProtein, 6);

        LocalDate week = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        // this week doesn't break the streak if you haven't cooked yet
        if (!weeks.contains(week)) week = week.minusWeeks(1);
        while (weeks.contains(week)) {
            s.weekStreak++;
            week = week.minusWeeks(1);
        }
        List<LocalDate> sorted = new ArrayList<>(weeks);
        sorted.sort(null);
        int run = 0;
        LocalDate prev = null;
        for (LocalDate w : sorted) {
            run = prev != null && prev.plusWeeks(1).equals(w) ? run + 1 : 1;
            s.bestWeekStreak = Math.max(s.bestWeekStreak, run);
            prev = w;
        }
        return s;
    }

    private static Map<String, Integer> top(Map<String, Integer> counts, int n) {
        List<Map.Entry<String, Integer>> list = new ArrayList<>(counts.entrySet());
        list.sort((a, b) -> b.getValue() - a.getValue());
        Map<String, Integer> out = new LinkedHashMap<>();
        for (int i = 0; i < Math.min(n, list.size()); i++) out.put(list.get(i).getKey(), list.get(i).getValue());
        return out;
    }
}
