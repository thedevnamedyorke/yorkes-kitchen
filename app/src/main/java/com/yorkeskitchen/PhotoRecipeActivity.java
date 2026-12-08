package com.yorkeskitchen;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.yorkeskitchen.core.KitchenData;
import com.yorkeskitchen.core.Recipe;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Adding recipes from photos. The phone doesn't try to read them: each photo is saved
 * as a recipe "Awaiting processing" (greyed out), its photo goes up with the household
 * sync, and the laptop (pc-reader/) turns it into the recipe. Then it shows
 * "Ready to check", with a notification.
 *
 * Camera: take a page, then add more pages (the back of a card) or send it off.
 * Gallery: pick one photo or lots; lots can be one recipe each or the pages of one.
 */
public class PhotoRecipeActivity extends BaseActivity {
    /** "camera" or "gallery". */
    public static final String EXTRA_MODE = "mode";
    private static final String STATE_PAGES = "pages";
    private static final String STATE_CAMERA = "camera";

    /** Photos of the recipe taken so far (camera), as content uris. */
    private ArrayList<String> pages = new ArrayList<>();
    private Uri cameraUri;
    private LinearLayout strip;
    private TextView summary;
    private View buttons;

    private final ActivityResultLauncher<String> cameraPermission = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) launchCamera();
                else {
                    Ui.toast(this, "The camera is needed to photograph recipes. You can pick from the gallery instead.");
                    if (pages.isEmpty()) finish();
                }
            });

    private final ActivityResultLauncher<Uri> takePicture = registerForActivityResult(
            new ActivityResultContracts.TakePicture(), ok -> {
                if (ok != null && ok && cameraUri != null) {
                    pages.add(cameraUri.toString());
                    showPages();
                } else if (pages.isEmpty()) {
                    finish();
                }
            });

    private final ActivityResultLauncher<String> pickPhotos = registerForActivityResult(
            new ActivityResultContracts.GetMultipleContents(), uris -> {
                if (uris == null || uris.isEmpty()) {
                    finish();
                    return;
                }
                if (uris.size() == 1) {
                    save(List.of(uris), false);
                    return;
                }
                int n = uris.size();
                Sheet.of(this, n + " photos")
                        .action("📚", n + " separate recipes", "One photo of each recipe card", () -> save(uris, false))
                        .action("📄", "One recipe, " + n + " pages", "The front and back of one card, or a recipe over several pages",
                                () -> save(uris, true))
                        .show();
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle("Add from photos");
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);

        LinearLayout page = Ui.form(this);
        summary = new TextView(this);
        summary.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyLarge);
        page.addView(summary);
        HorizontalScrollView scroller = new HorizontalScrollView(this);
        strip = new LinearLayout(this);
        strip.setPadding(0, Ui.dp(this, 16), 0, Ui.dp(this, 16));
        scroller.addView(strip);
        page.addView(scroller);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        MaterialButton more = Ui.tonalButton(row, "📷  Add another page");
        more.setOnClickListener(v -> startCamera());
        row.addView(more);
        MaterialButton done = Ui.tonalButton(row, "✓  That's everything");
        done.setOnClickListener(v -> {
            List<Uri> uris = new ArrayList<>();
            for (String s : pages) uris.add(Uri.parse(s));
            save(uris, true);
        });
        row.addView(done);
        buttons = row;
        buttons.setVisibility(View.GONE);
        page.addView(row);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(page);
        setContentView(scroll);

        if (savedInstanceState != null) {
            ArrayList<String> saved = savedInstanceState.getStringArrayList(STATE_PAGES);
            if (saved != null) pages = saved;
            String cam = savedInstanceState.getString(STATE_CAMERA);
            if (cam != null) cameraUri = Uri.parse(cam);
            showPages();
            return;
        }
        if (!ready()) return;
        if ("gallery".equals(getIntent().getStringExtra(EXTRA_MODE))) pickPhotos.launch("image/*");
        else startCamera();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        out.putStringArrayList(STATE_PAGES, pages);
        if (cameraUri != null) out.putString(STATE_CAMERA, cameraUri.toString());
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }

    /**
     * Photos are read on the household laptop, so the phone has to be in a household.
     * Also asks to show notifications, for "ready to check".
     */
    private boolean ready() {
        if (Sync.get(this).code().isEmpty()) {
            new MaterialAlertDialogBuilder(this)
                    .setTitle("Join your household first")
                    .setMessage("Recipe photos are turned into recipes on the household's laptop, so this phone "
                            + "needs to be in your household. Settings → Household code.")
                    .setPositiveButton("Open Settings", (d, w) -> {
                        startActivity(new Intent(this, SettingsActivity.class));
                        finish();
                    })
                    .setNegativeButton("Cancel", (d, w) -> finish())
                    .setOnCancelListener(d -> finish())
                    .show();
            return false;
        }
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this,
                Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.POST_NOTIFICATIONS}, 41);
        }
        return true;
    }

    private void startCamera() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            launchCamera();
        } else {
            cameraPermission.launch(Manifest.permission.CAMERA);
        }
    }

    private void launchCamera() {
        File dir = new File(getCacheDir(), "scans");
        if (!dir.exists()) dir.mkdirs();
        File f = new File(dir, "scan-" + System.currentTimeMillis() + ".jpg");
        cameraUri = FileProvider.getUriForFile(this, getPackageName() + ".files", f);
        takePicture.launch(cameraUri);
    }

    /** The pages taken so far, with "add another page" or "that's everything". */
    private void showPages() {
        strip.removeAllViews();
        for (String s : pages) {
            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            Background.run(() -> {
                try (java.io.InputStream in = getContentResolver().openInputStream(Uri.parse(s))) {
                    android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
                    o.inSampleSize = 8; // a thumbnail is plenty
                    Bitmap b = android.graphics.BitmapFactory.decodeStream(in, null, o);
                    if (b != null) runOnUiThread(() -> iv.setImageBitmap(b));
                } catch (Exception ignored) {
                    // the thumbnail is only a reminder; the photo itself is still kept
                }
            }, null);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, 120), Ui.dp(this, 160));
            lp.setMarginEnd(Ui.dp(this, 10));
            strip.addView(iv, lp);
        }
        int n = pages.size();
        summary.setText(n == 0 ? "" : (n == 1 ? "1 page" : n + " pages")
                + ". Is there more to this recipe, like the back of the card?");
        buttons.setVisibility(n == 0 ? View.GONE : View.VISIBLE);
    }

    /**
     * Saves the photos as recipes awaiting processing: one recipe with them as its pages
     * ({@code asPages}), or one recipe per photo.
     */
    private void save(List<Uri> uris, boolean asPages) {
        buttons.setVisibility(View.GONE);
        summary.setText("Saving…");
        List<Recipe> made = new ArrayList<>();
        List<String> failed = new ArrayList<>();
        int firstNumber = 1;
        for (Recipe r : Store.get(this).recipes) if (r.name.startsWith("Recipe photo")) firstNumber++;
        final int start = firstNumber;
        Background.run(() -> {
            int photoNumber = start;
            Recipe current = null;
            for (int i = 0; i < uris.size(); i++) {
                if (current == null || !asPages) {
                    current = new Recipe();
                    current.name = "Recipe photo " + photoNumber++;
                    current.checked = false;
                    ClaudeQueue.queue(current);
                    made.add(current);
                }
                try {
                    String path = Photos.keepCopyAs(this, uris.get(i),
                            current.id + "-page" + (current.pagePhotos().size() + 1));
                    if (current.photoPath.isEmpty()) current.photoPath = path;
                    else current.extraPhotos.add(path);
                } catch (Exception e) {
                    failed.add("Photo " + (i + 1));
                    DeviceReport.problem(this, "Adding photos", "Couldn't copy a photo", e);
                }
            }
            made.removeIf(r -> r.photoPath.isEmpty());
        }, () -> {
            KitchenData d = Store.get(this);
            d.recipes.addAll(made);
            Store.save(this);
            ClaudeQueue.showQueued(this);
            if (!failed.isEmpty()) Ui.toast(this, String.join(", ", failed) + " couldn't be opened");
            if (made.size() == 1) {
                startActivity(new Intent(this, RecipeDetailActivity.class)
                        .putExtra(RecipeDetailActivity.EXTRA_ID, made.get(0).id));
            } else if (!made.isEmpty()) {
                Ui.toast(this, made.size() + " recipes awaiting processing. You'll get a notification as each is ready to check.");
            }
            finish();
        });
    }
}
