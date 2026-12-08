package com.yorkeskitchen;

import android.app.Activity;
import android.widget.Button;
import android.widget.ListView;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.yorkeskitchen.core.KitchenData;
import com.yorkeskitchen.core.PantryItem;
import com.yorkeskitchen.core.Recipe;

import java.util.ArrayList;
import java.util.List;

/**
 * Deleting lots at once: a tick list of recipes (or kitchen items) with "Select all",
 * then one "Delete" for everything ticked. With the household sync on, they go from
 * every phone.
 */
public final class MassDelete {
    private MassDelete() {}

    public static void recipes(Activity a) {
        KitchenData d = Store.get(a);
        List<Recipe> all = new ArrayList<>(d.recipes);
        all.sort((x, y) -> x.name.compareToIgnoreCase(y.name));
        String[] labels = new String[all.size()];
        for (int i = 0; i < all.size(); i++) {
            Recipe r = all.get(i);
            labels[i] = r.name + (r.photoLabel().isEmpty() ? "" : "  (" + r.photoLabel().toLowerCase() + ")");
        }
        pick(a, "Delete recipes", labels, chosen -> {
            for (int i : chosen) {
                Recipe r = all.get(i);
                d.recipes.remove(r);
                if (d.plan != null) d.plan.meals.removeIf(m -> m.recipeId.equals(r.id));
                for (String path : r.pagePhotos()) Photos.delete(path);
                Photos.delete(r.dishPhotoPath);
            }
            done(a, chosen.size(), chosen.size() == 1 ? "recipe" : "recipes");
        });
    }

    public static void kitchen(Activity a) {
        KitchenData d = Store.get(a);
        List<PantryItem> all = new ArrayList<>(d.pantry);
        String[] labels = new String[all.size()];
        for (int i = 0; i < all.size(); i++) {
            PantryItem p = all.get(i);
            labels[i] = p.name + " · " + p.location + (p.amount.isEmpty() ? "" : " · " + p.amount);
        }
        pick(a, "Clear kitchen items", labels, chosen -> {
            for (int i : chosen) d.pantry.remove(all.get(i));
            done(a, chosen.size(), chosen.size() == 1 ? "item" : "items");
        });
    }

    private interface Chosen {
        void delete(List<Integer> which);
    }

    /** A tick list with Select all / Select none, then a check before deleting. */
    private static void pick(Activity a, String title, String[] labels, Chosen then) {
        if (labels.length == 0) {
            Ui.toast(a, "There's nothing to delete");
            return;
        }
        boolean[] ticked = new boolean[labels.length];
        AlertDialog dialog = new MaterialAlertDialogBuilder(a)
                .setTitle(title)
                .setMultiChoiceItems(labels, ticked, (dlg, which, on) -> ticked[which] = on)
                .setPositiveButton("Delete", null)
                .setNeutralButton("Select all", null)
                .setNegativeButton("Cancel", null)
                .create();
        dialog.setOnShowListener(x -> {
            ListView list = dialog.getListView();
            Button all = dialog.getButton(AlertDialog.BUTTON_NEUTRAL);
            all.setOnClickListener(v -> {
                boolean anyOff = false;
                for (boolean t : ticked) anyOff |= !t;
                for (int i = 0; i < ticked.length; i++) {
                    ticked[i] = anyOff;
                    list.setItemChecked(i, anyOff);
                }
                all.setText(anyOff ? "Select none" : "Select all");
            });
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                List<Integer> chosen = new ArrayList<>();
                for (int i = 0; i < ticked.length; i++) if (ticked[i]) chosen.add(i);
                if (chosen.isEmpty()) {
                    Ui.toast(a, "Tick the ones to delete first");
                    return;
                }
                boolean shared = !Sync.get(a).code().isEmpty();
                Ui.confirm(a, "Delete " + chosen.size() + "?",
                        "They can't be brought back." + (shared ? " They'll go from every phone in the household." : ""),
                        "Delete", () -> {
                            dialog.dismiss();
                            then.delete(chosen);
                        });
            });
        });
        dialog.show();
    }

    private static void done(Activity a, int n, String what) {
        Store.save(a);
        Sync.get(a).changed(); // redraw the open tab
        Ui.toast(a, "Deleted " + n + " " + what);
    }
}
