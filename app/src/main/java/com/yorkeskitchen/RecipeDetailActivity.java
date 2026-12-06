package com.yorkeskitchen;

import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.ImageView;
import android.widget.RatingBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.yorkeskitchen.core.Ingredient;
import com.yorkeskitchen.core.KitchenData;
import com.yorkeskitchen.core.Recipe;

public class RecipeDetailActivity extends AppCompatActivity {
    public static final String EXTRA_ID = "recipe_id";
    private static final int MENU_EDIT = 1, MENU_DELETE = 2;

    private Recipe recipe;
    private final Runnable syncListener = this::reload;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_recipe_detail);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);
    }

    @Override
    protected void onResume() {
        super.onResume();
        Sync.get(this).addListener(syncListener);
        reload();
    }

    @Override
    protected void onPause() {
        super.onPause();
        Sync.get(this).removeListener(syncListener);
    }

    private void reload() {
        KitchenData d = Store.get(this);
        recipe = d.recipe(getIntent().getStringExtra(EXTRA_ID));
        if (recipe == null) {
            finish();
            return;
        }
        bind(d);
    }

    private void bind(KitchenData d) {
        setTitle(recipe.name);
        ((TextView) findViewById(R.id.name)).setText(recipe.name);
        ((TextView) findViewById(R.id.meta)).setText(Ui.summary(recipe));

        ImageView photo = findViewById(R.id.photo);
        Bitmap bmp = Photos.load(recipe.photoPath, 1200);
        photo.setVisibility(bmp == null ? View.GONE : View.VISIBLE);
        if (bmp != null) {
            photo.setImageBitmap(bmp);
            photo.setOnClickListener(v -> {
                ImageView big = new ImageView(this);
                big.setAdjustViewBounds(true);
                big.setImageBitmap(Photos.load(recipe.photoPath, 2400));
                new MaterialAlertDialogBuilder(this).setView(big).setPositiveButton("Close", null).show();
            });
        }

        RatingBar rating = findViewById(R.id.rating);
        rating.setOnRatingBarChangeListener(null);
        rating.setRating(recipe.rating);
        rating.setOnRatingBarChangeListener((bar, value, fromUser) -> {
            if (!fromUser) return;
            recipe.rating = Math.round(value);
            Store.save(this);
        });

        MaterialButton fav = findViewById(R.id.favourite);
        updateFavourite(fav);
        fav.setOnClickListener(v -> {
            recipe.favourite = !recipe.favourite;
            Store.save(this);
            updateFavourite(fav);
        });

        findViewById(R.id.add_to_week).setOnClickListener(v -> {
            boolean added = WeekFragment.addToPlan(d, recipe);
            Store.save(this);
            Ui.toast(this, added ? "Added to this week" : "It's already on this week's plan");
        });
        findViewById(R.id.cook).setOnClickListener(v ->
                startActivity(new Intent(this, CookActivity.class).putExtra(CookActivity.EXTRA_ID, recipe.id)));

        StringBuilder ing = new StringBuilder();
        for (Ingredient i : recipe.ingredients) ing.append("•  ").append(i.text).append('\n');
        ((TextView) findViewById(R.id.ingredients)).setText(ing.length() == 0 ? "None added" : ing.toString().trim());

        StringBuilder method = new StringBuilder();
        for (int i = 0; i < recipe.method.size(); i++) {
            method.append(i + 1).append(".  ").append(recipe.method.get(i)).append("\n\n");
        }
        ((TextView) findViewById(R.id.method)).setText(method.length() == 0 ? "None added" : method.toString().trim());

        TextView notes = findViewById(R.id.notes);
        notes.setVisibility(recipe.notes.isEmpty() ? View.GONE : View.VISIBLE);
        notes.setText(recipe.notes);

        int times = d.timesCooked(recipe.id);
        String last = d.lastCooked(recipe.id);
        ((TextView) findViewById(R.id.history)).setText(times == 0 ? "Not cooked yet"
                : "Cooked " + times + (times == 1 ? " time" : " times") + ", last on " + Ui.prettyDate(last));
    }

    private void updateFavourite(MaterialButton fav) {
        fav.setText(recipe.favourite ? "♥ Favourite" : "♡ Favourite");
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        menu.add(0, MENU_EDIT, 0, "Edit").setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM);
        menu.add(0, MENU_DELETE, 1, "Delete");
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        if (item.getItemId() == MENU_EDIT) {
            startActivity(new Intent(this, RecipeEditActivity.class).putExtra(RecipeEditActivity.EXTRA_ID, recipe.id));
            return true;
        }
        if (item.getItemId() == MENU_DELETE) {
            Ui.confirm(this, "Delete " + recipe.name + "?",
                    "It's removed from your recipes and this week's plan. Your history keeps its name.", "Delete", () -> {
                        KitchenData d = Store.get(this);
                        d.recipes.remove(recipe);
                        if (d.plan != null) d.plan.meals.removeIf(m -> m.recipeId.equals(recipe.id));
                        Photos.delete(recipe.photoPath);
                        Store.save(this);
                        finish();
                    });
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
