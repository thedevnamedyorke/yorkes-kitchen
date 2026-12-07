package com.yorkeskitchen.core;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Works out the next reminder for meals that have a day: the night before or the
 * morning of, at a time you choose. It tells you what's for dinner and what to
 * take out of the freezer.
 */
public final class Reminders {
    public static final String OFF = "off";
    public static final String NIGHT_BEFORE = "night";
    public static final String MORNING = "morning";

    private Reminders() {}

    public static class Due {
        public LocalDateTime when;
        public String recipeId = "";
        public String title = "";
        public String text = "";
    }

    /** The next reminder after {@code now}, or null if there's nothing to remind about. */
    public static Due next(KitchenData d, String mode, int minutesOfDay, LocalDateTime now) {
        if (OFF.equals(mode) || d.plan == null) return null;
        LocalTime at = LocalTime.of(Math.max(0, Math.min(23, minutesOfDay / 60)), Math.max(0, minutesOfDay % 60));
        Due best = null;
        for (PlannedMeal m : d.plan.meals) {
            if (m.isCooked() || m.day.isEmpty()) continue;
            Recipe r = d.recipe(m.recipeId);
            if (r == null) continue;
            LocalDate day;
            try {
                day = LocalDate.parse(m.day);
            } catch (RuntimeException e) {
                continue;
            }
            LocalDateTime when = (NIGHT_BEFORE.equals(mode) ? day.minusDays(1) : day).atTime(at);
            if (!when.isAfter(now)) continue;
            if (best == null || when.isBefore(best.when)) {
                best = new Due();
                best.when = when;
                best.recipeId = r.id;
                best.title = (NIGHT_BEFORE.equals(mode) ? "Tomorrow: " : "Tonight: ") + r.name;
                best.text = message(d, r);
            }
        }
        return best;
    }

    /** "Take out of the freezer: chicken breasts, peas." or a fallback. */
    public static String message(KitchenData d, Recipe r) {
        List<String> fromFreezer = new ArrayList<>();
        for (Ingredient i : r.ingredients) {
            String name = i.name.isEmpty() ? i.text : i.name;
            for (PantryItem p : d.pantry) {
                if (p.location.toLowerCase(Locale.ROOT).contains("freez") && Names.sameThing(p.name, name)) {
                    if (!fromFreezer.contains(p.name)) fromFreezer.add(p.name);
                    break;
                }
            }
        }
        for (PreparedMeal p : d.prepared) {
            if (p.location.toLowerCase(Locale.ROOT).contains("freez") && p.recipeId.equals(r.id)) {
                return "You've got " + p.portions + " ready in the freezer. Take it out to defrost.";
            }
        }
        if (!fromFreezer.isEmpty()) return "Take out of the freezer: " + String.join(", ", fromFreezer) + ".";
        int n = r.ingredients.size();
        return n == 0 ? "Tap to see the recipe." : "Tap to check you've got all " + n + " ingredients.";
    }
}
