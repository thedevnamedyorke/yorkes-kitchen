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
    /** Read with Claude on the laptop: saved now with the phone's quick read, and queued. */
    private boolean forClaude;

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
        if (savedInstanceState == null) {
            ClaudeQueue.ask(this, true, claude -> {
                forClaude = claude;
                pick.launch("image/*");
            });
        }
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

        InputImage image;
        try {
            image = InputImage.fromFilePath(this, uri);
        } catch (Exception e) {
            failed(line, number, "couldn't open it");
            return;
        }
        recognizer.process(image)
                .addOnSuccessListener(text -> {
                    String[] read = CardReader.read(text);
                    KitchenData d = Store.get(this);
                    Recipe r = RecipeTextParser.parse(read[0], d.settings, read[1]);
                    // with Claude, even a photo the phone can't make out is saved: Claude reads it later
                    if (forClaude && r.name.isEmpty()) r.name = "Recipe photo " + number;
                    if (!forClaude && (r.name.isEmpty() || r.ingredients.isEmpty() && r.method.isEmpty())) {
                        failed(line, number, "couldn't find a recipe on it");
                        return;
                    }
                    IngredientBook.tidy(r, known);
                    r.checked = false;
                    if (forClaude) ClaudeQueue.queue(r);
                    r.cuisine = Guesser.cuisine(r, d.settings.cuisines);
                    r.protein = Guesser.protein(r, d.settings.proteins);
                    try {
                        r.photoPath = Photos.keepCopyAs(this, uri, r.id + "-page1");
                    } catch (Exception ignored) {
                        // the recipe still saves without its photo
                    }
                    d.recipes.add(r);
                    Store.save(this);
                    known = IngredientBook.known(d); // later cards use names from earlier ones
                    added++;
                    line.setText(forClaude ? "⏳ " + r.name + " · saved, waiting for Claude"
                            : "✓ " + r.name + " · " + r.ingredients.size() + " ingredients, " + r.method.size() + " steps");
                    readNext();
                })
                .addOnFailureListener(e -> failed(line, number, "couldn't read it"));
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
                + (forClaude
                ? ". They're queued for Claude and will fill themselves in when the laptop is on. You'll get a notification for each."
                : ". They're under \"To check\" on the Recipes tab: give each a quick look before you first cook it."));
        if (forClaude) ClaudeQueue.showQueued(this);
        done.setVisibility(View.VISIBLE);
    }
}
