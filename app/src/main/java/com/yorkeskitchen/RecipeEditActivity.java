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
import com.yorkeskitchen.core.PageLayout;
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
    /** A recipe read from a web page (JSON), to check and save. */
    public static final String EXTRA_IMPORT = "import";
    /** Its picture, already downloaded. */
    public static final String EXTRA_IMPORT_PHOTO = "import_photo";

    private static final String STATE_CAMERA_URI = "camera_uri";
    private static final String STATE_SCANNED = "scanned";
    private static final String STATE_PHOTO = "photo";

    private static final String STATE_ROWS = "rows";
    private static final String STATE_CHECK_NOTE = "checkNote";

    private Recipe recipe;
    private boolean isNew;
    private final StringBuilder scanned = new StringBuilder();
    private int pages;
    private Uri cameraUri;
    /** Photos of each page scanned this time, kept as the recipe's reference pictures. */
    private ArrayList<String> pendingPages = new ArrayList<>();

    private EditText name, prep, cook, serves, notes, collections;
    /** The ingredient rows (amount, ingredient, prep) and the numbered method steps. */
    private IngredientRows ingredientRows;
    private StepRows stepRows;
    private android.widget.TextView checkNote;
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
        String imported = getIntent().getStringExtra(EXTRA_IMPORT);
        if (isNew && imported != null) {
            recipe = com.yorkeskitchen.core.Codec.recipeFromJson(imported);
            String pic = getIntent().getStringExtra(EXTRA_IMPORT_PHOTO);
            if (pic != null && !pic.isEmpty()) recipe.dishPhotoPath = pic;
        }
        setTitle(isNew ? "New recipe" : "Edit recipe");

        name = findViewById(R.id.name);
        cuisine = findViewById(R.id.cuisine);
        protein = findViewById(R.id.protein);
        prep = findViewById(R.id.prep);
        cook = findViewById(R.id.cook);
        serves = findViewById(R.id.serves);
        ingredientRows = new IngredientRows(this, findViewById(R.id.ingredient_rows),
                com.yorkeskitchen.core.IngredientBook.known(d));
        stepRows = new StepRows(this, findViewById(R.id.step_rows));
        findViewById(R.id.add_step).setOnClickListener(v -> stepRows.addEmpty());
        checkNote = findViewById(R.id.check_note);
        if (!recipe.checked) {
            checkNote.setText("Added with a batch of photos and not checked yet. Look it over against the card, then save.");
            checkNote.setVisibility(View.VISIBLE);
        }
        notes = findViewById(R.id.notes);
        collections = findViewById(R.id.collections);
        // tap a collection you've used before to add it
        com.google.android.material.chip.ChipGroup known = findViewById(R.id.collection_chips);
        java.util.Set<String> all = new java.util.TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (Recipe r : d.recipes) all.addAll(r.collections);
        for (String c : all) {
            com.google.android.material.chip.Chip chip = new com.google.android.material.chip.Chip(this);
            chip.setText("+ " + c);
            chip.setOnClickListener(v -> {
                String now = Ui.text(collections);
                for (String x : now.split(",")) if (x.trim().equalsIgnoreCase(c)) return;
                collections.setText(now.isEmpty() ? c : now + ", " + c);
            });
            known.addView(chip);
        }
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
        findViewById(R.id.food_types).setOnClickListener(v -> editFoodTypes());

        recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);

        if (savedInstanceState != null) {
            String uri = savedInstanceState.getString(STATE_CAMERA_URI);
            if (uri != null) cameraUri = Uri.parse(uri);
            scanned.append(savedInstanceState.getString(STATE_SCANNED, ""));
            ArrayList<String> saved = savedInstanceState.getStringArrayList(STATE_PHOTO);
            if (saved != null) pendingPages = saved;
            titleHint = savedInstanceState.getString("titleHint", "");
            pages = Math.max(pendingPages.size(), scanned.length() > 0 ? 1 : 0);
            updateScanButtons();
            // the boxes with ids restore themselves; the ingredient and step rows are made in code
            Recipe rows = com.yorkeskitchen.core.Codec.recipeFromJson(savedInstanceState.getString(STATE_ROWS, "{}"));
            ingredientRows.set(rows.ingredients);
            stepRows.set(rows.method);
            if (savedInstanceState.getBoolean(STATE_CHECK_NOTE)) checkNote.setVisibility(View.VISIBLE);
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
        out.putString("titleHint", titleHint);
        Recipe rows = new Recipe();
        rows.ingredients.addAll(ingredientRows.get());
        rows.method.addAll(stepRows.get());
        out.putString(STATE_ROWS, com.yorkeskitchen.core.Json.write(com.yorkeskitchen.core.Codec.recipeJson(rows)));
        out.putBoolean(STATE_CHECK_NOTE, checkNote.getVisibility() == View.VISIBLE);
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

    /** Reads a photo of the recipe: with Claude if it's set up (Settings), else on the phone. */
    private void read(Uri uri) {
        if (ClaudeReader.on(this)) readWithClaude(uri);
        else readOnPhone(uri);
    }

    /**
     * Claude reads every page photographed so far together, so a second page adds to the
     * first. If it can't (no internet, no credit), the phone's own reader takes over.
     */
    private void readWithClaude(Uri uri) {
        String path;
        try {
            path = Photos.keepCopyAs(this, uri, recipe.id + "-page" + (pages + 1));
        } catch (IOException e) {
            readOnPhone(uri);
            return;
        }
        pendingPages.add(path);
        progress.setVisibility(View.VISIBLE);
        Ui.toast(this, "Reading it with Claude: this takes a few seconds");
        ClaudeReader.read(this, pendingPages, new ClaudeReader.Done() {
            @Override
            public void read(Recipe parsed) {
                if (isFinishing()) return;
                progress.setVisibility(View.GONE);
                pages++;
                for (String c : Ui.text(collections).split(",")) if (!c.trim().isEmpty()) parsed.collections.add(c.trim());
                String typed = Ui.text(notes);
                if (!typed.isEmpty()) parsed.notes = parsed.notes.isEmpty() ? typed : typed + "\n" + parsed.notes;
                fill(parsed);
                checkNote.setText("Read by Claude from your photo. Give it a quick look against the card, then save.");
                checkNote.setVisibility(View.VISIBLE);
                updateScanButtons();
                Ui.toast(RecipeEditActivity.this,
                        (pages == 1 ? "Done." : "Page " + pages + " added.") + " Check the details below before saving.");
            }

            @Override
            public void failed(String why) {
                if (isFinishing()) return;
                progress.setVisibility(View.GONE);
                pendingPages.remove(path);
                Photos.delete(path);
                Ui.toast(RecipeEditActivity.this, "Claude couldn't read it: " + why + ". Using the phone's reader instead.");
                readOnPhone(uri);
            }
        });
    }

    private void readOnPhone(Uri uri) {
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
                    String portions = Ui.number(serves, 0) > 0 && Ui.text(notes).contains("Amounts are for")
                            ? " Using the " + Ui.number(serves, 0) + "-portion amounts." : "";
                    Ui.toast(this, (pages == 1 ? "Done." : "Page " + pages + " added.") + portions
                            + " Check the details below before saving.");
                })
                .addOnFailureListener(e -> {
                    progress.setVisibility(View.GONE);
                    Ui.toast(this, "Couldn't read the photo: " + e.getMessage());
                });
    }

    /** The biggest text on the first page scanned: usually the recipe's name. */
    private String titleHint = "";

    /**
     * Puts ML Kit's lines of text in the order a person would read the recipe (see
     * PageLayout in the core, which is tested): two-column cards are split at the
     * method heading, and table rows are rebuilt from their cells.
     * Also notes the biggest text as the likely name (see titleHint).
     */
    String inReadingOrder(Text text) {
        String[] read = CardReader.read(text);
        if (titleHint.isEmpty()) titleHint = read[1];
        return read[0];
    }

    private void reparse() {
        Recipe parsed = RecipeTextParser.parse(scanned.toString(), Store.get(this).settings, titleHint);
        // one spelling per ingredient, prep split off ("onions chopped" -> onion, chopped)
        com.yorkeskitchen.core.IngredientBook.tidy(parsed, com.yorkeskitchen.core.IngredientBook.known(Store.get(this)));
        checkNote.setText("Read from your photo. Give it a quick look against the card, then save.");
        checkNote.setVisibility(View.VISIBLE);
        for (String c : Ui.text(collections).split(",")) if (!c.trim().isEmpty()) parsed.collections.add(c.trim());
        // keep anything already typed in the notes, plus any note found in the scan
        String typed = Ui.text(notes);
        if (!typed.isEmpty() && !typed.contains(parsed.notes)) {
            parsed.notes = parsed.notes.isEmpty() ? typed : typed + "\n" + parsed.notes;
        } else if (!typed.isEmpty()) {
            parsed.notes = typed;
        }
        fill(parsed);
        updateScanButtons();
    }

    private void updateScanButtons() {
        // "Fix the scanned text" is for the phone's reader; Claude's result is fixed in the boxes
        fixText.setVisibility(scanned.length() > 0 ? View.VISIBLE : View.GONE);
        takePhoto.setText(pages > 0 ? "Add a page" : "Take photo");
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

    // ---------- food types ----------

    /** One row per ingredient with Speed / Free / HE / Not free to pick from, the guess already picked. */
    private void editFoodTypes() {
        LinearLayout form = Ui.form(this);
        java.util.List<String> staples = Store.get(this).settings.staples;
        java.util.Set<String> done = new java.util.HashSet<>();
        int shown = 0;
        for (Ingredient ing : ingredientRows.get()) {
            String name = ing.name;
            if (com.yorkeskitchen.core.Names.isStaple(name, staples) || !done.add(name)) continue;
            String current = !ing.foodType.isEmpty() ? ing.foodType : com.yorkeskitchen.core.FoodTypes.guess(name);

            android.widget.TextView label = new android.widget.TextView(this);
            label.setText(name);
            label.setTextSize(16);
            label.setPadding(0, Ui.dp(this, 12), 0, 0);
            form.addView(label);
            com.google.android.material.chip.ChipGroup group = Ui.chipGroup(this, true);
            group.setSelectionRequired(false);
            for (String type : com.yorkeskitchen.core.FoodTypes.ALL) {
                com.google.android.material.chip.Chip chip =
                        Ui.chip(group, com.yorkeskitchen.core.FoodTypes.label(type), type.equals(current));
                chip.setOnCheckedChangeListener((b, checked) -> {
                    if (checked) ingredientRows.setFoodType(name, type);
                    else ingredientRows.setFoodType(name, "");
                });
            }
            form.addView(group);
            shown++;
        }
        if (shown == 0) {
            Ui.toast(this, "Add the ingredients first");
            return;
        }
        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        scroll.addView(form);
        new MaterialAlertDialogBuilder(this)
                .setTitle("Speed, Free or Healthy Extra?")
                .setMessage("Our best guess is ticked. Change any that are wrong.")
                .setView(scroll)
                .setPositiveButton("Done", null)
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
        ingredientRows.set(r.ingredients);
        stepRows.set(r.method);
        notes.setText(r.notes);
        collections.setText(String.join(", ", r.collections));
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
        recipe.ingredients.clear();
        recipe.ingredients.addAll(ingredientRows.get());
        recipe.checked = true; // someone has looked it over
        recipe.method.clear();
        for (String line : stepRows.get()) {
            String step = line.trim().replaceFirst("^(?i)(step\\s*)?\\d{1,2}\\s*[.):\\-]\\s*", "");
            if (!step.isEmpty()) recipe.method.add(step);
        }
        recipe.notes = Ui.text(notes);
        recipe.collections.clear();
        for (String c : Ui.text(collections).split(",")) {
            String t = c.trim();
            if (!t.isEmpty() && !recipe.collections.contains(t)) recipe.collections.add(t);
        }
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
        return scanned.length() > 0 || (isNew && (!Ui.text(name).isEmpty() || !ingredientRows.isEmpty()));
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
                    if (isNew) Photos.delete(recipe.dishPhotoPath); // a picture from a web import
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
