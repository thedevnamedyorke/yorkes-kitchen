package com.yorkeskitchen.core;

/** A meal already cooked and stored, e.g. two portions of chilli in the freezer. */
public class PreparedMeal {
    public String id = Ids.newId();
    public String name = "";
    public String location = "Freezer";
    public int portions = 1;
    /** yyyy-MM-dd */
    public String madeOn = "";
    /** Recipe it was made from, if any. */
    public String recipeId = "";
}
