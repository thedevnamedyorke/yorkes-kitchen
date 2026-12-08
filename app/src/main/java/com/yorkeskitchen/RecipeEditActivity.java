package com.yorkeskitchen;

import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.MenuItem;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.yorkeskitchen.core.Guesser;
import com.yorkeskitchen.core.Ingredient;
import com.yorkeskitchen.core.IngredientParser;
import com.yorkeskitchen.core.KitchenData;
import com.yorkeskitchen.core.Recipe;

import java.util.ArrayList;
import java.util.List;

/**
 * Add or edit a recipe by typing, or check one that came from a photo or a web page.
 * Photos aren't read here: they're added with {@link PhotoRecipeActivity} and read on
 * the household laptop.
 */
public class RecipeEditActivity extends BaseActivity {
    public static final String EXTRA_ID = "recipe_id";
    /** A recipe read from a web page (JSON), to check and save. */
    public static final String EXTRA_IMPORT = "import";
    /** Its picture, already downloaded. */
    public static final String EXTRA_IMPORT_PHOTO = "import_photo";

    private static final String STATE_ROWS = "rows";
    private static final String STATE_CHECK_NOTE = "checkNote";

    private Recipe recipe;
    private boolean isNew;

    private EditText name, prep, cook, serves, notes, collections;
    /** The ingredient rows (amount, ingredient, prep) and the numbered method steps. */
    private IngredientRows ingredientRows;
    private StepRows stepRows;
    private android.widget.TextView checkNote;
    private MaterialAutoCompleteTextView cuisine, protein;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_recipe_edit);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);

        KitchenData d = Store.get(this);
        Recipe existing = d.recipe(getIntent().getStringExtra(EXTRA_ID));
        isNew = existing == null;
        recipe = isNew ? new Recipe() : existing.copy();
        String imported = getIntent().getStringExtra(EXTRA_IMPORT);
        if (isNew && imported != null) {
            recipe = com.yorkeskitchen.core.Codec.recipeFromJson(imported);
            String pic = getIntent().getStringExtra(EXTRA_IMPORT_PHOTO);
            if (pic != null && !pic.isEmpty()) recipe.dishPhotoPath = pic;
        }
        setTitle(isNew ? "New recipe" : "Edit recipe");

        name = findViewById(R.id.name);
        cuisine = findViewById(R.id.cuisine);
        protein = findViewById(R.id.protein);
        prep = findViewById(R.id.prep);
        cook = findViewById(R.id.cook);
        serves = findViewById(R.id.serves);
        ingredientRows = new IngredientRows(this, findViewById(R.id.ingredient_rows),
                com.yorkeskitchen.core.IngredientBook.known(d));
        stepRows = new StepRows(this, findViewById(R.id.step_rows));
        findViewById(R.id.add_step).setOnClickListener(v -> stepRows.addEmpty());
        checkNote = findViewById(R.id.check_note);
        if (!recipe.checked) {
            checkNote.setText(recipe.awaitingPhoto()
                    ? "This recipe's photo hasn't been processed yet. Type it in here if you'd rather not wait: saving stops it being processed."
                    : "Ready to check. Compare it with the photo of the card and fix anything that's wrong. Saving marks it as checked.");
            checkNote.setVisibility(View.VISIBLE);
        }
        notes = findViewById(R.id.notes);
        collections = findViewById(R.id.collections);
        // tap a collection you've used before to add it
        com.google.android.material.chip.ChipGroup known = findViewById(R.id.collection_chips);
        java.util.Set<String> all = new java.util.TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (Recipe r : d.recipes) all.addAll(r.collections);
        for (String c : all) {
            com.google.android.material.chip.Chip chip = new com.google.android.material.chip.Chip(this);
            chip.setText("+ " + c);
            chip.setOnClickListener(v -> {
                String now = Ui.text(collections);
                for (String x : now.split(",")) if (x.trim().equalsIgnoreCase(c)) return;
                collections.setText(now.isEmpty() ? c : now + ", " + c);
            });
            known.addView(chip);
        }
        cuisine.setSimpleItems(d.settings.cuisines.toArray(new String[0]));
        protein.setSimpleItems(d.settings.proteins.toArray(new String[0]));

        findViewById(R.id.save).setOnClickListener(v -> save());
        findViewById(R.id.food_types).setOnClickListener(v -> editFoodTypes());

        if (savedInstanceState != null) {
            // the boxes with ids restore themselves; the ingredient and step rows are made in code
            Recipe rows = com.yorkeskitchen.core.Codec.recipeFromJson(savedInstanceState.getString(STATE_ROWS, "{}"));
            ingredientRows.set(rows.ingredients);
            stepRows.set(rows.method);
            if (savedInstanceState.getBoolean(STATE_CHECK_NOTE)) checkNote.setVisibility(View.VISIBLE);
        } else {
            fill(recipe);
        }

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                confirmLeave();
            }
        });
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        Recipe rows = new Recipe();
        rows.ingredients.addAll(ingredientRows.get());
        rows.method.addAll(stepRows.get());
        out.putString(STATE_ROWS, com.yorkeskitchen.core.Json.write(com.yorkeskitchen.core.Codec.recipeJson(rows)));
        out.putBoolean(STATE_CHECK_NOTE, checkNote.getVisibility() == View.VISIBLE);
    }

    // ---------- food types ----------

    /** One row per ingredient with Speed / Free / HE / Not free to pick from, the guess already picked. */
    private void editFoodTypes() {
        LinearLayout form = Ui.form(this);
        java.util.List<String> staples = Store.get(this).settings.staples;
        java.util.Set<String> done = new java.util.HashSet<>();
        int shown = 0;
        for (Ingredient ing : ingredientRows.get()) {
            String name = ing.name;
            if (com.yorkeskitchen.core.Names.isStaple(name, staples) || !done.add(name)) continue;
            String current = !ing.foodType.isEmpty() ? ing.foodType : com.yorkeskitchen.core.FoodTypes.guess(name);

            android.widget.TextView label = new android.widget.TextView(this);
            label.setText(name);
            label.setTextSize(16);
            label.setPadding(0, Ui.dp(this, 12), 0, 0);
            form.addView(label);
            com.google.android.material.chip.ChipGroup group = Ui.chipGroup(this, true);
            group.setSelectionRequired(false);
            for (String type : com.yorkeskitchen.core.FoodTypes.ALL) {
                com.google.android.material.chip.Chip chip =
                        Ui.chip(group, com.yorkeskitchen.core.FoodTypes.label(type), type.equals(current));
                chip.setOnCheckedChangeListener((b, checked) -> {
                    if (checked) ingredientRows.setFoodType(name, type);
                    else ingredientRows.setFoodType(name, "");
                });
            }
            form.addView(group);
            shown++;
        }
        if (shown == 0) {
            Ui.toast(this, "Add the ingredients first");
            return;
        }
        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        scroll.addView(form);
        new MaterialAlertDialogBuilder(this)
                .setTitle("Speed, Free or Healthy Extra?")
                .setMessage("Our best guess is ticked. Change any that are wrong.")
                .setView(scroll)
                .setPositiveButton("Done", null)
                .show();
    }

    // ---------- form ----------

    private void fill(Recipe r) {
        name.setText(r.name);
        cuisine.setText(r.cuisine, false);
        protein.setText(r.protein, false);
        prep.setText(r.prepMinutes > 0 ? String.valueOf(r.prepMinutes) : "");
        cook.setText(r.cookMinutes > 0 ? String.valueOf(r.cookMinutes) : "");
        serves.setText(r.serves > 0 ? String.valueOf(r.serves) : "");
        ingredientRows.set(r.ingredients);
        stepRows.set(r.method);
        notes.setText(r.notes);
        collections.setText(String.join(", ", r.collections));
    }

    private void save() {
        String n = Ui.text(name);
        if (n.isEmpty()) {
            name.setError("Give it a name");
            name.requestFocus();
            return;
        }
        KitchenData d = Store.get(this);
        recipe.name = n;
        recipe.prepMinutes = Ui.number(prep, 0);
        recipe.cookMinutes = Ui.number(cook, 0);
        recipe.serves = Ui.number(serves, 0);
        recipe.ingredients.clear();
        recipe.ingredients.addAll(ingredientRows.get());
        recipe.checked = true; // someone has looked it over
        // typed in by hand while its photo was waiting (or couldn't be read): the laptop
        // needn't read it now
        if (!Recipe.AI_DONE.equals(recipe.aiStatus)) recipe.aiStatus = "";
        recipe.aiResult = "";
        recipe.method.clear();
        for (String line : stepRows.get()) {
            String step = line.trim().replaceFirst("^(?i)(step\\s*)?\\d{1,2}\\s*[.):\\-]\\s*", "");
            if (!step.isEmpty()) recipe.method.add(step);
        }
        recipe.notes = Ui.text(notes);
        recipe.collections.clear();
        for (String c : Ui.text(collections).split(",")) {
            String t = c.trim();
            if (!t.isEmpty() && !recipe.collections.contains(t)) recipe.collections.add(t);
        }
        recipe.cuisine = Ui.text(cuisine).isEmpty() ? Guesser.cuisine(recipe, d.settings.cuisines) : Ui.text(cuisine);
        recipe.protein = Ui.text(protein).isEmpty() ? Guesser.protein(recipe, d.settings.proteins) : Ui.text(protein);

        if (isNew) {
            d.recipes.add(recipe);
        } else {
            int idx = -1;
            for (int i = 0; i < d.recipes.size(); i++) if (d.recipes.get(i).id.equals(recipe.id)) idx = i;
            if (idx >= 0) d.recipes.set(idx, recipe); else d.recipes.add(recipe);
        }
        Store.save(this);
        ClaudeQueue.showQueued(this);
        if (isNew) {
            startActivity(new Intent(this, RecipeDetailActivity.class).putExtra(RecipeDetailActivity.EXTRA_ID, recipe.id));
        }
        finish();
    }

    private boolean hasWork() {
        return isNew && (!Ui.text(name).isEmpty() || !ingredientRows.isEmpty());
    }

    private void confirmLeave() {
        if (!hasWork()) {
            finish();
            return;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle("Leave without saving?")
                .setPositiveButton("Leave", (d, w) -> {
                    if (isNew) Photos.delete(recipe.dishPhotoPath); // a picture from a web import
                    finish();
                })
                .setNegativeButton("Keep editing", null)
                .show();
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            confirmLeave();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
