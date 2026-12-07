package com.yorkeskitchen;

import android.os.Bundle;

/**
 * Browse Slimming World and BBC Good Food and add a recipe from the page.
 * Opened from Recipes → Add recipe → Browse recipe sites. The page itself is
 * BrowseFragment; the phone's back button goes back a page until there are none left.
 */
public class BrowseActivity extends BaseActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        if (savedInstanceState == null) {
            getSupportFragmentManager().beginTransaction()
                    .replace(android.R.id.content, new BrowseFragment())
                    .commit();
        }
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish(); // the arrow at the top always closes Browse
        return true;
    }
}
