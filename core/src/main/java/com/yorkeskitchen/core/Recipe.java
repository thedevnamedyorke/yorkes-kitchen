package com.yorkeskitchen.core;

import java.util.ArrayList;
import java.util.List;

public class Recipe {
    public String id = Ids.newId();
    public String name = "";
    public String cuisine = "";
    /** Main protein such as "Chicken", "Beef", "Fish" or "Vegetarian". */
    public String protein = "";
    public int prepMinutes;
    public int cookMinutes;
    public int serves;
    public List<Ingredient> ingredients = new ArrayList<>();
    public List<String> method = new ArrayList<>();
    public String notes = "";
    /** Photo of the original recipe (first page), in the app's private folder. Not synced. */
    public String photoPath = "";
    /** Any further pages of the original recipe. */
    public List<String> extraPhotos = new ArrayList<>();
    /** Photo of the finished dish, if you've taken one. Not synced. */
    public String dishPhotoPath = "";
    /** 0 = not rated, otherwise 1..5 stars. */
    public int rating;
    public boolean favourite;
    /** False for a recipe added in a batch that nobody has looked over yet. */
    public boolean checked = true;
    /**
     * Reading the photo with Claude on the laptop (see ClaudeCard): "" not asked,
     * WAITING in the queue, READ by the laptop (its answer in aiResult, for a phone to
     * fill the recipe in from), DONE, or "failed: reason".
     */
    public String aiStatus = "";
    /** Claude's answer, from the laptop, until a phone has filled the recipe in from it. */
    public String aiResult = "";
    public static final String AI_WAITING = "waiting";
    public static final String AI_READ = "read";
    public static final String AI_DONE = "done";
    public long createdAt = System.currentTimeMillis();
    /** Your own groups, e.g. "Fakeaways", "Sunday dinners". */
    public List<String> collections = new ArrayList<>();
    /** Web page it was imported from, if any. */
    public String sourceUrl = "";

    /** Every page of the original recipe that was photographed. */
    public List<String> pagePhotos() {
        List<String> out = new ArrayList<>();
        if (!photoPath.isEmpty()) out.add(photoPath);
        out.addAll(extraPhotos);
        return out;
    }

    public int totalMinutes() { return prepMinutes + cookMinutes; }

    /**
     * Still only a photo: waiting to be read on the laptop, or it couldn't be read and
     * nobody has typed it in. Shown greyed out, and left out of plans and games.
     */
    public boolean awaitingPhoto() {
        if (AI_WAITING.equals(aiStatus) || AI_READ.equals(aiStatus)) return true;
        return aiStatus.startsWith("failed") && ingredients.isEmpty() && method.isEmpty();
    }

    /** What to show for a photo recipe: "Awaiting processing", "Ready to check", "Couldn't be read", or "". */
    public String photoLabel() {
        if (AI_WAITING.equals(aiStatus) || AI_READ.equals(aiStatus)) return "Awaiting processing";
        if (aiStatus.startsWith("failed")) return "Couldn't be read";
        if (!checked) return "Ready to check";
        return "";
    }

    private static final String PUDDING_WORDS = ".*\\b(desserts?|deserts?|puddings?|sweets?|cakes?|bakes?)\\b.*";

    /** A dessert: its cuisine, main ingredient or a collection says so ("Desserts", "Puddings"…). */
    public boolean isPudding() {
        StringBuilder sb = new StringBuilder(cuisine).append(' ').append(protein);
        for (String c : collections) sb.append(' ').append(c);
        return sb.toString().toLowerCase(java.util.Locale.ROOT).matches(PUDDING_WORDS);
    }

    /**
     * True if this is a main meal with that main ingredient ("Vegetarian", "Chicken"…).
     * Desserts have no meat, so they're often marked Vegetarian; they don't count, unless
     * the filter is for desserts itself.
     */
    public boolean hasMain(String main) {
        if (!main.equalsIgnoreCase(protein)) return false;
        return !isPudding() || main.toLowerCase(java.util.Locale.ROOT).matches(PUDDING_WORDS);
    }

    /** Why a photo couldn't be read, without the "failed:" in front. */
    public String failReason() {
        return aiStatus.startsWith("failed") ? aiStatus.replaceFirst("^failed:\\s*", "") : "";
    }

    public Recipe copy() {
        Recipe r = new Recipe();
        r.id = id; r.name = name; r.cuisine = cuisine; r.protein = protein;
        r.prepMinutes = prepMinutes; r.cookMinutes = cookMinutes; r.serves = serves;
        for (Ingredient i : ingredients) r.ingredients.add(i.copy());
        r.method.addAll(method);
        r.notes = notes; r.photoPath = photoPath; r.extraPhotos.addAll(extraPhotos); r.dishPhotoPath = dishPhotoPath; r.rating = rating; r.favourite = favourite; r.checked = checked; r.aiStatus = aiStatus; r.aiResult = aiResult;
        r.createdAt = createdAt;
        r.collections.addAll(collections);
        r.sourceUrl = sourceUrl;
        return r;
    }
}
