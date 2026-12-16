package com.yorkeskitchen;

import android.content.Intent;
import android.view.View;

import com.yorkeskitchen.core.KitchenData;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;

import androidx.activity.result.ActivityResultLauncher;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.journeyapps.barcodescanner.ScanContract;
import com.journeyapps.barcodescanner.ScanOptions;

public class MainActivity extends BaseActivity {
    /** A web link shared from the browser, to import as a recipe. */
    public static final String EXTRA_IMPORT_URL = "import_url";
    /** A tab to open (its menu id), e.g. New ideas from a notification. */
    public static final String EXTRA_TAB = "tab";
    private BottomNavigationView nav;
    /** Start with the demo tour playing (Settings → Make a demo video). */
    public static final String EXTRA_TOUR = "tour";
    private final android.os.Handler tourTimer = new android.os.Handler(android.os.Looper.getMainLooper());

    private final ActivityResultLauncher<ScanOptions> scanHousehold = registerForActivityResult(
            new ScanContract(), result -> {
                if (result.getContents() != null) SyncDialogs.joinCode(this, result.getContents());
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        nav = findViewById(R.id.bottom_nav);
        nav.setOnItemSelectedListener(item -> {
            showTab(item.getItemId());
            return true;
        });
        Sync sync = Sync.get(this);
        sync.start();
        Updates.cleanUp(this);
        handleImport(getIntent());
        if (savedInstanceState == null) Updates.check(this, false);
        if (savedInstanceState == null && getIntent().getBooleanExtra(EXTRA_TOUR, false)) {
            showTab(R.id.nav_recipes);
            playTour();
        } else if (savedInstanceState == null && getIntent().getIntExtra(EXTRA_TAB, 0) != 0) {
            nav.setSelectedItemId(getIntent().getIntExtra(EXTRA_TAB, 0));
        } else if (savedInstanceState == null) {
            showTab(R.id.nav_recipes);
            // First time only: say hello, then offer to link phones. After that it lives in Settings.
            android.content.SharedPreferences prefs = getSharedPreferences("app", MODE_PRIVATE);
            if (!prefs.getBoolean("welcomed", false)) {
                prefs.edit().putBoolean("welcomed", true).apply();
                welcome(sync);
            }
        } else {
            setTitle(titleFor(nav.getSelectedItemId()));
        }
    }

    private void welcome(Sync sync) {
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle("Welcome to Yorke's Kitchen")
                .setMessage("1. Recipes: tap Add recipe and photograph your recipes.\n"
                        + "2. This week: the wizard picks up to 5 meals.\n"
                        + "3. Shopping: everything you need, added up.\n"
                        + "4. Kitchen: what's in the fridge and freezer.\n\n"
                        + "Settings (top right ⋮) has your household code, lists and more.")
                .setPositiveButton("Let's go", (d, w) -> {
                    if (sync.isAvailable() && sync.code().isEmpty()) {
                        SyncDialogs.setup(this, () -> scanHousehold.launch(
                                SyncDialogs.scanOptions("Scan the household code on the other phone")));
                    }
                })
                .setCancelable(false)
                .show();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleImport(intent);
        if (intent != null && intent.getIntExtra(EXTRA_TAB, 0) != 0) nav.setSelectedItemId(intent.getIntExtra(EXTRA_TAB, 0));
        if (intent != null && intent.getBooleanExtra(EXTRA_TOUR, false)) {
            intent.removeExtra(EXTRA_TOUR);
            onResume(); // the "Demo mode" subtitle
            nav.setSelectedItemId(R.id.nav_recipes);
            playTour();
        }
    }

    private void handleImport(Intent intent) {
        String url = intent == null ? null : intent.getStringExtra(EXTRA_IMPORT_URL);
        if (url == null || url.isEmpty()) return;
        intent.removeExtra(EXTRA_IMPORT_URL);
        WebImport.fetch(this, url);
    }

    /** Switches tab as if the user tapped it. */
    public void selectTab(int id) {
        nav.setSelectedItemId(id);
    }

    private void showTab(int id) {
        Fragment f;
        if (id == R.id.nav_week) f = new WeekFragment();
        else if (id == R.id.nav_shopping) f = new ShoppingFragment();
        else if (id == R.id.nav_kitchen) f = new KitchenFragment();
        else if (id == R.id.nav_ideas) f = new NewIdeasFragment();
        else f = new RecipesFragment();
        getSupportFragmentManager().beginTransaction().replace(R.id.container, f).commit();
        setTitle(titleFor(id));
    }

    private String titleFor(int id) {
        // each tab has its own big heading, so the bar just carries the app name
        return getString(R.string.app_name);
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.main, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == R.id.menu_history) {
            startActivity(new Intent(this, HistoryActivity.class));
            return true;
        }
        if (item.getItemId() == R.id.menu_stats) {
            startActivity(new Intent(this, StatsActivity.class));
            return true;
        }
        if (item.getItemId() == R.id.menu_delete_recipes) {
            MassDelete.recipes(this);
            return true;
        }
        if (item.getItemId() == R.id.menu_clear_kitchen) {
            MassDelete.kitchen(this);
            return true;
        }
        if (item.getItemId() == R.id.menu_quiz) {
            startActivity(new Intent(this, QuizActivity.class));
            return true;
        }
        if (item.getItemId() == R.id.menu_ideas) {
            startActivity(new Intent(this, IdeasActivity.class));
            return true;
        }
        if (item.getItemId() == R.id.menu_settings) {
            startActivity(new Intent(this, SettingsActivity.class));
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    // ---------- demo ----------

    @Override
    protected void onResume() {
        super.onResume();
        if (getSupportActionBar() != null) {
            getSupportActionBar().setSubtitle(Store.isDemo() ? "Demo mode · made-up recipes" : null);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        tourTimer.removeCallbacksAndMessages(null);
    }

    /**
     * A 40-second captioned tour through the tabs, to screen-record as a video to share.
     * Each step shows a tab with a caption; the last opens a recipe.
     */
    private void playTour() {
        android.widget.TextView caption = findViewById(R.id.tour_caption);
        Object[][] steps = {
                {R.id.nav_recipes, "Yorke's Kitchen\nour Slimming World recipes, all in one place"},
                {R.id.nav_recipes, "Add a recipe from a photo of the card,\na web page, or lots of cards at once"},
                {R.id.nav_week, "Plan the week in a few taps,\nor let it plan for you"},
                {R.id.nav_shopping, "One shopping list for the week,\nsorted by aisle and priced up"},
                {R.id.nav_kitchen, "What's in the fridge, freezer and cupboard,\nand what we can make with it"},
                {0, "Every recipe: ingredients for any number of people,\na step-by-step cook mode and timers"},
                {R.id.nav_recipes, "Synced between our phones.\nYorke's Kitchen"},
        };
        long at = 300;
        for (Object[] step : steps) {
            int tab = (Integer) step[0];
            String text = (String) step[1];
            tourTimer.postDelayed(() -> {
                caption.setText(text);
                caption.setVisibility(View.VISIBLE);
                if (tab != 0) {
                    nav.setSelectedItemId(tab);
                } else {
                    // a recipe's own screen, closing itself after a few seconds
                    KitchenData d = Store.get(this);
                    if (!d.recipes.isEmpty()) {
                        startActivity(new Intent(this, RecipeDetailActivity.class)
                                .putExtra(RecipeDetailActivity.EXTRA_ID, d.recipes.get(0).id)
                                .putExtra(RecipeDetailActivity.EXTRA_TOUR_CAPTION, text));
                    }
                }
            }, at);
            at += tab == 0 ? 7000 : 5500;
        }
        tourTimer.postDelayed(() -> caption.setVisibility(View.GONE), at);
    }
}
