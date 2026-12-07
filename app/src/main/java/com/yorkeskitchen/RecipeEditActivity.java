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
    /** A recipe read from a web page (JSON), to check and save. */
    public static final String EXTRA_IMPORT = "import";
    /** Its picture, already downloaded. */
    public static final String EXTRA_IMPORT_PHOTO = "import_photo";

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

    private EditText name, prep, cook, serves, ingredients, method, notes, collections;
    private MaterialAutoCompleteTextView cuisine, protein;
    private View progress;
    private MaterialButton takePhoto, fromGallery, fixText;

    private TextRecognizer recognizer;
    /** Food types you picked, by ingredient name (see core/FoodTypes). Others use the guess. */
    private final java.util.HashMap<String, String> chosenTypes = new java.util.HashMap<>();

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
        ingredients = findViewById(R.id.ingredients);
        method = findViewById(R.id.method);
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
        for (Ingredient i : recipe.ingredients) {
            if (!i.foodType.isEmpty()) chosenTypes.put(com.yorkeskitchen.core.Names.normalise(i.name), i.foodType);
        }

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
        out.putString("titleHint", titleHint);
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

    /** A line of text from ML Kit with where it was on the photo. */
    private static final class Piece {
        String text;
        Rect box;

        Piece(String text, Rect box) {
            this.text = text;
            this.box = new Rect(box);
        }
    }

    /**
     * Puts ML Kit's lines of text in the order a person would read the recipe:
     * 1. table cells on the same row are joined ("pork strips  300g  600g");
     * 2. everything above the "Ingredients" heading (name, times) comes first;
     * 3. then a two-column page is read left column first, then the right.
     * Also notes the biggest text as the likely name (see titleHint).
     */
    String inReadingOrder(Text text) {
        List<Piece> pieces = new ArrayList<>();
        for (Text.TextBlock b : text.getTextBlocks()) {
            for (Text.Line l : b.getLines()) {
                if (l.getBoundingBox() != null) pieces.add(new Piece(l.getText(), l.getBoundingBox()));
            }
        }
        if (pieces.isEmpty()) return text.getText();
        int width = 0;
        for (Piece p : pieces) width = Math.max(width, p.box.right);

        if (titleHint.isEmpty()) titleHint = biggest(pieces);

        // 1. join narrow pieces side by side on the same row (table cells)
        pieces.sort((a, b) -> Integer.compare(a.box.left, b.box.left));
        List<Piece> rows = new ArrayList<>();
        boolean[] used = new boolean[pieces.size()];
        for (int i = 0; i < pieces.size(); i++) {
            if (used[i]) continue;
            Piece row = new Piece(pieces.get(i).text, pieces.get(i).box);
            used[i] = true;
            if (row.box.width() < width * 0.35) {
                for (int j = 0; j < pieces.size(); j++) {
                    if (used[j]) continue;
                    Piece p = pieces.get(j);
                    int h = Math.min(row.box.height(), p.box.height());
                    boolean sameRow = Math.abs(row.box.centerY() - p.box.centerY()) < h * 0.6;
                    int gap = p.box.left - row.box.right;
                    if (sameRow && p.box.width() < width * 0.35 && gap >= -h && gap < width * 0.15) {
                        row.text = row.text + "  " + p.text;
                        row.box.union(p.box);
                        used[j] = true;
                    }
                }
            }
            rows.add(row);
        }

        // 2. what's above the ingredients heading comes first
        int ingredientsTop = Integer.MAX_VALUE;
        for (Piece p : rows) {
            if (p.text.trim().matches("(?i)ingredients?:?")) ingredientsTop = Math.min(ingredientsTop, p.box.top);
        }
        List<Piece> head = new ArrayList<>(), left = new ArrayList<>(), right = new ArrayList<>(), wide = new ArrayList<>();
        for (Piece p : rows) {
            if (p.box.top < ingredientsTop - 4) head.add(p);
            else if (p.box.width() > width * 0.6) wide.add(p);
            else if (p.box.centerX() < width / 2) left.add(p);
            else right.add(p);
        }
        java.util.Comparator<Piece> byTop = (a, b) -> Integer.compare(a.box.top, b.box.top);
        head.sort(byTop);
        StringBuilder sb = new StringBuilder();
        for (Piece p : head) sb.append(p.text).append('\n');

        // 3. two columns: all of the left, then all of the right
        List<Piece> body = new ArrayList<>();
        if (left.size() >= 3 && right.size() >= 3) {
            left.sort(byTop);
            right.sort(byTop);
            wide.sort(byTop);
            int columnsTop = Math.min(left.get(0).box.top, right.get(0).box.top);
            for (Piece p : wide) if (p.box.top < columnsTop) body.add(p);
            body.addAll(left);
            body.addAll(right);
            for (Piece p : wide) if (p.box.top >= columnsTop) body.add(p);
        } else {
            body.addAll(left);
            body.addAll(right);
            body.addAll(wide);
            body.sort(byTop);
        }
        for (Piece p : body) sb.append(p.text).append('\n');
        return sb.toString();
    }

    /** The line in the biggest letters, if it clearly stands out; "" otherwise. */
    private static String biggest(List<Piece> pieces) {
        List<Integer> heights = new ArrayList<>();
        Piece best = null;
        for (Piece p : pieces) {
            heights.add(p.box.height());
            String t = p.text.trim();
            if (!t.matches(".*[A-Za-z]{3,}.*") || t.matches("(?i)recipe\\s*\\d+.*") || t.contains(":")) continue;
            if (t.matches("(?i)ingredients?|method|let[’']?s cook")) continue;
            if (best == null || p.box.height() > best.box.height()) best = p;
        }
        if (best == null) return "";
        java.util.Collections.sort(heights);
        int median = heights.get(heights.size() / 2);
        return best.box.height() >= median * 1.4 ? best.text.trim() : "";
    }

    private void reparse() {
        Recipe parsed = RecipeTextParser.parse(scanned.toString(), Store.get(this).settings, titleHint);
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

    // ---------- food types ----------

    /** One row per ingredient with Speed / Free / HE / Not free to pick from, the guess already picked. */
    private void editFoodTypes() {
        LinearLayout form = Ui.form(this);
        java.util.List<String> staples = Store.get(this).settings.staples;
        int shown = 0;
        for (String line : Ui.text(ingredients).split("\n")) {
            if (line.trim().isEmpty()) continue;
            Ingredient ing = IngredientParser.parse(line);
            String name = ing.name.isEmpty() ? ing.text : ing.name;
            if (com.yorkeskitchen.core.Names.isStaple(name, staples)) continue;
            String key = com.yorkeskitchen.core.Names.normalise(ing.name);
            String current = chosenTypes.containsKey(key) ? chosenTypes.get(key)
                    : com.yorkeskitchen.core.FoodTypes.guess(name);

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
                    if (checked) chosenTypes.put(key, type);
                    else if (type.equals(chosenTypes.get(key))) chosenTypes.put(key, "");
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
        StringBuilder ing = new StringBuilder();
        for (Ingredient i : r.ingredients) ing.append(i.text).append('\n');
        ingredients.setText(ing.toString().trim());
        method.setText(String.join("\n", r.method));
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
        for (String line : Ui.text(ingredients).split("\n")) {
            if (line.trim().isEmpty()) continue;
            Ingredient ing = IngredientParser.parse(line);
            String chosen = chosenTypes.get(com.yorkeskitchen.core.Names.normalise(ing.name));
            ing.foodType = chosen == null ? "" : chosen;
            recipe.ingredients.add(ing);
        }
        recipe.method.clear();
        for (String line : Ui.text(method).split("\n")) {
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
