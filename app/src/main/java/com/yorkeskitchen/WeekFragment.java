package com.yorkeskitchen;

import android.app.Activity;
import android.content.Intent;
import android.widget.LinearLayout;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.yorkeskitchen.core.KitchenData;
import com.yorkeskitchen.core.PlannedMeal;
import com.yorkeskitchen.core.Recipe;
import com.yorkeskitchen.core.WeekPlan;

import java.util.ArrayList;
import java.util.List;

public class WeekFragment extends TabFragment {
    private final ActivityResultLauncher<Intent> wizard = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == Activity.RESULT_OK && getActivity() instanceof MainActivity) {
                    ((MainActivity) getActivity()).selectTab(R.id.nav_shopping);
                }
            });

    @Override
    protected void setUp() {
        MaterialButton plan = new MaterialButton(requireContext());
        plan.setText("Plan this week");
        plan.setOnClickListener(v -> wizard.launch(new Intent(requireContext(), WizardActivity.class)));
        header.addView(plan, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        showFab("Add a meal", v -> pickRecipe());
    }

    @Override
    protected void refresh() {
        KitchenData d = data();
        List<Row> rows = new ArrayList<>();
        WeekPlan plan = d.plan;
        if (plan != null && !plan.meals.isEmpty()) {
            rows.add(Row.header("Planned " + Ui.prettyDate(plan.createdOn) + " · "
                    + plan.remaining() + " of " + plan.meals.size() + " still to cook"));
            for (PlannedMeal m : plan.meals) {
                if (m.isCooked()) continue;
                Recipe r = d.recipe(m.recipeId);
                if (r == null) continue;
                rows.add(Row.item(r.name, Ui.summary(r), Ui.badges(r),
                        () -> startActivity(new Intent(requireContext(), CookActivity.class)
                                .putExtra(CookActivity.EXTRA_ID, r.id)))
                        .image(RecipeArt.forRecipe(requireContext(), r, Ui.dp(requireContext(), 104)))
                        .longClick(() -> removeMeal(m, r)));
            }
            boolean anyCooked = false;
            for (PlannedMeal m : plan.meals) {
                if (!m.isCooked()) continue;
                Recipe r = d.recipe(m.recipeId);
                if (r == null) continue;
                if (!anyCooked) { rows.add(Row.header("Done")); anyCooked = true; }
                Row row = Row.item(r.name, "Cooked " + Ui.prettyDate(m.cookedOn), Ui.badges(r),
                        () -> startActivity(new Intent(requireContext(), RecipeDetailActivity.class)
                                .putExtra(RecipeDetailActivity.EXTRA_ID, r.id)));
                row.dimmed = true;
                rows.add(row.longClick(() -> removeMeal(m, r)));
            }
        }
        show(rows, d.recipes.isEmpty()
                ? "Add some recipes first, then plan your week here."
                : "Nothing planned yet.\nTap Plan this week to pick up to "
                + d.settings.maxMealsPerWeek + " meals.");
    }

    private void removeMeal(PlannedMeal m, Recipe r) {
        Ui.confirm(requireContext(), "Remove " + r.name + "?",
                "It comes off this week's plan and shopping list. The recipe itself stays.", "Remove", () -> {
                    data().plan.meals.remove(m);
                    save();
                    refresh();
                });
    }

    private void pickRecipe() {
        KitchenData d = data();
        List<Recipe> recipes = new ArrayList<>(d.recipes);
        recipes.sort((a, b) -> a.name.compareToIgnoreCase(b.name));
        if (recipes.isEmpty()) {
            Ui.toast(requireContext(), "Add a recipe first");
            return;
        }
        String[] names = new String[recipes.size()];
        for (int i = 0; i < names.length; i++) names[i] = recipes.get(i).name;
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Add to this week")
                .setItems(names, (dlg, which) -> {
                    addToPlan(d, recipes.get(which));
                    save();
                    refresh();
                })
                .show();
    }

    /** Shared with the recipe screen. Returns false if it was already planned. */
    static boolean addToPlan(KitchenData d, Recipe r) {
        if (d.plan == null) {
            d.plan = new WeekPlan();
            d.plan.createdOn = Ui.today();
        }
        PlannedMeal existing = d.plan.find(r.id);
        if (existing != null && !existing.isCooked()) return false;
        d.plan.meals.add(new PlannedMeal(r.id));
        return true;
    }
}
