package com.yorkeskitchen.core;

/** A meal that was cooked, kept so you can see what you had and when. */
public class HistoryEntry {
    public String id = Ids.newId();
    public String recipeId = "";
    /** Copied in case the recipe is later deleted. */
    public String recipeName = "";
    /** yyyy-MM-dd */
    public String date = "";
    /** Stars given for this time, 0 if not rated. */
    public int rating;
    /** "Less chilli next time": shown when you cook it again. */
    public String note = "";
}
