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

public class MainActivity extends AppCompatActivity {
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
        if (savedInstanceState == null) {
            nav.setSelectedItemId(R.id.nav_recipes);
            // First time only: offer to link phones. After that it lives in Settings.
            if (sync.isAvailable() && sync.code().isEmpty() && !sync.hasAskedOnce()) {
                SyncDialogs.setup(this, () -> scanHousehold.launch(
                        SyncDialogs.scanOptions("Scan the household code on the other phone")));
            }
        } else {
            setTitle(titleFor(nav.getSelectedItemId()));
        }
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
        if (id == R.id.nav_week) return "This week";
        if (id == R.id.nav_shopping) return "Shopping list";
        if (id == R.id.nav_kitchen) return "Fridge, freezer & cupboard";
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
        if (item.getItemId() == R.id.menu_settings) {
            startActivity(new Intent(this, SettingsActivity.class));
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
