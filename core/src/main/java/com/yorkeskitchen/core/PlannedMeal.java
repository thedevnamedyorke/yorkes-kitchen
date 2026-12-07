package com.yorkeskitchen.core;

/** A recipe shortlisted for this week. */
public class PlannedMeal {
    public String recipeId = "";
    /** Date cooked (yyyy-MM-dd) or empty while still to cook. */
    public String cookedOn = "";
    /** Day you plan to have it (yyyy-MM-dd), or empty for "some time this week". */
    public String day = "";
    /** How many people it's for; 0 means the household size from Settings. */
    public int people;
    /** Cook twice as much and keep half (it goes in the kitchen as a ready meal). */
    public boolean doubleBatch;

    public PlannedMeal() {}

    public PlannedMeal(String recipeId) { this.recipeId = recipeId; }

    public boolean isCooked() { return !cookedOn.isEmpty(); }
}
