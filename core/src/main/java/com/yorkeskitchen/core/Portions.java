package com.yorkeskitchen.core;

/**
 * Scales a recipe to the number of people eating (and doubles it for batch cooking).
 * A recipe that serves 4, cooked for 2, uses half of everything.
 */
public final class Portions {
    private Portions() {}

    /** People a planned meal is for: its own number, or the household size. */
    public static int people(PlannedMeal m, Settings s) {
        return m != null && m.people > 0 ? m.people : Math.max(1, s.householdSize);
    }

    /** How much to multiply the recipe by. Recipes with no "serves" are left as written. */
    public static double factor(Recipe r, int people, boolean doubleBatch) {
        double f = r.serves > 0 ? (double) people / r.serves : 1.0;
        return doubleBatch ? f * 2 : f;
    }

    public static double factor(Recipe r, PlannedMeal m, Settings s) {
        return factor(r, people(m, s), m != null && m.doubleBatch);
    }

    /** A copy with every amount multiplied, and the ingredient lines rewritten to match. */
    public static Recipe scaled(Recipe r, double factor) {
        Recipe c = r.copy();
        if (Math.abs(factor - 1) < 0.001) return c;
        if (r.serves > 0) c.serves = (int) Math.round(r.serves * factor);
        for (Ingredient i : c.ingredients) {
            if (i.quantity == null) continue;
            i.quantity = i.quantity * factor;
            i.text = line(i);
        }
        return c;
    }

    /** "250g chicken breast, diced" from the parts. */
    static String line(Ingredient i) {
        String amount = IngredientParser.formatAmount(i.quantity, i.unit);
        String s = amount.isEmpty() ? i.name : amount + " " + i.name;
        return i.note.isEmpty() ? s : s + ", " + i.note;
    }
}
