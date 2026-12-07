package com.yorkeskitchen;

import android.content.Intent;
import android.widget.LinearLayout;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputEditText;
import com.yorkeskitchen.core.HistoryEntry;
import com.yorkeskitchen.core.KitchenData;
import com.yorkeskitchen.core.PantryItem;
import com.yorkeskitchen.core.PreparedMeal;
import com.yorkeskitchen.core.Recipe;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** What's in the fridge, freezer and cupboard, plus meals already cooked and stored. */
public class KitchenFragment extends TabFragment {
    private final androidx.activity.result.ActivityResultLauncher<com.journeyapps.barcodescanner.ScanOptions> scanBarcode =
            registerForActivityResult(new com.journeyapps.barcodescanner.ScanContract(), result -> {
                if (result.getContents() != null) lookUp(result.getContents());
            });

    @Override
    protected void setUp() {
        Ui.pageTitle(header, "Fridge, freezer & cupboard", "Kitchen");
        MaterialButton what = new MaterialButton(requireContext());
        what.setText("🍳  What can I make?");
        what.setOnClickListener(v -> startActivity(new Intent(requireContext(), WhatCanIMakeActivity.class)));
        header.addView(what, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        showFab("Add", v -> Sheet.of(requireContext(), "Add to the kitchen")
                .action("🥕", "Ingredients", "Fridge, freezer or cupboard", () -> editItem(null))
                .action("▥", "Scan a barcode", "Point the camera at the packet", () -> {
                    com.journeyapps.barcodescanner.ScanOptions o = SyncDialogs.scanOptions("Point at the barcode on the packet");
                    o.setDesiredBarcodeFormats(com.journeyapps.barcodescanner.ScanOptions.PRODUCT_CODE_TYPES);
                    scanBarcode.launch(o);
                })
                .action("🍲", "A ready meal", "Already cooked: leftovers, batch cooking", () -> editPrepared(null))
                .show());
    }

    @Override
    protected void refresh() {
        KitchenData d = data();
        List<Row> rows = new ArrayList<>();

        if (!d.prepared.isEmpty()) {
            rows.add(Row.header("🍲  Ready meals"));
            for (PreparedMeal p : d.prepared) {
                String sub = p.location + (p.madeOn.isEmpty() ? "" : " · made " + Ui.prettyDate(p.madeOn));
                rows.add(Row.item(p.name, sub, p.portions + (p.portions == 1 ? " portion" : " portions"),
                        () -> preparedActions(p)));
            }
        }

        Set<String> locations = new LinkedHashSet<>(d.settings.pantryLocations);
        for (PantryItem p : d.pantry) locations.add(p.location);
        for (String loc : locations) {
            List<PantryItem> here = new ArrayList<>();
            for (PantryItem p : d.pantry) if (p.location.equals(loc)) here.add(p);
            if (here.isEmpty()) continue;
            here.sort((a, b) -> a.name.compareToIgnoreCase(b.name));
            rows.add(Row.header(placeEmoji(loc) + "  " + loc + " (" + here.size() + ")"));
            for (PantryItem p : here) {
                rows.add(Row.item(p.name, p.amount, "", () -> itemActions(p)));
            }
        }
        show(rows, "🧊\n\nTell the app what's in your fridge, freezer and cupboard.\n"
                + "It takes those off your shopping list and suggests meals you can make.");
    }

    private static String placeEmoji(String place) {
        String p = place.toLowerCase(java.util.Locale.UK);
        if (p.contains("freez")) return "🧊";
        if (p.contains("fridge")) return "❄️";
        if (p.contains("cupboard") || p.contains("pantry")) return "🥫";
        return "📦";
    }

    // ---------- ingredients ----------

    private void itemActions(PantryItem p) {
        Sheet.of(requireContext(), p.name, p.location + (p.amount.isEmpty() ? "" : " · " + p.amount))
                .action("✓", "Used it up", () -> {
                    data().pantry.remove(p);
                    save();
                    refresh();
                })
                .action("✎", "Edit", () -> editItem(p))
                .show();
    }

    /** Finds the product's name online (Open Food Facts), then opens the add form with it filled in. */
    private void lookUp(String barcode) {
        Ui.toast(requireContext(), "Looking up the barcode…");
        android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());
        new Thread(() -> {
            String name = "", size = "";
            try {
                java.net.HttpURLConnection con = (java.net.HttpURLConnection)
                        new java.net.URL(com.yorkeskitchen.core.Barcodes.lookupUrl(barcode)).openConnection();
                con.setConnectTimeout(8000);
                con.setReadTimeout(8000);
                con.setRequestProperty("User-Agent", "YorkesKitchen/1.0 (family meal planner)");
                String json;
                try (java.io.InputStream in = con.getInputStream()) {
                    json = Store.readText(in);
                }
                name = com.yorkeskitchen.core.Barcodes.nameFrom(json);
                size = com.yorkeskitchen.core.Barcodes.quantityFrom(json);
            } catch (Exception ignored) {
                // offline or unknown: type it in
            }
            String n = name, q = size;
            main.post(() -> {
                if (!isAdded()) return;
                if (n.isEmpty()) Ui.toast(requireContext(), "Couldn't find that product. Type its name in.");
                editItem(null, n, q);
            });
        }).start();
    }

    private void editItem(PantryItem existing) {
        editItem(existing, "", "");
    }

    private void editItem(PantryItem existing, String presetName, String presetAmount) {
        KitchenData d = data();
        LinearLayout form = Ui.form(requireContext());
        // suggests names already used in recipes and the kitchen, so they match up
        java.util.List<String> known = com.yorkeskitchen.core.IngredientBook.known(d);
        android.widget.MultiAutoCompleteTextView name = Ui.ingredientField(form,
                existing == null ? "What is it? (add several with commas)" : "What is it?",
                existing == null ? presetName : existing.name, known);
        MaterialAutoCompleteTextView where = Ui.dropDown(form, "Where", existing == null
                ? (d.settings.pantryLocations.isEmpty() ? "Fridge" : d.settings.pantryLocations.get(0))
                : existing.location, d.settings.pantryLocations);
        TextInputEditText amount = Ui.textField(form, "How much (optional)", existing == null ? presetAmount : existing.amount);

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(existing == null ? "Add ingredients" : "Edit")
                .setView(form)
                .setPositiveButton("Save", (dlg, w) -> {
                    String loc = Ui.text(where).isEmpty() ? "Fridge" : Ui.text(where);
                    if (existing != null) {
                        existing.name = com.yorkeskitchen.core.IngredientBook.tidy(
                                Ui.text(name).replaceAll(",\\s*$", ""), known);
                        existing.location = loc;
                        existing.amount = Ui.text(amount);
                    } else {
                        for (String n : Ui.text(name).split("[,\\n]")) {
                            if (n.trim().isEmpty()) continue;
                            PantryItem p = new PantryItem();
                            p.name = com.yorkeskitchen.core.IngredientBook.tidy(n.trim(), known);
                            p.location = loc;
                            p.amount = Ui.text(amount);
                            p.addedOn = Ui.today();
                            d.pantry.add(p);
                        }
                    }
                    save();
                    refresh();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ---------- ready meals ----------

    private void preparedActions(PreparedMeal p) {
        Sheet.of(requireContext(), p.name, p.portions + (p.portions == 1 ? " portion" : " portions") + " in the "
                        + p.location.toLowerCase(java.util.Locale.UK))
                .action("🍽️", "We've eaten a portion", () -> preparedAction(p, 0))
                .action("✎", "Edit", () -> preparedAction(p, 1))
                .action("🗑", "Throw it away", () -> preparedAction(p, 2))
                .show();
    }

    private void preparedAction(PreparedMeal p, int which) {
                {
                    KitchenData data = data();
                    if (which == 0) {
                        p.portions--;
                        if (p.portions <= 0) data.prepared.remove(p);
                        HistoryEntry h = new HistoryEntry();
                        h.recipeId = p.recipeId;
                        h.recipeName = p.name + " (from the " + p.location.toLowerCase(java.util.Locale.UK) + ")";
                        h.date = Ui.today();
                        data.history.add(h);
                        save();
                        refresh();
                    } else if (which == 1) {
                        editPrepared(p);
                    } else {
                        data.prepared.remove(p);
                        save();
                        refresh();
                    }
                }
    }

    private void editPrepared(PreparedMeal existing) {
        KitchenData d = data();
        List<String> names = new ArrayList<>();
        for (Recipe r : d.recipes) names.add(r.name);
        LinearLayout form = Ui.form(requireContext());
        MaterialAutoCompleteTextView name = Ui.dropDown(form, "Meal", existing == null ? "" : existing.name, names);
        MaterialAutoCompleteTextView where = Ui.dropDown(form, "Where",
                existing == null ? "Freezer" : existing.location, d.settings.pantryLocations);
        TextInputEditText portions = Ui.numberField(form, "Portions", existing == null ? 2 : existing.portions);

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(existing == null ? "Add a ready meal" : "Edit ready meal")
                .setView(form)
                .setPositiveButton("Save", (dlg, w) -> {
                    PreparedMeal p = existing == null ? new PreparedMeal() : existing;
                    p.name = Ui.text(name).isEmpty() ? "Ready meal" : Ui.text(name);
                    p.location = Ui.text(where).isEmpty() ? "Freezer" : Ui.text(where);
                    p.portions = Math.max(1, Ui.number(portions, 1));
                    p.recipeId = "";
                    for (Recipe r : d.recipes) if (r.name.equalsIgnoreCase(p.name)) p.recipeId = r.id;
                    if (existing == null) {
                        p.madeOn = Ui.today();
                        d.prepared.add(p);
                    }
                    save();
                    refresh();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}
