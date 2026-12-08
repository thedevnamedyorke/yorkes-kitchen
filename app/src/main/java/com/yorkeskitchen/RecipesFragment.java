package com.yorkeskitchen;

import android.content.Intent;
import android.text.Editable;
import android.view.View;
import android.text.TextWatcher;
import android.widget.HorizontalScrollView;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.yorkeskitchen.core.KitchenData;
import com.yorkeskitchen.core.Recipe;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class RecipesFragment extends TabFragment {
    private static final String ALL = "All";
    private static final String FAVOURITES = "Favourites";
    private static final String NEVER = "Not tried yet";
    private static final String TO_CHECK = "To check";
    private static final String CUISINE = "🌍 ";

    private String query = "";
    private String filter = ALL;

    @Override
    protected void setUp() {
        Ui.pageTitle(header, Ui.greeting(), "What's cooking?");
        View bar = android.view.LayoutInflater.from(requireContext()).inflate(R.layout.search_field, header, false);
        header.addView(bar);
        android.widget.EditText search = bar.findViewById(R.id.search);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                query = s.toString().trim().toLowerCase(Locale.ROOT);
                refresh();
            }
        });

        HorizontalScrollView scroll = new HorizontalScrollView(requireContext());
        scroll.setHorizontalScrollBarEnabled(false);
        ChipGroup chips = Ui.chipGroup(requireContext(), true);
        chips.setSingleLine(true);
        List<String> labels = new ArrayList<>();
        labels.add(ALL);
        labels.add(FAVOURITES);
        labels.add(NEVER);
        // only while there are batch-added recipes nobody has looked over
        for (Recipe r : data().recipes) {
            if (!r.checked) { labels.add(1, TO_CHECK); break; }
        }
        java.util.Set<String> collections = new java.util.TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (Recipe r : data().recipes) collections.addAll(r.collections);
        for (String c : collections) labels.add("📁 " + c);
        // every cuisine set up in Settings → Cuisines, marked with a globe so it can't be
        // mistaken for a main ingredient
        for (String c : data().settings.cuisines) labels.add(CUISINE + c);
        labels.addAll(data().settings.proteins);
        for (String l : labels) Ui.chip(chips, l, l.equals(filter));
        chips.setOnCheckedStateChangeListener((group, ids) -> {
            if (ids.isEmpty()) return;
            Chip c = group.findViewById(ids.get(0));
            filter = c == null ? ALL : c.getText().toString();
            refresh();
        });
        scroll.addView(chips);
        header.addView(scroll);
        useCards(2, 120);

        showFab("Add recipe", v -> Sheet.of(requireContext(), "Add a recipe",
                        "Photograph a recipe card and it's turned into a recipe for you to check.")
                .action("🌐", "Browse recipe sites", "Slimming World and BBC Good Food: find one, tap Add", () ->
                        startActivity(new android.content.Intent(requireContext(), BrowseActivity.class)))
                .action("🔗", "From a web link", "BBC Good Food and most recipe sites", () ->
                        WebImport.askForLink(requireActivity()))
                .action("📷", "Take a photo of it", "Add the back of the card too, if it has one", () -> addFromPhotos("camera"))
                .action("🖼", "Photos from the gallery", "One recipe or lots at once", () -> addFromPhotos("gallery"))
                .action("⌨", "Type it in", this::addRecipe)
                .show());
    }

    @Override
    protected void refresh() {
        KitchenData d = data();
        List<Recipe> recipes = new ArrayList<>(d.recipes);
        recipes.sort((a, b) -> a.name.compareToIgnoreCase(b.name));
        List<CardAdapter.Card> items = new ArrayList<>();
        boolean pricing = PriceSource.pricingOn(requireContext());
        int picturePx = Ui.dp(requireContext(), 360);
        // photos and prices not ready yet: show the drawn picture for now and fetch them
        List<String> photosToLoad = new ArrayList<>();
        List<Recipe> toPrice = new ArrayList<>();
        for (Recipe r : recipes) {
            if (!matchesFilter(d, r) || !matchesQuery(r)) continue;
            CardAdapter.Card c = new CardAdapter.Card();
            c.title = r.name.isEmpty() ? "(no name)" : r.name;
            c.subtitle = cardLine(r);
            c.badge = Ui.badges(r);
            c.image = RecipeArt.forRecipe(requireContext(), r, picturePx, false);
            String photo = RecipeArt.photoFor(r);
            if (!photo.isEmpty() && Photos.peek(photo, picturePx) == null) photosToLoad.add(photo);
            // still only a photo of the card: greyed out until it's been read
            c.dimmed = r.awaitingPhoto();
            com.yorkeskitchen.core.Pricing.Cost cost = pricing ? PriceSource.peekCost(requireContext(), r) : null;
            if (pricing && cost == null) toPrice.add(r);
            if (cost != null) {
                if (cost.any() && cost.perServing() > 0) {
                    c.meta = "≈ " + com.yorkeskitchen.core.Pricing.money(cost.perServing()) + " a portion";
                }
            }
            c.onClick = () -> startActivity(new Intent(requireContext(), RecipeDetailActivity.class)
                    .putExtra(RecipeDetailActivity.EXTRA_ID, r.id));
            items.add(c);
        }
        if (!items.isEmpty()) {
            items.add(0, CardAdapter.Card.header(items.size() + (items.size() == 1 ? " recipe" : " recipes")));
        }
        if (!photosToLoad.isEmpty()) Photos.warm(photosToLoad, picturePx, this::refreshIfShown);
        if (!toPrice.isEmpty()) PriceSource.warmCosts(requireContext(), toPrice, this::refreshIfShown);
        showCards(items, d.recipes.isEmpty()
                ? "🍳\n\nNo recipes yet.\nTap Add recipe and take a photo of your first one."
                : "🔍\n\nNothing matches.");
    }

    /** Redraw once photos or prices have been fetched, if this tab is still showing. */
    private void refreshIfShown() {
        if (isAdded() && getView() != null) refresh();
    }

    /** Photos go to the laptop to be read; the recipe shows "Awaiting processing" until then. */
    private void addFromPhotos(String mode) {
        startActivity(new Intent(requireContext(), PhotoRecipeActivity.class)
                .putExtra(PhotoRecipeActivity.EXTRA_MODE, mode));
    }

    private void addRecipe() {
        startActivity(new Intent(requireContext(), RecipeEditActivity.class));
    }

    /** "Indian · 45 min" for under a card. */
    private static String cardLine(Recipe r) {
        List<String> parts = new ArrayList<>();
        if (!r.cuisine.isEmpty()) parts.add(r.cuisine);
        if (r.totalMinutes() > 0) parts.add(Ui.minutes(r.totalMinutes()));
        else if (!r.protein.isEmpty()) parts.add(r.protein);
        return String.join(" · ", parts);
    }

    private boolean matchesFilter(KitchenData d, Recipe r) {
        if (filter.equals(ALL)) return true;
        if (filter.equals(FAVOURITES)) return r.favourite;
        if (filter.equals(NEVER)) return d.timesCooked(r.id) == 0;
        if (filter.equals(TO_CHECK)) return !r.checked;
        if (filter.startsWith(CUISINE)) return filter.substring(CUISINE.length()).equalsIgnoreCase(r.cuisine);
        if (filter.startsWith("📁 ")) {
            String c = filter.substring(3);
            for (String x : r.collections) if (x.equalsIgnoreCase(c)) return true;
            return false;
        }
        // a main ingredient: desserts (often marked Vegetarian, having no meat) don't count
        return r.hasMain(filter);
    }

    private boolean matchesQuery(Recipe r) {
        if (query.isEmpty()) return true;
        if (r.name.toLowerCase(Locale.ROOT).contains(query)) return true;
        if (r.cuisine.toLowerCase(Locale.ROOT).contains(query)) return true;
        for (com.yorkeskitchen.core.Ingredient i : r.ingredients) {
            if (i.text.toLowerCase(Locale.ROOT).contains(query)) return true;
        }
        return false;
    }
}
