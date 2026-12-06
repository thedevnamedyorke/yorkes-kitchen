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
    /** Slimming World syns per serving, or null if not known. */
    public Double syns;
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
    public long createdAt = System.currentTimeMillis();

    /** Every page of the original recipe that was photographed. */
    public List<String> pagePhotos() {
        List<String> out = new ArrayList<>();
        if (!photoPath.isEmpty()) out.add(photoPath);
        out.addAll(extraPhotos);
        return out;
    }

    public int totalMinutes() { return prepMinutes + cookMinutes; }

    public Recipe copy() {
        Recipe r = new Recipe();
        r.id = id; r.name = name; r.cuisine = cuisine; r.protein = protein;
        r.prepMinutes = prepMinutes; r.cookMinutes = cookMinutes; r.serves = serves; r.syns = syns;
        for (Ingredient i : ingredients) r.ingredients.add(i.copy());
        r.method.addAll(method);
        r.notes = notes; r.photoPath = photoPath; r.extraPhotos.addAll(extraPhotos); r.dishPhotoPath = dishPhotoPath; r.rating = rating; r.favourite = favourite;
        r.createdAt = createdAt;
        return r;
    }
}
