package com.yorkeskitchen;

import android.app.Activity;
import android.os.Bundle;
import android.view.MenuItem;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.yorkeskitchen.core.KitchenData;
import com.yorkeskitchen.core.PlannedMeal;
import com.yorkeskitchen.core.Planner;
import com.yorkeskitchen.core.Recipe;
import com.yorkeskitchen.core.WeekPlan;
import com.yorkeskitchen.core.WizardChoices;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * "Plan this week": how many meals, cuisine, time, protein, new or old favourites,
 * then a shortlist you can swap meals in and out of before saving.
 */
public class WizardActivity extends BaseActivity {
    private static final int STEP_COUNT = 0, STEP_CUISINE = 1, STEP_TIME = 2, STEP_PROTEIN = 3,
            STEP_EXTRAS = 4, STEP_RESULTS = 5, STEPS = 6;

    private final WizardChoices choices = new WizardChoices();
    private final Random random = new Random();
    private final List<Recipe> picks = new ArrayList<>();
    private List<Recipe> pool = new ArrayList<>();
    private int step;

    private TextView title, hint;
    private LinearLayout body;
    private MaterialButton back, next;
    private LinearProgressIndicator progress;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_wizard);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        title = findViewById(R.id.step_title);
        hint = findViewById(R.id.step_hint);
        body = findViewById(R.id.step_body);
        back = findViewById(R.id.back);
        next = findViewById(R.id.next);
        progress = findViewById(R.id.steps);
        progress.setMax(STEPS);

        KitchenData d = Store.get(this);
        choices.mealCount = Math.max(1, Math.min(d.settings.defaultMealsPerWeek, d.settings.maxMealsPerWeek));

        back.setOnClickListener(v -> goBack());
        next.setOnClickListener(v -> {
            if (step == STEP_RESULTS) savePlan();
            else show(step + 1);
        });
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() { goBack(); }
        });
        show(STEP_COUNT);
    }

    private void goBack() {
        if (step == 0) finish(); else show(step - 1);
    }

    private KitchenData data() { return Store.get(this); }

    private void show(int s) {
        step = s;
        body.removeAllViews();
        progress.setProgressCompat(s + 1, true);
        back.setText(s == 0 ? "Cancel" : "Back");
        next.setText(s == STEP_RESULTS ? "Save this week" : "Next");
        next.setEnabled(true);
        switch (s) {
            case STEP_COUNT: countStep(); break;
            case STEP_CUISINE: cuisineStep(); break;
            case STEP_TIME: timeStep(); break;
            case STEP_PROTEIN: proteinStep(); break;
            case STEP_EXTRAS: extrasStep(); break;
            default: resultsStep(); break;
        }
    }

    /** Shows how many recipes fit so far, so you know before you get to the end. */
    private void updateMatchCount() {
        if (step == STEP_COUNT || step == STEP_RESULTS) return;
        int n = Planner.matches(data(), choices, LocalDate.now()).size();
        hint.setText(baseHint + "\n" + (n == 0 ? "No recipes fit yet. Try fewer filters."
                : n + (n == 1 ? " recipe fits so far." : " recipes fit so far.")));
    }

    private String baseHint = "";

    private void setText(String t, String h) {
        title.setText(t);
        baseHint = h;
        hint.setText(h);
        updateMatchCount();
    }

    // ---------- steps ----------

    private void countStep() {
        setText("How many meals this week?", "You can always add or remove one later.");
        ChipGroup g = Ui.chipGroup(this, true);
        for (int i = 1; i <= Math.max(1, data().settings.maxMealsPerWeek); i++) {
            int n = i;
            Chip c = Ui.chip(g, String.valueOf(i), i == choices.mealCount);
            c.setOnCheckedChangeListener((b, checked) -> { if (checked) choices.mealCount = n; });
        }
        body.addView(g);
    }

    private void cuisineStep() {
        setText("What kind of food?", "Pick any you fancy, or none for anything.");
        ChipGroup g = Ui.chipGroup(this, false);
        for (String cuisine : data().settings.cuisines) {
            Chip c = Ui.chip(g, cuisine, choices.cuisines.contains(cuisine));
            c.setOnCheckedChangeListener((b, checked) -> {
                if (checked) choices.cuisines.add(cuisine); else choices.cuisines.remove(cuisine);
                updateMatchCount();
            });
        }
        body.addView(g);
    }

    private void timeStep() {
        setText("How long should it take?", "Prep and cooking together.");
        ChipGroup g = Ui.chipGroup(this, true);
        List<Integer> times = new ArrayList<>(data().settings.timeChoices);
        if (!times.contains(0)) times.add(0);
        for (int m : times) {
            Chip c = Ui.chip(g, m == 0 ? "Any length" : "Up to " + Ui.minutes(m), m == choices.maxMinutes);
            c.setOnCheckedChangeListener((b, checked) -> {
                if (checked) {
                    choices.maxMinutes = m;
                    updateMatchCount();
                }
            });
        }
        body.addView(g);
    }

    private void proteinStep() {
        setText("Meat, fish or veggie?", "Pick any, or none for anything.");
        ChipGroup g = Ui.chipGroup(this, false);
        for (String p : data().settings.proteins) {
            Chip c = Ui.chip(g, p, choices.proteins.contains(p));
            c.setOnCheckedChangeListener((b, checked) -> {
                if (checked) choices.proteins.add(p); else choices.proteins.remove(p);
                updateMatchCount();
            });
        }
        body.addView(g);
    }

    private void extrasStep() {
        setText("Something new or an old favourite?", "");

        ChipGroup novelty = Ui.chipGroup(this, true);
        String[] labels = {"Either", "Something we haven't tried", "Something we've had before"};
        WizardChoices.Novelty[] values = WizardChoices.Novelty.values();
        for (int i = 0; i < labels.length; i++) {
            WizardChoices.Novelty v = values[i];
            Chip c = Ui.chip(novelty, labels[i], choices.novelty == v);
            c.setOnCheckedChangeListener((b, checked) -> {
                if (checked) { choices.novelty = v; updateMatchCount(); }
            });
        }
        body.addView(novelty);

        addLabel("Only meals rated at least");
        ChipGroup rating = Ui.chipGroup(this, true);
        String[] ratingLabels = {"Any", "★3", "★4", "★5"};
        int[] ratingValues = {0, 3, 4, 5};
        for (int i = 0; i < ratingLabels.length; i++) {
            int v = ratingValues[i];
            Chip c = Ui.chip(rating, ratingLabels[i], choices.minRating == v);
            c.setOnCheckedChangeListener((b, checked) -> {
                if (checked) { choices.minRating = v; updateMatchCount(); }
            });
        }
        body.addView(rating);

        addLabel("More");
        ChipGroup more = Ui.chipGroup(this, false);
        Chip fav = Ui.chip(more, "♥ Favourites only", choices.favouritesOnly);
        fav.setOnCheckedChangeListener((b, checked) -> { choices.favouritesOnly = checked; updateMatchCount(); });
        Chip recent = Ui.chip(more, "Allow meals from the last " + data().settings.avoidRepeatDays + " days",
                choices.allowRecent);
        recent.setOnCheckedChangeListener((b, checked) -> { choices.allowRecent = checked; updateMatchCount(); });
        body.addView(more);

        // anything to avoid or want, in your own words (see core/Wishes)
        addLabel("Anything to avoid or want?");
        com.google.android.material.textfield.TextInputEditText wishes =
                Ui.textField(body, "e.g. no mushrooms, something quick, chicken", choices.wishes);
        wishes.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence t, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence t, int a, int b, int c) {}
            @Override public void afterTextChanged(android.text.Editable e) {
                choices.wishes = e.toString();
                updateMatchCount();
            }
        });
    }

    private void addLabel(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_TitleSmall);
        t.setPadding(0, Ui.dp(this, 16), 0, Ui.dp(this, 4));
        body.addView(t);
    }

    // ---------- results ----------

    private void resultsStep() {
        pool = Planner.matches(data(), choices, LocalDate.now());
        picks.clear();
        picks.addAll(Planner.suggest(pool, choices.mealCount, random, choices.wishes));
        renderResults();
    }

    private void renderResults() {
        body.removeAllViews();
        title.setText("Your meals this week");
        if (pool.isEmpty()) {
            hint.setText("No recipes fit all of that. Go back and loosen a filter or two.");
            next.setEnabled(false);
            return;
        }
        String asked = com.yorkeskitchen.core.Wishes.parse(choices.wishes).summary();
        hint.setText((picks.size() < choices.mealCount
                ? "Only " + pool.size() + " recipes fit, so here they all are."
                : "Swap any you don't fancy, then save.") + (asked.isEmpty() ? "" : "\n" + asked + "."));
        next.setEnabled(!picks.isEmpty());

        for (int i = 0; i < picks.size(); i++) {
            int index = i;
            Recipe r = picks.get(i);
            MaterialCardView card = new MaterialCardView(this);
            card.setRadius(Ui.dp(this, 20));
            LinearLayout inner = new LinearLayout(this);
            inner.setOrientation(LinearLayout.VERTICAL);
            int p = Ui.dp(this, 12);
            inner.setPadding(p, p, p, Ui.dp(this, 4));
            TextView name = new TextView(this);
            name.setText(r.name);
            name.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_TitleMedium);
            TextView sub = new TextView(this);
            String badges = Ui.badges(r);
            sub.setText(Ui.summary(r) + (badges.isEmpty() ? "" : "   " + badges));
            inner.addView(name);
            inner.addView(sub);

            LinearLayout buttons = new LinearLayout(this);
            buttons.setOrientation(LinearLayout.HORIZONTAL);
            MaterialButton swap = textButton("Swap");
            swap.setOnClickListener(v -> {
                Recipe other = Planner.swap(pool, picks, random);
                if (other == null) Ui.toast(this, "No other recipes fit");
                else { picks.set(index, other); renderResults(); }
            });
            MaterialButton remove = textButton("Remove");
            remove.setOnClickListener(v -> { picks.remove(index); renderResults(); });
            buttons.addView(swap);
            buttons.addView(remove);
            inner.addView(buttons);

            LinearLayout column = new LinearLayout(this);
            column.setOrientation(LinearLayout.VERTICAL);
            android.widget.ImageView art = new android.widget.ImageView(this);
            art.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
            art.setImageDrawable(RecipeArt.forRecipe(this, r, 900));
            column.addView(art, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 120)));
            column.addView(inner);
            card.addView(column);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = Ui.dp(this, 10);
            body.addView(card, lp);
        }

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        MaterialButton shuffle = new MaterialButton(this, null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle);
        shuffle.setText("Shuffle all");
        shuffle.setOnClickListener(v -> {
            picks.clear();
            picks.addAll(Planner.suggest(pool, choices.mealCount, random, choices.wishes));
            renderResults();
        });
        MaterialButton add = new MaterialButton(this, null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle);
        add.setText("Pick one myself");
        add.setOnClickListener(v -> pickMyself());
        LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        half.setMarginEnd(Ui.dp(this, 8));
        row.addView(shuffle, half);
        row.addView(add, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        body.addView(row);
    }

    private MaterialButton textButton(String label) {
        MaterialButton b = new MaterialButton(this, null, com.google.android.material.R.attr.borderlessButtonStyle);
        b.setText(label);
        return b;
    }

    /** Any recipe, not only ones that fit the filters. */
    private void pickMyself() {
        List<Recipe> all = new ArrayList<>(data().recipes);
        all.removeAll(picks);
        all.sort((a, b) -> a.name.compareToIgnoreCase(b.name));
        if (all.isEmpty()) {
            Ui.toast(this, "They're all on the list already");
            return;
        }
        Sheet sheet = Sheet.of(this, "Add a recipe");
        for (Recipe r : all) {
            sheet.action(com.yorkeskitchen.core.RecipeLook.emoji(r), r.name, Ui.summary(r), () -> {
                picks.add(r);
                renderResults();
            });
        }
        sheet.show();
    }

    private void savePlan() {
        KitchenData d = data();
        if (d.plan != null && d.plan.remaining() > 0) {
            new MaterialAlertDialogBuilder(this)
                    .setTitle("You still have meals planned")
                    .setMessage(d.plan.remaining() + " meal(s) from your current plan haven't been cooked yet.")
                    .setPositiveButton("Start a fresh week", (dlg, w) -> commit(true))
                    .setNegativeButton("Add to them", (dlg, w) -> commit(false))
                    .setNeutralButton("Cancel", null)
                    .show();
        } else {
            commit(true);
        }
    }

    private void commit(boolean fresh) {
        KitchenData d = data();
        if (fresh || d.plan == null) {
            d.plan = new WeekPlan();
            d.plan.createdOn = Ui.today();
            d.shoppingTicked.clear();
        }
        // one a day, from today (or tomorrow if it's late), skipping days already taken
        java.util.Set<String> taken = new java.util.HashSet<>();
        for (PlannedMeal m : d.plan.meals) if (!m.isCooked() && !m.day.isEmpty()) taken.add(m.day);
        java.time.LocalDate day = java.time.LocalTime.now().getHour() < 15
                ? java.time.LocalDate.now() : java.time.LocalDate.now().plusDays(1);
        for (Recipe r : picks) {
            PlannedMeal existing = d.plan.find(r.id);
            if (existing != null && !existing.isCooked()) continue;
            while (taken.contains(day.toString())) day = day.plusDays(1);
            PlannedMeal m = new PlannedMeal(r.id);
            m.day = day.toString();
            taken.add(m.day);
            d.plan.meals.add(m);
        }
        Store.save(this);
        Ui.toast(this, "Saved. Here's your shopping list.");
        setResult(Activity.RESULT_OK);
        finish();
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
