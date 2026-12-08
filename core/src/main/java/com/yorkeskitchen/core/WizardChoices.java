package com.yorkeskitchen.core;

import java.util.LinkedHashSet;
import java.util.Set;

/** The answers from the "plan this week" wizard. Empty sets mean "any". */
public class WizardChoices {
    public enum Novelty { EITHER, NEW_ONLY, COOKED_BEFORE }

    public int mealCount = 3;
    public Set<String> cuisines = new LinkedHashSet<>();
    /** Longest prep + cook time in minutes, 0 for any. */
    public int maxMinutes;
    public Set<String> proteins = new LinkedHashSet<>();
    public Novelty novelty = Novelty.EITHER;
    public boolean favouritesOnly;
    /** 0 for any, otherwise only recipes rated at least this many stars. */
    public int minRating;
    /** Allow meals cooked in the last few days (see Settings.avoidRepeatDays). */
    public boolean allowRecent;
    /** Typed in "Anything to avoid or want?", e.g. "no mushrooms, something quick" (see Wishes). */
    public String wishes = "";
}
