package com.yorkeskitchen.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Everything the user can customise. Exported and imported on its own or with the data. */
public class Settings {
    public List<String> cuisines = new ArrayList<>(Arrays.asList(
            "British", "Italian", "Indian", "Chinese", "Mexican", "Thai", "Mediterranean",
            "American", "Japanese", "Middle Eastern", "Other"));

    public List<String> proteins = new ArrayList<>(Arrays.asList(
            "Chicken", "Beef", "Pork", "Lamb", "Turkey", "Fish", "Seafood", "Vegetarian", "Vegan"));

    /** Choices for "how long should it take", in minutes. 0 means any length. */
    public List<Integer> timeChoices = new ArrayList<>(Arrays.asList(20, 30, 45, 60, 90, 0));

    public List<String> pantryLocations = new ArrayList<>(Arrays.asList("Fridge", "Freezer", "Cupboard"));

    /** Things you always have, left off shopping lists and ignored by "what can I make". */
    public List<String> staples = new ArrayList<>(Arrays.asList(
            "salt", "pepper", "black pepper", "water", "low calorie cooking spray", "frylight",
            "oil", "olive oil", "sweetener", "stock cube", "garlic granules", "mixed herbs",
            "dried oregano", "chilli flakes", "paprika", "cumin", "ground cumin"));

    /** People you usually cook for; recipes are scaled to this. */
    public int householdSize = 2;
    public int maxMealsPerWeek = 5;
    public int defaultMealsPerWeek = 3;
    /** Wizard skips meals cooked within this many days, unless you ask for repeats. */
    public int avoidRepeatDays = 14;
    /** Whether shopping lists include things you already have (shown ticked). */
    public boolean showOwnedOnShoppingList = true;
    /** Text added before the shopping list when you share it. */
    public String shoppingListHeader = "Yorke's Kitchen shopping list";
}
