package com.yorkeskitchen;

import android.os.Bundle;
import android.text.InputType;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.textfield.TextInputEditText;
import com.yorkeskitchen.core.IngredientBook;
import com.yorkeskitchen.core.KitchenData;
import com.yorkeskitchen.core.PantryItem;
import com.yorkeskitchen.core.RecipeAsk;

import java.util.ArrayList;
import java.util.List;

/**
 * "Find something new": a few questions (meal, meat or veggie, which, cuisine, time, how
 * Slimming World, what to use up), then the request goes to the laptop, which comes back
 * with three brand-new recipes on the New ideas tab.
 */
public class AskActivity extends BaseActivity {
    /** Start from an earlier request's answers ("Ask again"). */
    public static final String EXTRA_FROM = "from";

    private LinearLayout page;
    private ChipGroup meal, kind, main, cuisine, time, slimming, useUp;
    private TextInputEditText extra;
    private int serves;
    private TextView servesText;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle("Find something new");
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        KitchenData d = Store.get(this);
        RecipeAsk from = getIntent().hasExtra(EXTRA_FROM)
                ? NewIdeas.get(this).find(getIntent().getStringExtra(EXTRA_FROM)) : null;
        if (from == null) {
            from = new RecipeAsk();
            from.serves = Math.max(1, d.settings.householdSize);
        }

        page = Ui.form(this);
        intro("Three brand-new recipes, nothing you've made before. They're made on the household laptop "
                + "and turn up on the New ideas tab, usually a few minutes after it's on.");

        meal = question("What kind of meal?", true,
                List.of("Dinner", "Lunch", "Fakeaway", "Batch cook", "Breakfast"), List.of(from.meal));
        kind = question("Meat, fish or veggie?", true,
                List.of("Meat", "Fish", "Veggie", "Surprise me"), List.of(from.kind));
        TextView mainLabel = label("Which?");
        page.addView(mainLabel);
        main = Ui.chipGroup(this, true);
        page.addView(main);
        String startMain = from.main;
        kind.setOnCheckedStateChangeListener((g, ids) -> fillMains(mainLabel, ""));
        fillMains(mainLabel, startMain);

        List<String> cuisines = new ArrayList<>();
        cuisines.add("Any");
        cuisines.addAll(d.settings.cuisines);
        cuisine = question("Cuisine?", true, cuisines, List.of(from.cuisine.isEmpty() ? "Any" : from.cuisine));
        time = question("How long have you got?", true, List.of("15 min", "30 min", "45 min", "1 hour", "Any"),
                List.of(from.maxMinutes == 0 ? "Any" : from.maxMinutes == 60 ? "1 hour" : from.maxMinutes + " min"));
        slimming = question("Slimming World?", true, List.of("Syn-free", "A few syns", "Don't mind"), List.of(from.slimming));

        page.addView(label("How many people?"));
        LinearLayout row = new LinearLayout(this);
        MaterialButton minus = Ui.tonalButton(row, "−");
        servesText = new TextView(this);
        servesText.setTextSize(20);
        servesText.setPadding(Ui.dp(this, 20), 0, Ui.dp(this, 20), 0);
        MaterialButton plus = Ui.tonalButton(row, "+");
        row.addView(minus);
        row.addView(servesText);
        row.addView(plus);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        page.addView(row);
        serves = from.serves;
        showServes();
        minus.setOnClickListener(v -> { if (serves > 1) { serves--; showServes(); } });
        plus.setOnClickListener(v -> { if (serves < 12) { serves++; showServes(); } });

        List<String> kitchen = new ArrayList<>();
        for (PantryItem p : d.pantry) if (!kitchen.contains(p.name)) kitchen.add(p.name);
        if (!kitchen.isEmpty()) {
            useUp = question("Anything in the kitchen to use up? (optional)", false, kitchen, from.useUp);
        }
        page.addView(label("Anything else? (optional)"));
        extra = Ui.field(page, "e.g. no mushrooms, something with a crunch, kid-friendly", from.extra,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_MULTI_LINE);

        MaterialButton go = Ui.tonalButton(page, "✨  Find three new recipes");
        go.setOnClickListener(v -> send());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 56));
        lp.topMargin = Ui.dp(this, 20);
        page.addView(go, lp);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(page);
        setContentView(scroll);
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }

    private void send() {
        NewIdeas ideas = NewIdeas.get(this);
        if (!ideas.connected()) {
            Ui.toast(this, "Join your household first (Settings → Household code): the laptop makes the recipes");
            return;
        }
        KitchenData d = Store.get(this);
        RecipeAsk a = new RecipeAsk();
        a.by = DeviceReport.name(this);
        a.createdAt = System.currentTimeMillis();
        a.meal = picked(meal, "Dinner");
        a.kind = picked(kind, "Surprise me");
        a.main = main.getChildCount() == 0 ? "" : picked(main, "");
        if (a.main.equals("Any")) a.main = "";
        a.cuisine = picked(cuisine, "Any");
        if (a.cuisine.equals("Any")) a.cuisine = "";
        String t = picked(time, "Any");
        a.maxMinutes = t.equals("Any") ? 0 : t.equals("1 hour") ? 60 : Integer.parseInt(t.replace(" min", ""));
        a.slimming = picked(slimming, "Syn-free");
        a.serves = serves;
        if (useUp != null) a.useUp.addAll(pickedAll(useUp));
        a.extra = Ui.text(extra);
        // nothing they've made, and nothing they've been offered before
        a.notLike.addAll(RecipeAsk.namesToAvoid(d.recipes, ideas.all(), IngredientBook.known(d)));
        ideas.send(a);
        Ui.toast(this, "Sent! The new recipes will turn up on the New ideas tab.");
        finish();
    }

    private void fillMains(TextView label, String select) {
        main.removeAllViews();
        List<String> mains = RecipeAsk.mains(picked(kind, "Surprise me"));
        label.setVisibility(mains.isEmpty() ? android.view.View.GONE : android.view.View.VISIBLE);
        main.setVisibility(mains.isEmpty() ? android.view.View.GONE : android.view.View.VISIBLE);
        if (mains.isEmpty()) return;
        Ui.chip(main, "Any", select.isEmpty());
        for (String m : mains) Ui.chip(main, m, m.equals(select));
    }

    private void showServes() {
        servesText.setText(serves + (serves == 1 ? " person" : " people"));
    }

    private void intro(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyLarge);
        page.addView(t);
    }

    private TextView label(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_TitleMedium);
        t.setPadding(0, Ui.dp(this, 18), 0, Ui.dp(this, 6));
        return t;
    }

    private ChipGroup question(String q, boolean single, List<String> choices, List<String> selected) {
        page.addView(label(q));
        ChipGroup g = Ui.chipGroup(this, single);
        if (single) g.setSelectionRequired(true);
        for (String c : choices) Ui.chip(g, c, selected.contains(c));
        if (single && g.getCheckedChipId() == android.view.View.NO_ID && g.getChildCount() > 0) {
            ((Chip) g.getChildAt(0)).setChecked(true);
        }
        page.addView(g);
        return g;
    }

    private static String picked(ChipGroup g, String fallback) {
        int id = g.getCheckedChipId();
        if (id == android.view.View.NO_ID) return fallback;
        Chip c = g.findViewById(id);
        return c == null ? fallback : c.getText().toString();
    }

    private static List<String> pickedAll(ChipGroup g) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < g.getChildCount(); i++) {
            Chip c = (Chip) g.getChildAt(i);
            if (c.isChecked()) out.add(c.getText().toString());
        }
        return out;
    }
}
