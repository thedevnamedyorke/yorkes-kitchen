package com.yorkeskitchen;

import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;

import com.google.android.material.button.MaterialButton;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import com.yorkeskitchen.core.Guesser;
import com.yorkeskitchen.core.IngredientBook;
import com.yorkeskitchen.core.KitchenData;
import com.yorkeskitchen.core.Recipe;
import com.yorkeskitchen.core.RecipeTextParser;

import java.util.ArrayList;
import java.util.List;

/**
 * Adds lots of recipes at once: pick a photo of each card from the gallery, and each
 * one is read and saved as a recipe marked "not checked yet". Check them later from
 * the "To check" filter on the Recipes tab. One photo = one recipe.
 */
public class BatchImportActivity extends BaseActivity {
    private TextRecognizer recognizer;
    private LinearLayout list;
    private TextView summary;
    private MaterialButton done;
    private final List<Uri> todo = new ArrayList<>();
    private int next, added, failed;
    private List<String> known;

    private final ActivityResultLauncher<String> pick = registerForActivityResult(
            new ActivityResultContracts.GetMultipleContents(), uris -> {
                if (uris == null || uris.isEmpty()) {
                    finish();
                    return;
                }
                todo.addAll(uris);
                start();
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle("Add lots of recipes");
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);

        LinearLayout page = Ui.form(this);
        summary = new TextView(this);
        summary.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyLarge);
        summary.setText("Pick a photo of each recipe card. Each photo becomes one recipe.");
        page.addView(summary);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 12));
        page.addView(list);
        done = Ui.tonalButton(page, "Done");
        page.addView(done);
        done.setVisibility(View.GONE);
        done.setOnClickListener(v -> finish());
        ScrollView scroll = new ScrollView(this);
        scroll.addView(page);
        setContentView(scroll);

        recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        known = IngredientBook.known(Store.get(this));
        if (savedInstanceState == null) pick.launch("image/*");
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (recognizer != null) recognizer.close();
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }

    private void start() {
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        summary.setText("Reading " + todo.size() + " photos. Keep this screen open: it takes a few seconds each.");
        readNext();
    }

    /** One photo at a time, so the phone doesn't run out of memory. */
    private void readNext() {
        if (isFinishing() || isDestroyed()) return;
        if (next >= todo.size()) {
            finished();
            return;
        }
        int number = next + 1;
        Uri uri = todo.get(next++);
        TextView line = new TextView(this);
        line.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyMedium);
        line.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));
        line.setText("⏳ Photo " + number + "…");
        list.addView(line);

        // keep a copy of the photo first: it's the recipe's picture, and what gets read
        String id = com.yorkeskitchen.core.Ids.newId();
        String path;
        try {
            path = Photos.keepCopyAs(this, uri, id + "-page1");
        } catch (Exception e) {
            failed(line, number, "couldn't open it");
            return;
        }
        if (ClaudeReader.on(this)) {
            line.setText("⏳ Photo " + number + ": Claude is reading it…");
            ClaudeReader.read(this, java.util.List.of(path), new ClaudeReader.Done() {
                @Override public void read(Recipe r) {
                    if (isFinishing()) return;
                    added(line, r, id, path);
                }

                @Override public void failed(String why) {
                    if (isFinishing()) return;
                    line.setText("⏳ Photo " + number + ": Claude couldn't (" + why + "), using the phone's reader…");
                    readOnPhone(line, number, id, path);
                }
            });
        } else {
            readOnPhone(line, number, id, path);
        }
    }

    private void readOnPhone(TextView line, int number, String id, String path) {
        InputImage image;
        try {
            image = InputImage.fromFilePath(this, Uri.fromFile(new java.io.File(path)));
        } catch (Exception e) {
            Photos.delete(path);
            failed(line, number, "couldn't open it");
            return;
        }
        recognizer.process(image)
                .addOnSuccessListener(text -> {
                    String[] read = CardReader.read(text);
                    Recipe r = RecipeTextParser.parse(read[0], Store.get(this).settings, read[1]);
                    if (r.name.isEmpty() || r.ingredients.isEmpty() && r.method.isEmpty()) {
                        Photos.delete(path);
                        failed(line, number, "couldn't find a recipe on it");
                        return;
                    }
                    IngredientBook.tidy(r, known);
                    added(line, r, id, path);
                })
                .addOnFailureListener(e -> {
                    Photos.delete(path);
                    failed(line, number, "couldn't read it");
                });
    }

    /** Saves a recipe read from a photo, marked as not checked yet, then moves on. */
    private void added(TextView line, Recipe r, String id, String path) {
        KitchenData d = Store.get(this);
        r.id = id;
        r.checked = false;
        r.photoPath = path;
        if (r.cuisine.isEmpty()) r.cuisine = Guesser.cuisine(r, d.settings.cuisines);
        if (r.protein.isEmpty()) r.protein = Guesser.protein(r, d.settings.proteins);
        d.recipes.add(r);
        Store.save(this);
        known = IngredientBook.known(d); // later cards use names from earlier ones
        added++;
        line.setText("✓ " + r.name + " · " + r.ingredients.size() + " ingredients, " + r.method.size() + " steps");
        readNext();
    }

    private void failed(TextView line, int number, String why) {
        failed++;
        line.setText("✗ Photo " + number + ": " + why + ". Add this one with Take a photo instead.");
        readNext();
    }

    private void finished() {
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        summary.setText(added + (added == 1 ? " recipe" : " recipes") + " added"
                + (failed > 0 ? ", " + failed + " couldn't be read" : "")
                + ". They're under \"To check\" on the Recipes tab: give each a quick look before you first cook it.");
        done.setVisibility(View.VISIBLE);
    }
}
