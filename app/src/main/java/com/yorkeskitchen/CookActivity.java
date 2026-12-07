package com.yorkeskitchen;

import android.graphics.Paint;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.MenuItem;
import android.view.WindowManager;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.RatingBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputEditText;
import com.yorkeskitchen.core.HistoryEntry;
import com.yorkeskitchen.core.Ingredient;
import com.yorkeskitchen.core.KitchenData;
import com.yorkeskitchen.core.PlannedMeal;
import com.yorkeskitchen.core.PreparedMeal;
import com.yorkeskitchen.core.Recipe;

/** Big, simple view for cooking: ingredients to tick off, steps to tap through. Keeps the screen on. */
public class CookActivity extends BaseActivity {
    public static final String EXTRA_ID = "recipe_id";
    /** How many people, picked on the recipe screen with − and +. Beats the week's plan. */
    public static final String EXTRA_PEOPLE = "people";

    /**
     * Said whenever the amounts aren't the ones the recipe was written for. Only the
     * ingredient amounts are worked out again: the steps still say what the recipe says.
     */
    static String scaleWarning(int serves, int people, boolean twice) {
        if (serves <= 0 || (people == serves && !twice)) return "";
        return "⚠️ Amounts worked out for " + (twice ? people * 2 : people) + " from a recipe for " + serves
                + ". Check them before you start: amounts and times in the steps aren't changed, "
                + "and bigger batches can take longer to cook.";
    }
    private Recipe recipe;
    /** This week's plan entry for it, if any: how many people, making double. */
    private PlannedMeal planned;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_cook);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        recipe = Store.get(this).recipe(getIntent().getStringExtra(EXTRA_ID));
        if (recipe == null) {
            finish();
            return;
        }
        KitchenData data = Store.get(this);
        if (data.plan != null) {
            for (PlannedMeal m : data.plan.meals) if (m.recipeId.equals(recipe.id) && !m.isCooked()) planned = m;
        }
        setTitle(recipe.name);
        ((TextView) findViewById(R.id.name)).setText(recipe.name);
        // cook for the people planned (and double if batch cooking)
        int chosen = getIntent().getIntExtra(EXTRA_PEOPLE, 0);
        int people = chosen > 0 ? chosen : com.yorkeskitchen.core.Portions.people(planned, data.settings);
        boolean twice = chosen == 0 && planned != null && planned.doubleBatch;
        Recipe original = recipe;
        if (recipe.serves > 0) {
            recipe = com.yorkeskitchen.core.Portions.scaled(recipe,
                    com.yorkeskitchen.core.Portions.factor(recipe, people, twice));
        }
        String forWho = original.serves > 0 ? "👥 For " + people + (twice ? " · 🧊 making double, freeze half" : "") : "";
        String lastNote = "";
        String lastDate = "";
        for (com.yorkeskitchen.core.HistoryEntry h : data.history) {
            if (h.recipeId.equals(original.id) && !h.note.isEmpty() && h.date.compareTo(lastDate) > 0) {
                lastNote = h.note;
                lastDate = h.date;
            }
        }
        String warning = scaleWarning(original.serves, people, twice);
        ((TextView) findViewById(R.id.meta)).setText(forWho
                + (warning.isEmpty() ? "" : "\n" + warning)
                + (lastNote.isEmpty() ? "" : (forWho.isEmpty() ? "" : "\n") + "📝 Last time: " + lastNote));
        recipe.id = original.id;

        LinearLayout ing = findViewById(R.id.ingredients);
        for (Ingredient i : recipe.ingredients) {
            CheckBox cb = new CheckBox(this);
            cb.setText(i.text);
            cb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
            cb.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));
            cb.setOnCheckedChangeListener((b, checked) -> b.setAlpha(checked ? 0.45f : 1f));
            ing.addView(cb);
        }

        LinearLayout method = findViewById(R.id.method);
        for (int n = 0; n < recipe.method.size(); n++) {
            android.view.View step = getLayoutInflater().inflate(R.layout.step, method, false);
            ((TextView) step.findViewById(R.id.number)).setText(String.valueOf(n + 1));
            TextView text = step.findViewById(R.id.text);
            text.setText(recipe.method.get(n));
            text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19);
            step.setOnClickListener(v -> {
                boolean done = (text.getPaintFlags() & Paint.STRIKE_THRU_TEXT_FLAG) != 0;
                text.setPaintFlags(done ? text.getPaintFlags() & ~Paint.STRIKE_THRU_TEXT_FLAG
                        : text.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
                step.setAlpha(done ? 1f : 0.45f);
            });
            method.addView(step);

            // "simmer for 20 mins" -> a button that starts a timer in the phone's clock app
            int mins = com.yorkeskitchen.core.StepTimers.minutes(recipe.method.get(n));
            if (mins > 0) {
                com.google.android.material.button.MaterialButton timer =
                        new com.google.android.material.button.MaterialButton(this, null,
                                com.google.android.material.R.attr.materialButtonOutlinedStyle);
                timer.setText("⏱  Start " + Ui.minutes(mins) + " timer");
                timer.setOnClickListener(v -> startTimer(mins));
                method.addView(timer, new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            }
        }

        findViewById(R.id.done).setOnClickListener(v -> markCooked());
        ((com.google.android.material.button.MaterialButton) findViewById(R.id.step_mode)).setText(
                StepsActivity.handsFree(this) ? "▶  Hands-free: steps read aloud" : "▶  Step by step, big text");
        findViewById(R.id.step_mode).setOnClickListener(v -> startActivity(
                new android.content.Intent(this, StepsActivity.class).putExtra(StepsActivity.EXTRA_ID, recipe.id)));
    }

    private void startTimer(int minutes) {
        android.content.Intent i = new android.content.Intent(android.provider.AlarmClock.ACTION_SET_TIMER)
                .putExtra(android.provider.AlarmClock.EXTRA_LENGTH, minutes * 60)
                .putExtra(android.provider.AlarmClock.EXTRA_MESSAGE, recipe.name)
                .putExtra(android.provider.AlarmClock.EXTRA_SKIP_UI, true);
        try {
            startActivity(i);
            Ui.toast(this, Ui.minutes(minutes) + " timer started");
        } catch (android.content.ActivityNotFoundException e) {
            Ui.toast(this, "Couldn't find a clock app for timers");
        }
    }

    private void markCooked() {
        KitchenData d = Store.get(this);
        LinearLayout form = Ui.form(this);
        TextView ask = new TextView(this);
        ask.setText("How was it?");
        form.addView(ask);
        RatingBar stars = new RatingBar(this);
        stars.setNumStars(5);
        stars.setStepSize(1);
        stars.setRating(recipe.rating);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        form.addView(stars, lp);
        TextInputEditText note = Ui.textField(form, "Note for next time (optional), e.g. less chilli", "");
        int doubled = planned != null && planned.doubleBatch ? com.yorkeskitchen.core.Portions.people(planned, d.settings) : 0;
        TextInputEditText leftovers = Ui.numberField(form, "Leftover portions to keep (optional)", doubled);
        MaterialAutoCompleteTextView where = Ui.dropDown(form, "Keep them in", "Fridge", d.settings.pantryLocations);

        new MaterialAlertDialogBuilder(this)
                .setTitle("Mark as cooked")
                .setView(form)
                .setPositiveButton("Save", (dlg, w) -> {
                    int rating = Math.round(stars.getRating());
                    String today = Ui.today();

                    HistoryEntry h = new HistoryEntry();
                    h.recipeId = recipe.id;
                    h.recipeName = recipe.name;
                    h.date = today;
                    h.rating = rating;
                    h.note = Ui.text(note);
                    d.history.add(h);
                    Recipe stored = d.recipe(recipe.id);
                    if (rating > 0 && stored != null) stored.rating = rating;

                    if (d.plan != null) {
                        for (PlannedMeal m : d.plan.meals) {
                            if (m.recipeId.equals(recipe.id) && !m.isCooked()) {
                                m.cookedOn = today;
                                break;
                            }
                        }
                    }

                    int portions = Ui.number(leftovers, 0);
                    if (portions > 0) {
                        PreparedMeal p = new PreparedMeal();
                        p.name = recipe.name;
                        p.recipeId = recipe.id;
                        p.portions = portions;
                        p.location = Ui.text(where).isEmpty() ? "Fridge" : Ui.text(where);
                        p.madeOn = today;
                        d.prepared.add(p);
                    }
                    Store.save(this);
                    Ui.toast(this, "Enjoy! Added to what we had.");
                    finish();
                })
                .setNegativeButton("Cancel", null)
                .show();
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
