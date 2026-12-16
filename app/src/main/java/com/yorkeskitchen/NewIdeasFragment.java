package com.yorkeskitchen;

import android.content.Intent;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.yorkeskitchen.core.IngredientBook;
import com.yorkeskitchen.core.Recipe;
import com.yorkeskitchen.core.RecipeAsk;

import java.util.ArrayList;
import java.util.List;

/**
 * The New ideas tab: brand-new recipes found with the wizard ({@link AskActivity}), each
 * request with its three recipes. Tap one to see it, then add it to your recipes or bin it.
 */
public class NewIdeasFragment extends TabFragment implements NewIdeas.Listener {

    @Override
    protected void setUp() {
        Ui.pageTitle(header, "Brand-new recipes to try", "New ideas");
        showFab("Find something new", v -> startActivity(new Intent(requireContext(), AskActivity.class)));
    }

    @Override
    public void onResume() {
        super.onResume();
        NewIdeas.get(requireContext()).watch();
        NewIdeas.get(requireContext()).listen(this);
    }

    @Override
    public void onPause() {
        super.onPause();
        NewIdeas.get(requireContext()).stopListening(this);
    }

    @Override
    public void changed() {
        refreshIfShown();
    }

    @Override
    protected void refresh() {
        NewIdeas ideas = NewIdeas.get(requireContext());
        List<Row> rows = new ArrayList<>();
        if (!ideas.connected()) {
            show(rows, "New ideas are made on the household's laptop, so this phone needs to be in your household "
                    + "first: Settings → Household code.");
            return;
        }
        List<String> known = IngredientBook.known(data());
        for (RecipeAsk a : ideas.all()) {
            rows.add(Row.header(a.summary()));
            if (a.waiting()) {
                rows.add(Row.item("⏳  Coming up with ideas…",
                        "Made on the household laptop, usually a few minutes after it's on. You'll get a notification.",
                        "", () -> askActions(a)));
                continue;
            }
            if (a.failed()) {
                rows.add(Row.item("⚠  Couldn't come up with any", a.status.replaceFirst("^failed:\\s*", ""),
                        "", () -> askActions(a)));
                continue;
            }
            int open = 0;
            for (Recipe r : a.recipes(known)) {
                if (a.added.contains(r.name)) {
                    rows.add(dim(Row.item("✓  " + r.name, "Added to your recipes", "", null)));
                } else if (a.binned.contains(r.name)) {
                    continue;
                } else {
                    open++;
                    rows.add(Row.item("✨  " + r.name, Ui.summary(r), "",
                            () -> startActivity(new Intent(requireContext(), IdeaActivity.class)
                                    .putExtra(IdeaActivity.EXTRA_ASK, a.id)
                                    .putExtra(IdeaActivity.EXTRA_RECIPE, r.id))));
                }
            }
            if (open == 0) rows.add(dim(Row.item("All decided", "Tap to clear this one away", "", () -> askActions(a))));
        }
        show(rows, "Answer a few questions (meat or veggie, cuisine, how long) and get three brand-new recipes "
                + "you haven't made before. Tap Find something new.");
    }

    private static Row dim(Row r) {
        r.dimmed = true;
        return r;
    }

    private void askActions(RecipeAsk a) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(a.summary())
                .setItems(new String[]{"Ask again with the same answers", "Remove from the list"}, (d, which) -> {
                    if (which == 0) startActivity(new Intent(requireContext(), AskActivity.class).putExtra(AskActivity.EXTRA_FROM, a.id));
                    else NewIdeas.get(requireContext()).remove(a);
                })
                .show();
    }
}
