package com.yorkeskitchen;

import android.content.Intent;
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
    private BottomNavigationView nav;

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
        if (savedInstanceState == null) {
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
        if (item.getItemId() == R.id.menu_settings) {
            startActivity(new Intent(this, SettingsActivity.class));
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
