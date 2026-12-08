package com.yorkeskitchen;

import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RatingBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.yorkeskitchen.core.Ingredient;
import com.yorkeskitchen.core.KitchenData;
import com.yorkeskitchen.core.Recipe;

public class RecipeDetailActivity extends BaseActivity {
    public static final String EXTRA_ID = "recipe_id";
    /** Part of the demo tour: show this caption, scroll a little, then close by itself. */
    public static final String EXTRA_TOUR_CAPTION = "tourCaption";
    private static final int MENU_EDIT = 1, MENU_DELETE = 2, MENU_SHARE = 3;

    private Recipe recipe;
    /** People the ingredients are shown for (the − / + buttons). 0 until first shown. */
    private int people;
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
        String tour = getIntent().getStringExtra(EXTRA_TOUR_CAPTION);
        if (tour != null) {
            android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
            h.postDelayed(() -> {
                if (isFinishing()) return;
                com.google.android.material.snackbar.Snackbar bar = com.google.android.material.snackbar.Snackbar
                        .make(findViewById(android.R.id.content), tour, com.google.android.material.snackbar.Snackbar.LENGTH_INDEFINITE);
                android.widget.TextView t = bar.getView().findViewById(com.google.android.material.R.id.snackbar_text);
                if (t != null) { t.setMaxLines(4); t.setTextSize(17); }
                bar.show();
            }, 300);
            h.postDelayed(() -> {
                View scroll = findViewById(R.id.scroll);
                if (scroll != null) scroll.scrollBy(0, Ui.dp(this, 420));
            }, 3000);
            h.postDelayed(this::finish, 6700);
        }
        if (recipe == null) {
            finish();
            return;
        }
        bind(d);
    }

    private void bind(KitchenData d) {
        setTitle("");
        ((TextView) findViewById(R.id.name)).setText(recipe.name);

        // added in a batch: look it over, then mark it checked (or fix it, which also checks it)
        findViewById(R.id.to_check).setVisibility(recipe.checked ? View.GONE : View.VISIBLE);
        TextView checkText = findViewById(R.id.to_check_text);
        if (com.yorkeskitchen.core.Recipe.AI_WAITING.equals(recipe.aiStatus)) {
            checkText.setText("⏳ Waiting for Claude on the laptop. This is the phone's quick reading for now; "
                    + "it fills itself in next time the laptop is on, and you'll get a notification.");
        } else if (com.yorkeskitchen.core.Recipe.AI_DONE.equals(recipe.aiStatus)) {
            checkText.setText("✨ Read by Claude. Give it a quick look against the card.");
        } else if (recipe.aiStatus.startsWith("failed")) {
            checkText.setText("Claude couldn't read this one (" + recipe.aiStatus.replaceFirst("^failed:\\s*", "")
                    + "). This is the phone's reading: fix anything that's wrong, or try Claude again.");
        } else {
            checkText.setText("Not checked yet. It was read from a photo, so look over the ingredients and method against the card.");
        }
        // Claude couldn't read it (e.g. the usage limit ran out): put it back in the laptop's queue
        View retry = findViewById(R.id.to_check_retry);
        retry.setVisibility(recipe.aiStatus.startsWith("failed") ? View.VISIBLE : View.GONE);
        retry.setOnClickListener(v -> {
            ClaudeQueue.queue(recipe);
            Store.save(this);
            ClaudeQueue.showQueued(this);
            Ui.toast(this, "Back in the queue: the laptop reads it next time it can");
            bind(Store.get(this));
        });
        findViewById(R.id.to_check_edit).setOnClickListener(v -> startActivity(
                new Intent(this, RecipeEditActivity.class).putExtra(RecipeEditActivity.EXTRA_ID, recipe.id)));
        findViewById(R.id.to_check_ok).setOnClickListener(v -> {
            recipe.checked = true;
            Store.save(this);
            findViewById(R.id.to_check).setVisibility(View.GONE);
            Ui.toast(this, "Marked as checked");
        });

        // little facts under the picture
        com.google.android.material.chip.ChipGroup facts = findViewById(R.id.facts);
        facts.removeAllViews();
        java.util.List<String> chips = new java.util.ArrayList<>();
        if (!recipe.cuisine.isEmpty()) chips.add("🌍 " + recipe.cuisine);
        if (!recipe.protein.isEmpty()) chips.add(com.yorkeskitchen.core.RecipeLook.emoji(recipe) + " " + recipe.protein);
        if (recipe.totalMinutes() > 0) chips.add("⏱ " + Ui.minutes(recipe.totalMinutes()));
        if (recipe.serves > 0) chips.add("🍽 Serves " + recipe.serves);
        for (String c : recipe.collections) chips.add("📁 " + c);
        for (String label : chips) {
            com.google.android.material.chip.Chip chip = new com.google.android.material.chip.Chip(this);
            chip.setText(label);
            chip.setClickable(false);
            facts.addView(chip);
        }
        String food = Ui.foodSummary(recipe, d.settings.staples);
        String cost = PriceSource.costText(this, recipe);
        com.yorkeskitchen.core.SlimmingCheck check = com.yorkeskitchen.core.SlimmingCheck.of(recipe, d.settings.staples);
        String sw = recipe.ingredients.isEmpty() ? "" : (check.level.equals(com.yorkeskitchen.core.SlimmingCheck.GREAT)
                ? check.headline() : check.headline() + " · tap for swaps");
        String meta = sw + (food.isEmpty() ? "" : (sw.isEmpty() ? "" : "\n") + "🥗 " + food)
                + (cost.isEmpty() ? "" : "\n💷 " + cost);
        TextView metaView = findViewById(R.id.meta);
        metaView.setText(meta);
        metaView.setOnClickListener(check.swaps.isEmpty() ? null : v -> {
            StringBuilder swaps = new StringBuilder("To make it Slimming World friendly:\n");
            for (String s : check.swaps) swaps.append("\n•  ").append(s);
            Sheet.of(this, "Swaps", swaps.toString()).show();
        });
        metaView.setVisibility(meta.isEmpty() ? View.GONE : View.VISIBLE);

        // Big picture at the top: your photo of the dish, or generated artwork
        ImageView hero = findViewById(R.id.hero);
        hero.setImageDrawable(RecipeArt.forRecipe(this, recipe, 1400));
        hero.setOnClickListener(recipe.dishPhotoPath.isEmpty() ? null : v -> showBig(recipe.dishPhotoPath));
        MaterialButton dish = findViewById(R.id.dish_photo);
        dish.setText(recipe.dishPhotoPath.isEmpty() ? "📷  Add dish photo" : "📷  Change");
        dish.setOnClickListener(v -> {
            Sheet s = Sheet.of(this, "Photo of the dish", "Shows on the recipe and syncs to the family.")
                    .action("📷", "Take a photo", this::startDishCamera)
                    .action("🖼", "Choose from gallery", () -> pickDish.launch("image/*"));
            if (!recipe.dishPhotoPath.isEmpty()) s.action("🗑", "Remove it", () -> setDishPhoto(""));
            s.show();
        });

        // The photographed pages of the original recipe, to check against
        LinearLayout pages = findViewById(R.id.pages);
        pages.removeAllViews();
        java.util.List<String> paths = recipe.pagePhotos();
        int shown = 0;
        for (String path : paths) {
            Bitmap b = Photos.cached(path, 400);
            if (b == null) continue;
            com.google.android.material.imageview.ShapeableImageView iv =
                    new com.google.android.material.imageview.ShapeableImageView(this);
            iv.setShapeAppearanceModel(com.google.android.material.shape.ShapeAppearanceModel.builder()
                    .setAllCornerSizes(Ui.dp(this, 12)).build());
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setImageBitmap(b);
            iv.setOnClickListener(v -> showBig(path));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, 110), Ui.dp(this, 150));
            lp.setMarginEnd(Ui.dp(this, 10));
            pages.addView(iv, lp);
            shown++;
        }
        findViewById(R.id.pages_title).setVisibility(shown == 0 ? View.GONE : View.VISIBLE);
        findViewById(R.id.pages_scroll).setVisibility(shown == 0 ? View.GONE : View.VISIBLE);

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
                startActivity(new Intent(this, CookActivity.class).putExtra(CookActivity.EXTRA_ID, recipe.id)
                        .putExtra(CookActivity.EXTRA_PEOPLE, people))); // cook for the number chosen here

        showIngredients(d);

        LinearLayout method = findViewById(R.id.method);
        method.removeAllViews();
        for (int i = 0; i < recipe.method.size(); i++) {
            View step = getLayoutInflater().inflate(R.layout.step, method, false);
            ((TextView) step.findViewById(R.id.number)).setText(String.valueOf(i + 1));
            ((TextView) step.findViewById(R.id.text)).setText(recipe.method.get(i));
            method.addView(step);
        }
        if (recipe.method.isEmpty()) {
            TextView none = new TextView(this);
            none.setText("None added");
            method.addView(none);
        }

        TextView notes = findViewById(R.id.notes);
        notes.setVisibility(recipe.notes.isEmpty() ? View.GONE : View.VISIBLE);
        notes.setText(recipe.notes);

        // the note from last time you cooked it
        TextView lastNote = findViewById(R.id.last_note);
        com.yorkeskitchen.core.HistoryEntry withNote = null;
        for (com.yorkeskitchen.core.HistoryEntry h : d.history) {
            if (h.recipeId.equals(recipe.id) && !h.note.isEmpty()
                    && (withNote == null || h.date.compareTo(withNote.date) > 0)) withNote = h;
        }
        lastNote.setVisibility(withNote == null ? View.GONE : View.VISIBLE);
        if (withNote != null) lastNote.setText("📝  " + Ui.prettyDate(withNote.date) + ": " + withNote.note);

        int times = d.timesCooked(recipe.id);
        String last = d.lastCooked(recipe.id);
        ((TextView) findViewById(R.id.history)).setText(times == 0 ? "Not cooked yet"
                : "Cooked " + times + (times == 1 ? " time" : " times") + ", last on " + Ui.prettyDate(last));
    }

    /**
     * Each ingredient on its own row: a coloured Speed / Free / HE badge after the name,
     * and on the right its price from Trolley Trends, "not priced", or "staple".
     */
    private void showIngredients(KitchenData d) {
        if (people == 0) people = recipe.serves > 0 ? Math.max(1, d.settings.householdSize) : 0;
        TextView label = findViewById(R.id.people_label);
        View minus = findViewById(R.id.people_minus), plus = findViewById(R.id.people_plus);
        boolean canScale = recipe.serves > 0;
        minus.setVisibility(canScale ? View.VISIBLE : View.GONE);
        plus.setVisibility(canScale ? View.VISIBLE : View.GONE);
        label.setText(canScale ? "For " + people : "");
        TextView check = findViewById(R.id.scale_check);
        check.setText(CookActivity.scaleWarning(recipe.serves, people, false));
        check.setVisibility(check.getText().length() > 0 ? View.VISIBLE : View.GONE);
        minus.setOnClickListener(v -> { if (people > 1) { people--; showIngredients(d); } });
        plus.setOnClickListener(v -> { if (people < 20) { people++; showIngredients(d); } });
        // the recipe scaled to the number of people chosen
        Recipe shown = canScale ? com.yorkeskitchen.core.Portions.scaled(recipe,
                com.yorkeskitchen.core.Portions.factor(recipe, people, false)) : recipe;

        LinearLayout box = findViewById(R.id.ingredients);
        box.removeAllViews();
        boolean pricing = PriceSource.pricingOn(this);
        java.util.List<com.yorkeskitchen.core.Pricing.Line> lines = PriceSource.breakdown(this, shown);
        if (lines.isEmpty()) {
            TextView none = new TextView(this);
            none.setText("None added");
            box.addView(none);
        }
        int priced = 0, toPrice = 0;
        for (com.yorkeskitchen.core.Pricing.Line line : lines) {
            Ingredient i = line.ingredient;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            int pad = Ui.dp(this, 6);
            row.setPadding(0, pad, 0, pad);

            android.text.SpannableStringBuilder text = new android.text.SpannableStringBuilder("•  " + i.text);
            String type = com.yorkeskitchen.core.FoodTypes.of(i);
            if (!type.isEmpty() && !line.staple) {
                int start = text.length();
                text.append("  ").append(com.yorkeskitchen.core.FoodTypes.badge(type));
                text.setSpan(new android.text.style.ForegroundColorSpan(Ui.foodTypeColor(type)), start, text.length(), 0);
                text.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), start, text.length(), 0);
            }
            TextView name = new TextView(this);
            name.setText(text);
            name.setTextSize(17);
            row.addView(name, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            if (pricing) {
                TextView price = new TextView(this);
                price.setBackgroundResource(R.drawable.price_bg);
                price.setPadding(Ui.dp(this, 10), Ui.dp(this, 3), Ui.dp(this, 10), Ui.dp(this, 3));
                price.setTextSize(13);
                if (line.skipped) {
                    price.setText("skipped");
                    price.setAlpha(0.5f);
                } else if (line.priced()) {
                    priced++;
                    toPrice++;
                    price.setText((line.manual ? "✎ " : "✓ ")
                            + com.yorkeskitchen.core.Pricing.money(Math.max(1, line.pence)));
                    price.setTextColor(0xFF3FA65C);
                    price.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
                } else if (line.staple) {
                    price.setText("staple");
                    price.setAlpha(0.5f);
                } else {
                    toPrice++;
                    price.setText("+ add price");
                    price.setAlpha(0.7f);
                }
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                lp.setMarginStart(Ui.dp(this, 8));
                row.addView(price, lp);
            }
            // tap any ingredient to see or fix its price
            String ingredientName = i.name.isEmpty() ? i.text : i.name;
            row.setOnClickListener(v -> PriceDialogs.edit(this, ingredientName, line, this::reload));
            box.addView(row);
        }
        TextView key = findViewById(R.id.price_key);
        key.setVisibility(pricing && toPrice > 0 ? View.VISIBLE : View.GONE);
        key.setText(priced + " of " + toPrice + " ingredients priced. "
                + "Tap any ingredient to see where its price came from or set it yourself.");
    }

    private void showBig(String path) {
        ImageView big = new ImageView(this);
        big.setAdjustViewBounds(true);
        big.setImageBitmap(Photos.load(path, 2400));
        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        scroll.addView(big);
        new MaterialAlertDialogBuilder(this).setView(scroll).setPositiveButton("Close", null).show();
    }

    // ---------- dish photo ----------

    private android.net.Uri cameraUri;

    private final androidx.activity.result.ActivityResultLauncher<String> cameraPermission =
            registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
                    granted -> { if (granted) launchDishCamera(); });

    private final androidx.activity.result.ActivityResultLauncher<android.net.Uri> takeDish =
            registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.TakePicture(),
                    ok -> { if (ok != null && ok && cameraUri != null) keepDish(cameraUri); });

    private final androidx.activity.result.ActivityResultLauncher<String> pickDish =
            registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.GetContent(),
                    uri -> { if (uri != null) keepDish(uri); });

    private void startDishCamera() {
        if (androidx.core.content.ContextCompat.checkSelfPermission(this, android.Manifest.permission.CAMERA)
                == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            launchDishCamera();
        } else {
            cameraPermission.launch(android.Manifest.permission.CAMERA);
        }
    }

    private void launchDishCamera() {
        java.io.File dir = new java.io.File(getCacheDir(), "scans");
        dir.mkdirs();
        java.io.File f = new java.io.File(dir, "dish-" + System.currentTimeMillis() + ".jpg");
        cameraUri = androidx.core.content.FileProvider.getUriForFile(this, getPackageName() + ".files", f);
        takeDish.launch(cameraUri);
    }

    private void keepDish(android.net.Uri uri) {
        try {
            setDishPhoto(Photos.keepCopyAs(this, uri, recipe.id + "-dish"));
        } catch (java.io.IOException e) {
            Ui.toast(this, "Couldn't save the photo");
        }
    }

    private void setDishPhoto(String path) {
        Photos.delete(recipe.dishPhotoPath);
        recipe.dishPhotoPath = path;
        Store.save(this);
        reload();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        if (cameraUri != null) out.putString("camera_uri", cameraUri.toString());
    }

    @Override
    protected void onRestoreInstanceState(@NonNull Bundle in) {
        super.onRestoreInstanceState(in);
        String u = in.getString("camera_uri");
        if (u != null) cameraUri = android.net.Uri.parse(u);
    }

    private void updateFavourite(MaterialButton fav) {
        fav.setText(recipe.favourite ? "♥ Favourite" : "♡ Favourite");
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        menu.add(0, MENU_EDIT, 0, "Edit").setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM);
        menu.add(0, MENU_SHARE, 1, "Share or print").setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM);
        menu.add(0, MENU_DELETE, 2, "Delete");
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
        if (item.getItemId() == MENU_SHARE) {
            RecipeShare.show(this, recipe);
            return true;
        }
        if (item.getItemId() == MENU_DELETE) {
            Ui.confirm(this, "Delete " + recipe.name + "?",
                    "It's removed from your recipes and this week's plan. Your history keeps its name.", "Delete", () -> {
                        KitchenData d = Store.get(this);
                        d.recipes.remove(recipe);
                        if (d.plan != null) d.plan.meals.removeIf(m -> m.recipeId.equals(recipe.id));
                        for (String path : recipe.pagePhotos()) Photos.delete(path);
                        Photos.delete(recipe.dishPhotoPath);
                        Store.save(this);
                        finish();
                    });
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
