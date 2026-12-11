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
        Ui.pageTitle(header, "Week of " + Ui.prettyDate(java.time.LocalDate.now()
                .with(java.time.DayOfWeek.MONDAY).toString()), "This week");
        LinearLayout buttons = new LinearLayout(requireContext());
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        MaterialButton auto = new MaterialButton(requireContext());
        auto.setText("✨  Plan it for me");
        auto.setOnClickListener(v -> autoPlan());
        LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(0, Ui.dp(requireContext(), 52), 1f);
        half.setMarginEnd(Ui.dp(requireContext(), 8));
        buttons.addView(auto, half);
        MaterialButton step = Ui.tonalButton(buttons, "Step by step");
        step.setOnClickListener(v -> wizard.launch(new Intent(requireContext(), WizardActivity.class)));
        buttons.addView(step, new LinearLayout.LayoutParams(0, Ui.dp(requireContext(), 52), 1f));
        header.addView(buttons);
        // Swipe to match: pick the week's meals together, live on both phones
        match = Ui.tonalButton(header, "💘  Swipe to match");
        LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(requireContext(), 52));
        ml.topMargin = Ui.dp(requireContext(), 8);
        header.addView(match, ml);
        match.setOnClickListener(v -> startActivity(new Intent(requireContext(), MatchActivity.class)));

        showFab("Add a meal", v -> pickRecipe());
        useCards(1, 140);
    }

    private MaterialButton match;

    @Override
    protected void refresh() {
        if (match != null) {
            MatchLive ml = MatchLive.get(requireContext());
            boolean theirs = ml.live() && !ml.game().by.equals(ml.myId());
            match.setText(theirs ? "💘  Join " + (ml.game().byName.isEmpty() ? "the game" : ml.game().byName + "'s game")
                    : ml.live() ? "💘  Back to Swipe to match" : "💘  Swipe to match");
        }
        KitchenData d = data();
        List<CardAdapter.Card> items = new ArrayList<>();
        photosToLoad.clear();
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
                int people = com.yorkeskitchen.core.Portions.people(m, d.settings);
                c.subtitle = "👥 " + people + (m.doubleBatch ? " · 🧊 making double" : "") + " · " + c.subtitle;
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
        if (!photosToLoad.isEmpty()) {
            Photos.warm(new ArrayList<>(photosToLoad), RecipeArt.cardPx(requireContext()), this::refreshIfShown);
        }
        showCards(items, d.recipes.isEmpty()
                ? "📅\n\nAdd some recipes first, then plan your week here."
                : "📅\n\nNothing planned yet.\nTap Plan this week to pick up to "
                + d.settings.maxMealsPerWeek + " meals.");
    }

    /** Photos not loaded yet, fetched after the cards are shown (see refresh). */
    private final List<String> photosToLoad = new ArrayList<>();

    private CardAdapter.Card card(Recipe r) {
        CardAdapter.Card c = new CardAdapter.Card();
        c.title = r.name;
        c.subtitle = Ui.summary(r);
        c.badge = Ui.badges(r);
        // the same size as the Recipes tab's cards, and never waiting for the photo: it was
        // 600dp (about 1,800 pixels, 13 MB a picture) and loaded on the screen's thread
        int px = RecipeArt.cardPx(requireContext());
        c.image = RecipeArt.forRecipe(requireContext(), r, px, false);
        String photo = RecipeArt.photoFor(r);
        if (!photo.isEmpty() && Photos.peek(photo, px) == null) photosToLoad.add(photo);
        return c;
    }

    /** The week's total, worked out for this plan and these prices (see weekCost). */
    private static String costFor = "", costText = "";
    private static boolean costing;

    /**
     * " · about £18.40" for the meals still to cook, or "" with no prices.
     *
     * Pricing matches every ingredient of every meal against the whole price list, which
     * took long enough to make the tab pause as it opened. So it's worked out in the
     * background: the tab shows straight away and the total appears a moment later, and
     * it's kept until the plan or the prices change.
     */
    private String weekCost(KitchenData d) {
        if (!PriceSource.pricingOn(requireContext())) return "";
        List<com.yorkeskitchen.core.Pricing.Price> prices = PriceSource.get(requireContext());
        StringBuilder key = new StringBuilder().append(System.identityHashCode(prices)).append('|').append(prices.size())
                .append('|').append(d.settings.staples).append('|').append(d.priceOverrides.size());
        List<Recipe> toPrice = new ArrayList<>();
        for (PlannedMeal m : d.plan.meals) {
            Recipe r = d.recipe(m.recipeId);
            if (r == null || m.isCooked()) continue;
            Recipe scaled = com.yorkeskitchen.core.Portions.scaled(r, com.yorkeskitchen.core.Portions.factor(r, m, d.settings));
            toPrice.add(scaled);
            key.append('|').append(r.id).append(':').append(scaled.ingredients.size()).append(':')
                    .append(com.yorkeskitchen.core.Portions.people(m, d.settings));
        }
        String k = key.toString();
        synchronized (WeekFragment.class) {
            if (k.equals(costFor)) return costText;
            if (costing) return "";
            costing = true;
        }
        List<String> staples = new ArrayList<>(d.settings.staples);
        java.util.Map<String, com.yorkeskitchen.core.PriceOverride> fixes = new java.util.HashMap<>(d.priceOverrides);
        String[] text = {""};
        Background.quick(() -> {
            int pence = 0;
            boolean any = false;
            for (Recipe r : toPrice) {
                com.yorkeskitchen.core.Pricing.Cost c = com.yorkeskitchen.core.Pricing.cost(r, prices, staples, fixes);
                if (c.any()) { pence += c.pence; any = true; }
            }
            text[0] = any ? " · about " + com.yorkeskitchen.core.Pricing.money(pence) : "";
        }, () -> {
            synchronized (WeekFragment.class) {
                costing = false;
                costFor = k;
                costText = text[0];
            }
            if (!text[0].isEmpty()) refreshIfShown();
        });
        return "";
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
        KitchenData d = data();
        int people = com.yorkeskitchen.core.Portions.people(m, d.settings);
        Sheet.of(requireContext(), r.name, m.day.isEmpty() ? "No day set yet" : dayLabel(m.day))
                .action("📅", "Set the day", "Get a reminder the night before or that morning", () -> pickDay(m, r))
                .action("👥", "For " + people + (people == 1 ? " person" : " people"), "Tap to change; the recipe and shopping scale",
                        () -> pickPeople(m))
                .action("🧊", m.doubleBatch ? "Don't make double" : "Make double",
                        m.doubleBatch ? "Back to just this meal" : "Cook twice as much; half goes in the freezer list",
                        () -> {
                            m.doubleBatch = !m.doubleBatch;
                            save();
                            refresh();
                        })
                .action("👩‍🍳", "Cook it now", () -> startActivity(new Intent(requireContext(), CookActivity.class)
                        .putExtra(CookActivity.EXTRA_ID, r.id)))
                .action("✕", "Remove from this week", () -> removeMeal(m, r))
                .show();
    }

    private void pickPeople(PlannedMeal m) {
        Sheet sheet = Sheet.of(requireContext(), "How many people?", "Who's in for this one");
        for (int n = 1; n <= 8; n++) {
            int count = n;
            sheet.action(String.valueOf(n), n == 1 ? "Just one" : n + " people", () -> {
                m.people = count == data().settings.householdSize ? 0 : count;
                save();
                refresh();
            });
        }
        sheet.show();
    }

    /** "Plan it for me": choose how many dinners, see the plan, save or shuffle. */
    private void autoPlan() {
        KitchenData d = data();
        if (d.recipes.isEmpty()) {
            Ui.toast(requireContext(), "Add some recipes first");
            return;
        }
        Sheet sheet = Sheet.of(requireContext(), "Plan it for me",
                "Picks dinners with days set, mixes cuisines, and uses up what's in your kitchen first.");
        int max = Math.max(1, Math.min(7, Math.max(d.settings.maxMealsPerWeek, 1)));
        for (int n : new int[]{3, 4, 5, 7}) {
            if (n > Math.max(max, 3) && n != 7) continue;
            sheet.action(String.valueOf(n), n + " dinners", n == 7 ? "Every day this week" : null,
                    () -> showAutoPlan(n, new java.util.Random()));
        }
        sheet.show();
    }

    private void showAutoPlan(int count, java.util.Random random) {
        KitchenData d = data();
        java.time.LocalDate start = java.time.LocalTime.now().getHour() < 15
                ? java.time.LocalDate.now() : java.time.LocalDate.now().plusDays(1);
        List<PlannedMeal> meals = com.yorkeskitchen.core.Planner.autoWeek(d, count, start, random);
        StringBuilder text = new StringBuilder();
        for (PlannedMeal m : meals) {
            Recipe r = d.recipe(m.recipeId);
            if (r == null) continue;
            if (text.length() > 0) text.append('\n');
            text.append(dayLabel(m.day)).append("  ·  ").append(com.yorkeskitchen.core.RecipeLook.emoji(r))
                    .append(' ').append(r.name);
        }
        Sheet.of(requireContext(), "Your " + meals.size() + " dinners", text.toString())
                .button("Save this plan", () -> savePlan(meals))
                .action("🔀", "Shuffle", "Pick again", () -> showAutoPlan(count, new java.util.Random()))
                .show();
    }

    private void savePlan(List<PlannedMeal> meals) {
        KitchenData d = data();
        Runnable fresh = () -> {
            d.plan = new WeekPlan();
            d.plan.createdOn = Ui.today();
            d.shoppingTicked.clear();
            d.plan.meals.addAll(meals);
            save();
            refresh();
            if (getActivity() instanceof MainActivity) ((MainActivity) getActivity()).selectTab(R.id.nav_shopping);
        };
        if (d.plan != null && d.plan.remaining() > 0) {
            Sheet.of(requireContext(), "You still have meals planned",
                            d.plan.remaining() + " from your current plan haven't been cooked.")
                    .action("✨", "Start a fresh week", fresh)
                    .action("➕", "Add these to them", () -> {
                        for (PlannedMeal m : meals) if (d.plan.find(m.recipeId) == null) d.plan.meals.add(m);
                        save();
                        refresh();
                    })
                    .show();
        } else {
            fresh.run();
        }
    }

    private void pickDay(PlannedMeal m, Recipe r) {
        java.time.LocalDate today = java.time.LocalDate.now();
        Sheet sheet = Sheet.of(requireContext(), "When are you having it?", r.name);
        for (int i = 0; i < 7; i++) {
            String value = today.plusDays(i).toString();
            String label = i == 0 ? "Today" : i == 1 ? "Tomorrow" : Ui.prettyDate(value).split(" ")[0];
            String num = String.valueOf(today.plusDays(i).getDayOfMonth());
            sheet.action(num, label, i <= 1 ? Ui.prettyDate(value) : Ui.prettyDate(value), () -> setDay(m, value));
        }
        sheet.action("📅", "Pick a date…", "Any day, next week or later", () -> pickAnyDate(m));
        sheet.action("–", "No set day", () -> setDay(m, ""));
        sheet.show();
    }

    /** A calendar, for a date beyond this week. */
    private void pickAnyDate(PlannedMeal m) {
        long start = m.day.isEmpty()
                ? com.google.android.material.datepicker.MaterialDatePicker.todayInUtcMilliseconds()
                : java.time.LocalDate.parse(m.day).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli();
        com.google.android.material.datepicker.MaterialDatePicker<Long> picker =
                com.google.android.material.datepicker.MaterialDatePicker.Builder.datePicker()
                        .setTitleText("When are you having it?")
                        .setSelection(start)
                        .build();
        picker.addOnPositiveButtonClickListener(ms -> setDay(m,
                java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneOffset.UTC).toLocalDate().toString()));
        picker.show(getChildFragmentManager(), "date");
    }

    private void setDay(PlannedMeal m, String day) {
        m.day = day;
        save();
        refresh();
        if (!m.day.isEmpty()) askForNotifications();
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
        Sheet sheet = Sheet.of(requireContext(), "Add to this week");
        for (Recipe r : recipes) {
            sheet.action(com.yorkeskitchen.core.RecipeLook.emoji(r), r.name, Ui.summary(r), () -> {
                addToPlan(d, r);
                save();
                refresh();
            });
        }
        sheet.show();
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
