package com.yorkeskitchen.core;

import java.time.LocalDate;

/** The meal to show on the home-screen widget: tonight's, or the next one planned. */
public final class Tonight {
    private Tonight() {}

    public static final class Pick {
        public PlannedMeal meal;
        public Recipe recipe;
        /** "Tonight", "Tomorrow", "Thu 10 Dec" or "Next up". */
        public String when = "";
    }

    public static Pick pick(KitchenData d, LocalDate today) {
        if (d.plan == null) return null;
        PlannedMeal best = null;
        for (PlannedMeal m : d.plan.meals) {
            if (m.isCooked() || d.recipe(m.recipeId) == null) continue;
            if (!m.day.isEmpty() && m.day.compareTo(today.toString()) < 0) continue; // missed days
            if (best == null) { best = m; continue; }
            // dated before undated; earlier dates first
            if (best.day.isEmpty() && !m.day.isEmpty()) best = m;
            else if (!best.day.isEmpty() && !m.day.isEmpty() && m.day.compareTo(best.day) < 0) best = m;
        }
        if (best == null) return null;
        Pick p = new Pick();
        p.meal = best;
        p.recipe = d.recipe(best.recipeId);
        if (best.day.isEmpty()) p.when = "Next up";
        else if (best.day.equals(today.toString())) p.when = "Tonight";
        else if (best.day.equals(today.plusDays(1).toString())) p.when = "Tomorrow";
        else p.when = LocalDate.parse(best.day).format(java.time.format.DateTimeFormatter.ofPattern("EEE d MMM", java.util.Locale.UK));
        return p;
    }
}
