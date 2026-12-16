package com.yorkeskitchen;

import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.google.android.material.button.MaterialButton;
import com.yorkeskitchen.core.Ids;
import com.yorkeskitchen.core.Ingredient;
import com.yorkeskitchen.core.IngredientBook;
import com.yorkeskitchen.core.KitchenData;
import com.yorkeskitchen.core.Recipe;
import com.yorkeskitchen.core.RecipeAsk;

/**
 * One brand-new recipe from New ideas: its ingredients and method, with "Add to our
 * recipes" (it becomes one of yours, in the "New idea" collection) or "Not for us".
 */
public class IdeaActivity extends BaseActivity {
    public static final String EXTRA_ASK = "ask";
    public static final String EXTRA_RECIPE = "recipe";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        KitchenData d = Store.get(this);
        RecipeAsk ask = NewIdeas.get(this).find(getIntent().getStringExtra(EXTRA_ASK));
        Recipe found = null;
        if (ask != null) {
            for (Recipe r : ask.recipes(IngredientBook.known(d))) {
                if (r.id.equals(getIntent().getStringExtra(EXTRA_RECIPE))) found = r;
            }
        }
        if (found == null) {
            Ui.toast(this, "That idea isn't there any more");
            finish();
            return;
        }
        Recipe r = found;
        setTitle("New idea");

        LinearLayout page = Ui.form(this);
        // a drawn picture of the dish (there's no photo yet: it hasn't been cooked)
        ImageView art = new ImageView(this);
        art.setImageDrawable(new RecipeArt(r));
        art.setScaleType(ImageView.ScaleType.CENTER_CROP);
        LinearLayout.LayoutParams artLp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 200));
        artLp.bottomMargin = Ui.dp(this, 16);
        page.addView(art, artLp);
        page.addView(text(r.name, 26, true));
        page.addView(text(Ui.summary(r), 15, false));
        if (!r.notes.isEmpty()) {
            // what it's like, so you know what you're getting into
            TextView about = text(r.notes, 16, false);
            about.setPadding(0, Ui.dp(this, 12), 0, 0);
            page.addView(about);
        }

        page.addView(heading("Ingredients"));
        for (Ingredient i : r.ingredients) page.addView(text("•  " + IngredientBook.line(i), 16, false));
        page.addView(heading("Method"));
        int n = 1;
        for (String step : r.method) page.addView(text(n++ + ".  " + step, 16, false));

        MaterialButton add = Ui.tonalButton(page, "＋  Add to our recipes");
        add.setOnClickListener(v -> {
            Recipe mine = r.copy();
            mine.id = Ids.newId();
            if (!mine.collections.contains("New idea")) mine.collections.add("New idea");
            mine.checked = true;
            d.recipes.add(mine);
            Store.save(this);
            NewIdeas.get(this).decide(ask, r.name, true);
            Ui.toast(this, "Added to your recipes");
            startActivity(new Intent(this, RecipeDetailActivity.class).putExtra(RecipeDetailActivity.EXTRA_ID, mine.id));
            finish();
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 56));
        lp.topMargin = Ui.dp(this, 24);
        page.addView(add, lp);
        MaterialButton no = new MaterialButton(this, null, com.google.android.material.R.attr.borderlessButtonStyle);
        no.setText("Not for us");
        no.setOnClickListener(v -> {
            NewIdeas.get(this).decide(ask, r.name, false);
            finish();
        });
        page.addView(no);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(page);
        setContentView(scroll);
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }

    private TextView heading(String t) {
        TextView v = text(t, 18, true);
        v.setPadding(0, Ui.dp(this, 20), 0, Ui.dp(this, 6));
        return v;
    }

    private TextView text(String t, int sp, boolean bold) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextSize(sp);
        v.setPadding(0, Ui.dp(this, 3), 0, Ui.dp(this, 3));
        if (bold) v.setTypeface(v.getTypeface(), Typeface.BOLD);
        return v;
    }
}
