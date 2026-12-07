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

    private final ActivityResultLauncher<String> notifyPermission = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> {
                if (!granted) Ui.toast(requireContext(), "Reminders need notifications. You can allow them in Android settings.");
            });

    @Override
    protected void setUp() {
        MaterialButton plan = new MaterialButton(requireContext());
        plan.setText("Plan this week");
        plan.setOnClickListener(v -> wizard.launch(new Intent(requireContext(), WizardActivity.class)));
        header.addView(plan, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        showFab("Add a meal", v -> pickRecipe());
        useCards(1, 140);
    }

    @Override
    protected void refresh() {
        KitchenData d = data();
        List<CardAdapter.Card> items = new ArrayList<>();
        WeekPlan plan = d.plan;
        if (plan != null && !plan.meals.isEmpty()) {
            items.add(CardAdapter.Card.header(plan.remaining() + " of " + plan.meals.size()
                    + " meals still to cook" + weekCost(d)));
            List<PlannedMeal> toCook = new ArrayList<>();
            for (PlannedMeal m : plan.meals) if (!m.isCooked()) toCook.add(m);
            // meals with a day first, in order; the rest after
            toCook.sort((a, b) -> a.day.isEmpty() == b.day.isEmpty() ? a.day.compareTo(b.day) : a.day.isEmpty() ? 1 : -1);
            for (PlannedMeal m : toCook) {
                Recipe r = d.recipe(m.recipeId);
                if (r == null) continue;
                CardAdapter.Card c = card(r);
                c.tag = m.day.isEmpty() ? "Hold to set a day" : dayLabel(m.day);
                c.onClick = () -> startActivity(new Intent(requireContext(), CookActivity.class)
                        .putExtra(CookActivity.EXTRA_ID, r.id));
                c.onLongClick = () -> mealOptions(m, r);
                items.add(c);
            }
            boolean anyCooked = false;
            for (PlannedMeal m : plan.meals) {
                if (!m.isCooked()) continue;
                Recipe r = d.recipe(m.recipeId);
                if (r == null) continue;
                if (!anyCooked) { items.add(CardAdapter.Card.header("Done")); anyCooked = true; }
                CardAdapter.Card c = card(r);
                c.tag = "✓ " + Ui.prettyDate(m.cookedOn);
                c.dimmed = true;
                c.onClick = () -> startActivity(new Intent(requireContext(), RecipeDetailActivity.class)
                        .putExtra(RecipeDetailActivity.EXTRA_ID, r.id));
                c.onLongClick = () -> removeMeal(m, r);
                items.add(c);
            }
        }
        showCards(items, d.recipes.isEmpty()
                ? "📅\n\nAdd some recipes first, then plan your week here."
                : "📅\n\nNothing planned yet.\nTap Plan this week to pick up to "
                + d.settings.maxMealsPerWeek + " meals.");
    }

    private CardAdapter.Card card(Recipe r) {
        CardAdapter.Card c = new CardAdapter.Card();
        c.title = r.name;
        c.subtitle = Ui.summary(r);
        c.badge = Ui.badges(r);
        c.image = RecipeArt.forRecipe(requireContext(), r, Ui.dp(requireContext(), 600));
        return c;
    }

    /** " · about £18.40" for the meals still to cook, or "" with no prices. */
    private String weekCost(KitchenData d) {
        java.util.List<com.yorkeskitchen.core.Pricing.Price> prices = PriceSource.get(requireContext());
        if (prices.isEmpty()) return "";
        int pence = 0;
        boolean any = false;
        for (PlannedMeal m : d.plan.meals) {
            Recipe r = d.recipe(m.recipeId);
            if (r == null || m.isCooked()) continue;
            com.yorkeskitchen.core.Pricing.Cost c = com.yorkeskitchen.core.Pricing.cost(r, prices, d.settings.staples);
            if (c.any()) { pence += c.pence; any = true; }
        }
        return any ? " · about " + com.yorkeskitchen.core.Pricing.money(pence) : "";
    }

    /** "Today", "Tomorrow" or "Thu 10 Dec". */
    private static String dayLabel(String iso) {
        try {
            java.time.LocalDate d = java.time.LocalDate.parse(iso);
            java.time.LocalDate today = java.time.LocalDate.now();
            if (d.equals(today)) return "Today";
            if (d.equals(today.plusDays(1))) return "Tomorrow";
            if (d.isBefore(today)) return Ui.prettyDate(iso) + " (missed)";
        } catch (RuntimeException ignored) {
            // fall through
        }
        return Ui.prettyDate(iso);
    }

    private void mealOptions(PlannedMeal m, Recipe r) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(r.name)
                .setItems(new String[]{"Set the day", "Remove from this week"}, (d, which) -> {
                    if (which == 0) pickDay(m, r); else removeMeal(m, r);
                })
                .show();
    }

    private void pickDay(PlannedMeal m, Recipe r) {
        java.time.LocalDate today = java.time.LocalDate.now();
        String[] labels = new String[8];
        String[] values = new String[8];
        for (int i = 0; i < 7; i++) {
            java.time.LocalDate day = today.plusDays(i);
            values[i] = day.toString();
            labels[i] = (i == 0 ? "Today · " : i == 1 ? "Tomorrow · " : "") + Ui.prettyDate(values[i]);
        }
        labels[7] = "No set day";
        values[7] = "";
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("When are you having " + r.name + "?")
                .setItems(labels, (d, which) -> {
                    m.day = values[which];
                    save();
                    refresh();
                    if (!m.day.isEmpty()) askForNotifications();
                })
                .show();
    }

    private void askForNotifications() {
        if (com.yorkeskitchen.core.Reminders.OFF.equals(ReminderScheduler.mode(requireContext()))) return;
        if (android.os.Build.VERSION.SDK_INT >= 33 && androidx.core.content.ContextCompat.checkSelfPermission(
                requireContext(), android.Manifest.permission.POST_NOTIFICATIONS)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            notifyPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS);
        }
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
