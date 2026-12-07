package com.yorkeskitchen;

import android.app.Activity;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.yorkeskitchen.core.KitchenData;
import com.yorkeskitchen.core.Names;
import com.yorkeskitchen.core.PriceOverride;
import com.yorkeskitchen.core.Pricing;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** See where an ingredient's price comes from, and fix it: pick a product, type a price, or skip it. */
public final class PriceDialogs {
    private PriceDialogs() {}

    /** {@code line} may be null (from the Products & prices screen). */
    public static void edit(Activity a, String ingredientName, Pricing.Line line, Runnable done) {
        KitchenData d = Store.get(a);
        String key = Names.normalise(ingredientName);
        PriceOverride current = d.priceOverrides.get(key);

        String now;
        if (line != null && line.skipped) now = "You've chosen not to price this.";
        else if (line != null && line.priced()) {
            now = "Now: " + Pricing.money(line.pence) + " in this recipe, from "
                    + line.product.product.replace("Your price", "your price") + ".";
        } else if (current != null) now = "Now: " + current.describe() + ".";
        else now = "Not priced yet.";

        List<String> choices = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        if (!PriceSource.get(a).isEmpty()) {
            choices.add("Pick a product you've bought");
            actions.add(() -> pickProduct(a, ingredientName, done));
        }
        choices.add("Type my own price");
        actions.add(() -> ownPrice(a, ingredientName, current, done));
        choices.add("Don't price this");
        actions.add(() -> save(a, key, o -> o.ignore = true, done));
        if (current != null) {
            choices.add("Go back to automatic");
            actions.add(() -> {
                d.priceOverrides.remove(key);
                Store.save(a);
                done.run();
            });
        }
        new MaterialAlertDialogBuilder(a)
                .setTitle(ingredientName)
                .setMessage(now)
                .setPositiveButton("Close", null)
                .setItems(choices.toArray(new String[0]), (dlg, which) -> actions.get(which).run())
                .show();
    }

    private interface Change { void apply(PriceOverride o); }

    private static void save(Activity a, String key, Change change, Runnable done) {
        KitchenData d = Store.get(a);
        PriceOverride o = new PriceOverride();
        o.ingredient = key;
        change.apply(o);
        d.priceOverrides.put(key, o);
        Store.save(a);
        done.run();
    }

    /** Searchable list of everything Trolley Trends has, closest matches first. */
    private static void pickProduct(Activity a, String ingredientName, Runnable done) {
        List<Pricing.Price> all = Pricing.candidates(ingredientName, PriceSource.get(a));
        List<Pricing.Price> shown = new ArrayList<>(all);
        LinearLayout form = Ui.form(a);
        EditText search = Ui.field(form, "Search products", "", InputType.TYPE_CLASS_TEXT);
        ListView listView = new ListView(a);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(a, android.R.layout.simple_list_item_1, labels(shown));
        listView.setAdapter(adapter);
        form.addView(listView, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(a, 360)));

        AlertDialog dialog = new MaterialAlertDialogBuilder(a)
                .setTitle("Which product is " + ingredientName + "?")
                .setView(form)
                .setNegativeButton("Cancel", null)
                .show();
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int x, int y, int z) {}
            @Override public void onTextChanged(CharSequence s, int x, int y, int z) {}
            @Override public void afterTextChanged(Editable s) {
                String q = s.toString().trim().toLowerCase(Locale.ROOT);
                shown.clear();
                for (Pricing.Price p : all) if (p.product.toLowerCase(Locale.ROOT).contains(q)) shown.add(p);
                adapter.clear();
                adapter.addAll(labels(shown));
            }
        });
        listView.setOnItemClickListener((parent, view, pos, id) -> {
            Pricing.Price p = shown.get(pos);
            dialog.dismiss();
            save(a, Names.normalise(ingredientName), o -> o.product = p.product, done);
            Ui.toast(a, ingredientName + " now uses " + p.product);
        });
    }

    private static List<String> labels(List<Pricing.Price> prices) {
        List<String> out = new ArrayList<>();
        for (Pricing.Price p : prices) out.add(p.product + "  ·  " + Pricing.money(p.pence));
        return out;
    }

    private static void ownPrice(Activity a, String ingredientName, PriceOverride current, Runnable done) {
        LinearLayout form = Ui.form(a);
        EditText price = Ui.field(form, "Price, e.g. 1.20", current != null && current.pence > 0
                        ? String.format(Locale.UK, "%.2f", current.pence / 100.0) : "",
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        EditText pack = Ui.field(form, "For how much? e.g. 500g, 1kg, 4 (items), blank for one",
                current != null ? current.pack : "", InputType.TYPE_CLASS_TEXT);
        new MaterialAlertDialogBuilder(a)
                .setTitle("Price of " + ingredientName)
                .setView(form)
                .setPositiveButton("Save", (dlg, w) -> {
                    int pence;
                    try {
                        pence = (int) Math.round(Double.parseDouble(Ui.text(price).replace("£", "").replace(',', '.')) * 100);
                    } catch (NumberFormatException e) {
                        Ui.toast(a, "Type a price like 1.20");
                        return;
                    }
                    if (pence <= 0) return;
                    String packText = Ui.text(pack).toLowerCase(Locale.ROOT).replace(" ", "");
                    save(a, Names.normalise(ingredientName), o -> {
                        o.pence = pence;
                        o.pack = packText;
                    }, done);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}
