package com.yorkeskitchen.core;

/** A recipe shortlisted for this week. */
public class PlannedMeal {
    public String recipeId = "";
    /** Date cooked (yyyy-MM-dd) or empty while still to cook. */
    public String cookedOn = "";

    public PlannedMeal() {}

    public PlannedMeal(String recipeId) { this.recipeId = recipeId; }

    public boolean isCooked() { return !cookedOn.isEmpty(); }
}
