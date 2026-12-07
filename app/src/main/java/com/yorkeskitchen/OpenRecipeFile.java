package com.yorkeskitchen;

import android.net.Uri;
import android.os.Bundle;

import com.yorkeskitchen.core.Codec;
import com.yorkeskitchen.core.Ids;
import com.yorkeskitchen.core.KitchenData;
import com.yorkeskitchen.core.Recipe;

import java.io.InputStream;

/**
 * Opens a recipe file someone sent you ("Send to someone's Yorke's Kitchen")
 * and adds it to your recipes.
 */
public class OpenRecipeFile extends BaseActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Uri uri = getIntent().getData();
        if (uri == null && getIntent().getParcelableExtra(android.content.Intent.EXTRA_STREAM) instanceof Uri) {
            uri = getIntent().getParcelableExtra(android.content.Intent.EXTRA_STREAM);
        }
        Recipe r;
        try (InputStream in = uri == null ? null : getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IllegalArgumentException("Couldn't open the file");
            r = Codec.recipeFromFile(Store.readText(in));
        } catch (Exception e) {
            Ui.toast(this, e.getMessage() == null ? "That isn't a Yorke's Kitchen recipe" : e.getMessage());
            finish();
            return;
        }
        KitchenData d = Store.get(this);
        Recipe same = null;
        for (Recipe x : d.recipes) if (x.name.equalsIgnoreCase(r.name)) same = x;
        Recipe incoming = r;
        Recipe existing = same;
        Sheet sheet = Sheet.of(this, "Add " + r.name + "?", r.ingredients.size() + " ingredients · "
                + r.method.size() + " steps" + (existing != null ? "\n\nYou already have a recipe with this name." : ""));
        sheet.action("➕", existing == null ? "Add to my recipes" : "Add as another copy", () -> {
            incoming.id = Ids.newId();
            d.recipes.add(incoming);
            Store.save(this);
            open(incoming);
        });
        if (existing != null) {
            sheet.action("↻", "Replace mine", () -> {
                incoming.id = existing.id;
                incoming.photoPath = existing.photoPath;
                incoming.extraPhotos = existing.extraPhotos;
                incoming.dishPhotoPath = existing.dishPhotoPath;
                incoming.rating = existing.rating;
                incoming.favourite = existing.favourite;
                d.recipes.set(d.recipes.indexOf(existing), incoming);
                Store.save(this);
                open(incoming);
            });
        }
        sheet.action("✕", "Cancel", this::finish);
        sheet.show();
    }

    private void open(Recipe r) {
        startActivity(new android.content.Intent(this, RecipeDetailActivity.class)
                .putExtra(RecipeDetailActivity.EXTRA_ID, r.id));
        finish();
    }
}
