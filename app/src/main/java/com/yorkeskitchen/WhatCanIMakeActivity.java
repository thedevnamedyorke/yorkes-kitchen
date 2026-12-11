package com.yorkeskitchen;

import android.content.Intent;

import com.yorkeskitchen.core.Kitchen;
import com.yorkeskitchen.core.KitchenData;
import com.yorkeskitchen.core.PreparedMeal;

import java.util.ArrayList;
import java.util.List;

/** Ready meals first, then recipes ranked by how little you'd need to buy. */
public class WhatCanIMakeActivity extends ListActivity {

    @Override
    protected void refresh() {
        KitchenData d = Store.get(this);
        List<Row> rows = new ArrayList<>();
        if (!d.prepared.isEmpty()) {
            rows.add(Row.header("Already made: just heat up"));
            for (PreparedMeal p : d.prepared) {
                rows.add(Row.item(p.name, p.location, p.portions + (p.portions == 1 ? " portion" : " portions"), null));
            }
        }
        List<Kitchen.Suggestion> list = Kitchen.whatCanIMake(d);
        List<String> toLoad = new java.util.ArrayList<>();
        if (!list.isEmpty()) rows.add(Row.header("Recipes, fewest things to buy first"));
        for (Kitchen.Suggestion s : list) {
            String sub = s.missing.isEmpty()
                    ? "You have everything"
                    : "Need: " + String.join(", ", s.missing);
            rows.add(Row.item(s.recipe.name, sub, s.percent() + "%",
                    () -> startActivity(new Intent(this, RecipeDetailActivity.class)
                            .putExtra(RecipeDetailActivity.EXTRA_ID, s.recipe.id)))
                    .image(RecipeArt.forRecipe(this, s.recipe, Ui.dp(this, 104), false)));
            String photo = RecipeArt.photoFor(s.recipe);
            if (!photo.isEmpty() && Photos.peek(photo, Ui.dp(this, 104)) == null) toLoad.add(photo);
        }
        // the photos load in the background, then the list is drawn again with them
        if (!toLoad.isEmpty()) Photos.warm(toLoad, Ui.dp(this, 104), () -> { if (!isFinishing()) refresh(); });
        show(rows, d.pantry.isEmpty()
                ? "Add what's in your fridge, freezer and cupboard on the Kitchen tab first."
                : "None of your recipes use what you've got. Try adding more of what's in the kitchen.");
    }
}
