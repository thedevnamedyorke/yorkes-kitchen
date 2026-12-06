package com.yorkeskitchen;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.MenuItem;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import com.yorkeskitchen.core.Guesser;
import com.yorkeskitchen.core.Ingredient;
import com.yorkeskitchen.core.IngredientParser;
import com.yorkeskitchen.core.KitchenData;
import com.yorkeskitchen.core.Recipe;
import com.yorkeskitchen.core.RecipeTextParser;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Add or edit a recipe. Photos are read on the phone with ML Kit; the text is
 * turned into a draft by {@link RecipeTextParser} and put in the form to check.
 */
public class RecipeEditActivity extends BaseActivity {
    public static final String EXTRA_ID = "recipe_id";
    /** "camera", "gallery" or empty: what to open straight away for a new recipe. */
    public static final String EXTRA_START = "start";

    private static final String STATE_CAMERA_URI = "camera_uri";
    private static final String STATE_SCANNED = "scanned";
    private static final String STATE_PHOTO = "photo";

    private Recipe recipe;
    private boolean isNew;
    private final StringBuilder scanned = new StringBuilder();
    private int pages;
    private Uri cameraUri;
    /** Photos of each page scanned this time, kept as the recipe's reference pictures. */
    private ArrayList<String> pendingPages = new ArrayList<>();

    private EditText name, prep, cook, serves, syns, ingredients, method, notes;
    private MaterialAutoCompleteTextView cuisine, protein;
    private View progress;
    private MaterialButton takePhoto, fromGallery, fixText;

    private TextRecognizer recognizer;

    private final ActivityResultLauncher<String> cameraPermission = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) launchCamera();
                else Ui.toast(this, "The camera is needed to photograph recipes. You can pick from the gallery instead.");
            });

    private final ActivityResultLauncher<Uri> takePicture = registerForActivityResult(
            new ActivityResultContracts.TakePicture(), ok -> {
                if (ok != null && ok && cameraUri != null) read(cameraUri);
            });

    private final ActivityResultLauncher<String> pickImage = registerForActivityResult(
            new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) read(uri);
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_recipe_edit);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);

        KitchenData d = Store.get(this);
        Recipe existing = d.recipe(getIntent().getStringExtra(EXTRA_ID));
        isNew = existing == null;
        recipe = isNew ? new Recipe() : existing.copy();
        setTitle(isNew ? "New recipe" : "Edit recipe");

        name = findViewById(R.id.name);
        cuisine = findViewById(R.id.cuisine);
        protein = findViewById(R.id.protein);
        prep = findViewById(R.id.prep);
        cook = findViewById(R.id.cook);
        serves = findViewById(R.id.serves);
        syns = findViewById(R.id.syns);
        ingredients = findViewById(R.id.ingredients);
        method = findViewById(R.id.method);
        notes = findViewById(R.id.notes);
        progress = findViewById(R.id.progress);
        takePhoto = findViewById(R.id.take_photo);
        fromGallery = findViewById(R.id.from_gallery);
        fixText = findViewById(R.id.scanned_text);

        cuisine.setSimpleItems(d.settings.cuisines.toArray(new String[0]));
        protein.setSimpleItems(d.settings.proteins.toArray(new String[0]));

        takePhoto.setOnClickListener(v -> startCamera());
        fromGallery.setOnClickListener(v -> pickImage.launch("image/*"));
        fixText.setOnClickListener(v -> editScannedText());
        findViewById(R.id.save).setOnClickListener(v -> save());

        recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);

        if (savedInstanceState != null) {
            String uri = savedInstanceState.getString(STATE_CAMERA_URI);
            if (uri != null) cameraUri = Uri.parse(uri);
            scanned.append(savedInstanceState.getString(STATE_SCANNED, ""));
            ArrayList<String> saved = savedInstanceState.getStringArrayList(STATE_PHOTO);
            if (saved != null) pendingPages = saved;
            pages = Math.max(pendingPages.size(), scanned.length() > 0 ? 1 : 0);
            updateScanButtons();
            // the form fields restore themselves
        } else {
            fill(recipe);
            String start = getIntent().getStringExtra(EXTRA_START);
            if ("camera".equals(start)) startCamera();
            else if ("gallery".equals(start)) pickImage.launch("image/*");
        }

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                confirmLeave();
            }
        });
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        if (cameraUri != null) out.putString(STATE_CAMERA_URI, cameraUri.toString());
        out.putString(STATE_SCANNED, scanned.toString());
        out.putStringArrayList(STATE_PHOTO, pendingPages);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (recognizer != null) recognizer.close();
    }

    // ---------- photos ----------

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

    private void read(Uri uri) {
        InputImage image;
        try {
            image = InputImage.fromFilePath(this, uri);
        } catch (IOException e) {
            Ui.toast(this, "Couldn't open that photo");
            return;
        }
        progress.setVisibility(View.VISIBLE);
        recognizer.process(image)
                .addOnSuccessListener(text -> {
                    progress.setVisibility(View.GONE);
                    String found = inReadingOrder(text);
                    if (found.trim().isEmpty()) {
                        new MaterialAlertDialogBuilder(this)
                                .setTitle("No text found")
                                .setMessage("Try again in good light, with the phone flat above the page and the whole recipe in view.")
                                .setPositiveButton("OK", null)
                                .show();
                        return;
                    }
                    try {
                        pendingPages.add(Photos.keepCopyAs(this, uri, recipe.id + "-page" + (pages + 1)));
                    } catch (IOException ignored) {
                        // the recipe still saves without its photo
                    }
                    if (scanned.length() > 0) scanned.append('\n');
                    scanned.append(found);
                    pages++;
                    reparse();
                    Ui.toast(this, pages == 1 ? "Done. Check the details below before saving."
                            : "Page " + pages + " added. Check the details below.");
                })
                .addOnFailureListener(e -> {
                    progress.setVisibility(View.GONE);
                    Ui.toast(this, "Couldn't read the photo: " + e.getMessage());
                });
    }

    /**
     * ML Kit returns blocks of text. Most recipes are one column and the blocks are
     * already in order; for two-column pages (ingredients on the left, method on the
     * right) we read the whole left column first, then the right.
     */
    static String inReadingOrder(Text text) {
        List<Text.TextBlock> blocks = new ArrayList<>(text.getTextBlocks());
        int width = 0;
        for (Text.TextBlock b : blocks) {
            Rect r = b.getBoundingBox();
            if (r != null) width = Math.max(width, r.right);
        }
        if (width == 0) return text.getText();

        List<Text.TextBlock> left = new ArrayList<>(), right = new ArrayList<>(), wide = new ArrayList<>();
        for (Text.TextBlock b : blocks) {
            Rect r = b.getBoundingBox();
            if (r == null || r.width() > width * 0.6) wide.add(b);
            else if (r.centerX() < width / 2) left.add(b);
            else right.add(b);
        }
        java.util.Comparator<Text.TextBlock> byTop = (a, b) -> Integer.compare(top(a), top(b));
        StringBuilder sb = new StringBuilder();
        if (left.size() >= 3 && right.size() >= 3) {
            left.sort(byTop);
            right.sort(byTop);
            wide.sort(byTop);
            int columnsStart = Math.min(top(left.get(0)), top(right.get(0)));
            for (Text.TextBlock b : wide) if (top(b) < columnsStart) sb.append(b.getText()).append('\n');
            for (Text.TextBlock b : left) sb.append(b.getText()).append('\n');
            for (Text.TextBlock b : right) sb.append(b.getText()).append('\n');
            for (Text.TextBlock b : wide) if (top(b) >= columnsStart) sb.append(b.getText()).append('\n');
        } else {
            blocks.sort(byTop);
            for (Text.TextBlock b : blocks) sb.append(b.getText()).append('\n');
        }
        return sb.toString();
    }

    private static int top(Text.TextBlock b) {
        Rect r = b.getBoundingBox();
        return r == null ? 0 : r.top;
    }

    private void reparse() {
        Recipe parsed = RecipeTextParser.parse(scanned.toString(), Store.get(this).settings);
        parsed.notes = Ui.text(notes);
        fill(parsed);
        updateScanButtons();
    }

    private void updateScanButtons() {
        boolean any = scanned.length() > 0;
        fixText.setVisibility(any ? View.VISIBLE : View.GONE);
        takePhoto.setText(any ? "Add a page" : "Take photo");
    }

    private void editScannedText() {
        LinearLayout form = Ui.form(this);
        EditText et = Ui.field(form, "Text read from the photo", scanned.toString(),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        et.setMinLines(10);
        new MaterialAlertDialogBuilder(this)
                .setTitle("Fix the scanned text")
                .setMessage("Correct any mistakes, put \"Ingredients\" and \"Method\" on their own lines, then read it again. This replaces what's in the form.")
                .setView(form)
                .setPositiveButton("Read again", (d, w) -> {
                    scanned.setLength(0);
                    scanned.append(Ui.text(et));
                    reparse();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ---------- form ----------

    private void fill(Recipe r) {
        name.setText(r.name);
        cuisine.setText(r.cuisine, false);
        protein.setText(r.protein, false);
        prep.setText(r.prepMinutes > 0 ? String.valueOf(r.prepMinutes) : "");
        cook.setText(r.cookMinutes > 0 ? String.valueOf(r.cookMinutes) : "");
        serves.setText(r.serves > 0 ? String.valueOf(r.serves) : "");
        syns.setText(r.syns == null ? "" : (r.syns == Math.rint(r.syns) ? String.valueOf(r.syns.intValue()) : String.valueOf(r.syns)));
        StringBuilder ing = new StringBuilder();
        for (Ingredient i : r.ingredients) ing.append(i.text).append('\n');
        ingredients.setText(ing.toString().trim());
        method.setText(String.join("\n", r.method));
        notes.setText(r.notes);
    }

    private void save() {
        String n = Ui.text(name);
        if (n.isEmpty()) {
            name.setError("Give it a name");
            name.requestFocus();
            return;
        }
        KitchenData d = Store.get(this);
        recipe.name = n;
        recipe.prepMinutes = Ui.number(prep, 0);
        recipe.cookMinutes = Ui.number(cook, 0);
        recipe.serves = Ui.number(serves, 0);
        String s = Ui.text(syns).replace(',', '.');
        try {
            recipe.syns = s.isEmpty() ? null : Double.parseDouble(s);
        } catch (NumberFormatException e) {
            recipe.syns = null;
        }
        recipe.ingredients.clear();
        for (String line : Ui.text(ingredients).split("\n")) {
            if (!line.trim().isEmpty()) recipe.ingredients.add(IngredientParser.parse(line));
        }
        recipe.method.clear();
        for (String line : Ui.text(method).split("\n")) {
            String step = line.trim().replaceFirst("^(?i)(step\\s*)?\\d{1,2}\\s*[.):\\-]\\s*", "");
            if (!step.isEmpty()) recipe.method.add(step);
        }
        recipe.notes = Ui.text(notes);
        recipe.cuisine = Ui.text(cuisine).isEmpty() ? Guesser.cuisine(recipe, d.settings.cuisines) : Ui.text(cuisine);
        recipe.protein = Ui.text(protein).isEmpty() ? Guesser.protein(recipe, d.settings.proteins) : Ui.text(protein);
        if (!pendingPages.isEmpty()) {
            // a fresh scan replaces the old pictures of the recipe
            for (String old : recipe.pagePhotos()) Photos.delete(old);
            recipe.photoPath = pendingPages.get(0);
            recipe.extraPhotos = new ArrayList<>(pendingPages.subList(1, pendingPages.size()));
        }

        if (isNew) {
            d.recipes.add(recipe);
        } else {
            int idx = -1;
            for (int i = 0; i < d.recipes.size(); i++) if (d.recipes.get(i).id.equals(recipe.id)) idx = i;
            if (idx >= 0) d.recipes.set(idx, recipe); else d.recipes.add(recipe);
        }
        Store.save(this);
        if (isNew) {
            startActivity(new Intent(this, RecipeDetailActivity.class).putExtra(RecipeDetailActivity.EXTRA_ID, recipe.id));
        }
        finish();
    }

    private boolean hasWork() {
        return scanned.length() > 0 || (isNew && (!Ui.text(name).isEmpty() || !Ui.text(ingredients).isEmpty()));
    }

    private void confirmLeave() {
        if (!hasWork()) {
            finish();
            return;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle("Leave without saving?")
                .setPositiveButton("Leave", (d, w) -> {
                    for (String path : pendingPages) Photos.delete(path);
                    finish();
                })
                .setNegativeButton("Keep editing", null)
                .show();
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            confirmLeave();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
