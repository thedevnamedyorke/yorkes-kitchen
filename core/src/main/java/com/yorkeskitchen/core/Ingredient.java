package com.yorkeskitchen.core;

/** One ingredient line, e.g. "2 x 400g tins chopped tomatoes". */
public class Ingredient {
    /** The line as the user sees it. */
    public String text = "";
    /** Parsed amount, or null when the line has none ("salt and pepper"). */
    public Double quantity;
    /** Normalised unit such as "g", "ml", "tsp", "tin"; empty when the amount is a count. */
    public String unit = "";
    /** What to buy, e.g. "chopped tomatoes". */
    public String name = "";
    /** Preparation notes, e.g. "finely diced". */
    public String note = "";
    /** Slimming World type chosen for it (see FoodTypes), or "" to use the guess. */
    public String foodType = "";

    public Ingredient() {}

    public static Ingredient of(String line) {
        return IngredientParser.parse(line);
    }

    public Ingredient copy() {
        Ingredient i = new Ingredient();
        i.text = text; i.quantity = quantity; i.unit = unit; i.name = name; i.note = note; i.foodType = foodType;
        return i;
    }

    @Override public String toString() { return text; }
}
