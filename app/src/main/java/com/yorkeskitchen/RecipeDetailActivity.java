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
        String food = Ui.foodSummary(recipe, d.settings.staples);
        String cost = PriceSource.costText(this, recipe);
        ((TextView) findViewById(R.id.meta)).setText(Ui.summary(recipe) + (food.isEmpty() ? "" : "\n" + food)
                + (cost.isEmpty() ? "" : "\n💷 " + cost));

        // Big picture at the top: your photo of the dish, or generated artwork
        com.google.android.material.imageview.ShapeableImageView hero = findViewById(R.id.hero);
        hero.setShapeAppearanceModel(com.google.android.material.shape.ShapeAppearanceModel.builder()
                .setAllCornerSizes(Ui.dp(this, 24)).build());
        hero.setImageDrawable(RecipeArt.forRecipe(this, recipe, 1400));
        hero.setOnClickListener(recipe.dishPhotoPath.isEmpty() ? null : v -> showBig(recipe.dishPhotoPath));
        MaterialButton dish = findViewById(R.id.dish_photo);
        dish.setText(recipe.dishPhotoPath.isEmpty() ? "📷  Add dish photo" : "📷  Change");
        dish.setOnClickListener(v -> new MaterialAlertDialogBuilder(this)
                .setTitle("Photo of the dish")
                .setItems(recipe.dishPhotoPath.isEmpty()
                                ? new String[]{"Take a photo", "Choose from gallery"}
                                : new String[]{"Take a photo", "Choose from gallery", "Remove it"},
                        (dlg, which) -> {
                            if (which == 0) startDishCamera();
                            else if (which == 1) pickDish.launch("image/*");
                            else setDishPhoto("");
                        })
                .show());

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
                startActivity(new Intent(this, CookActivity.class).putExtra(CookActivity.EXTRA_ID, recipe.id)));

        showIngredients(d);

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

    /**
     * Each ingredient on its own row: a coloured Speed / Free / HE badge after the name,
     * and on the right its price from Trolley Trends, "not priced", or "staple".
     */
    private void showIngredients(KitchenData d) {
        LinearLayout box = findViewById(R.id.ingredients);
        box.removeAllViews();
        java.util.List<com.yorkeskitchen.core.Pricing.Price> prices = PriceSource.get(this);
        boolean pricing = !prices.isEmpty();
        java.util.List<com.yorkeskitchen.core.Pricing.Line> lines =
                com.yorkeskitchen.core.Pricing.breakdown(recipe, prices, d.settings.staples);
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
                if (line.staple) {
                    price.setText("staple");
                    price.setAlpha(0.5f);
                } else if (line.priced()) {
                    priced++;
                    toPrice++;
                    price.setText("✓ " + com.yorkeskitchen.core.Pricing.money(Math.max(1, line.pence)));
                    price.setTextColor(0xFF3FA65C);
                    price.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
                    com.yorkeskitchen.core.Pricing.Price p = line.product;
                    row.setOnClickListener(v -> Ui.toast(this, "Priced from " + p.product + " ("
                            + com.yorkeskitchen.core.Pricing.money(p.pence) + ", bought " + p.times + "×)"));
                } else {
                    toPrice++;
                    price.setText("not priced");
                    price.setAlpha(0.6f);
                }
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                lp.setMarginStart(Ui.dp(this, 8));
                row.addView(price, lp);
            }
            box.addView(row);
        }
        TextView key = findViewById(R.id.price_key);
        key.setVisibility(pricing && toPrice > 0 ? View.VISIBLE : View.GONE);
        key.setText(priced + " of " + toPrice + " ingredients priced from Trolley Trends. "
                + "Tap a priced one to see which product it used.");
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
