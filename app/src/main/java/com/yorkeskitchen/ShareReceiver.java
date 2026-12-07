package com.yorkeskitchen;

import android.content.Intent;
import android.os.Bundle;

/**
 * Shows up as "Yorke's Kitchen" when you share a link from your browser.
 * Reads the recipe from the link, then opens it to check and save.
 */
public class ShareReceiver extends BaseActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Intent i = getIntent();
        String url = WebImport.findUrl(i.getStringExtra(Intent.EXTRA_TEXT));
        if (url.isEmpty()) {
            Ui.toast(this, "No web link to add");
            finish();
            return;
        }
        startActivity(new Intent(this, MainActivity.class)
                .putExtra(MainActivity.EXTRA_IMPORT_URL, url)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
        finish();
    }
}
