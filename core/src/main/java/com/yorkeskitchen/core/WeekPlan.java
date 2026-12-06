package com.yorkeskitchen.core;

import java.util.ArrayList;
import java.util.List;

public class WeekPlan {
    /** Date the plan was made (yyyy-MM-dd). */
    public String createdOn = "";
    public List<PlannedMeal> meals = new ArrayList<>();

    public PlannedMeal find(String recipeId) {
        for (PlannedMeal m : meals) if (m.recipeId.equals(recipeId)) return m;
        return null;
    }

    public int remaining() {
        int n = 0;
        for (PlannedMeal m : meals) if (!m.isCooked()) n++;
        return n;
    }
}
