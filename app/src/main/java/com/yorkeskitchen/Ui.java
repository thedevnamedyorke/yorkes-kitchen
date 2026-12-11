package com.yorkeskitchen;

import android.content.Context;
import android.text.InputType;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.Toast;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.yorkeskitchen.core.Recipe;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Small helpers shared by the screens. */
public final class Ui {
    private Ui() {}

    public static int dp(Context c, int dp) {
        return Math.round(dp * c.getResources().getDisplayMetrics().density);
    }

    public static int primaryColor(Context c) {
        return MaterialColors.getColor(c, com.google.android.material.R.attr.colorPrimary, 0xFF2F7D4F);
    }

    /** Text colour that reads on top of the theme's main colour. */
    public static int onPrimaryColor(Context c) {
        return MaterialColors.getColor(c, com.google.android.material.R.attr.colorOnPrimary, 0xFFFFFFFF);
    }

    public static String today() {
        return LocalDate.now().toString();
    }

    /** "2026-12-06" -> "Sun 6 Dec" */
    public static String prettyDate(String iso) {
        if (iso == null || iso.isEmpty()) return "";
        try {
            return LocalDate.parse(iso).format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.UK));
        } catch (RuntimeException e) {
            return iso;
        }
    }

    public static String stars(int n) {
        if (n <= 0) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 5; i++) sb.append(i < n ? '★' : '☆');
        return sb.toString();
    }

    public static String minutes(int m) {
        if (m <= 0) return "";
        if (m < 60) return m + " min";
        return (m / 60) + " hr" + (m % 60 == 0 ? "" : " " + (m % 60) + " min");
    }

    /** "Indian · Chicken · 45 min · serves 4" */
    public static String summary(Recipe r) {
        List<String> parts = new ArrayList<>();
        if (!r.cuisine.isEmpty()) parts.add(r.cuisine);
        if (!r.protein.isEmpty()) parts.add(r.protein);
        if (r.totalMinutes() > 0) parts.add(minutes(r.totalMinutes()));
        if (r.serves > 0) parts.add("serves " + r.serves);
        return String.join(" · ", parts);
    }

    /** Colour for a Slimming World food type badge. */
    public static int foodTypeColor(String type) {
        switch (type) {
            case com.yorkeskitchen.core.FoodTypes.SPEED: return 0xFF3FA65C;
            case com.yorkeskitchen.core.FoodTypes.FREE: return 0xFF1E88C8;
            case com.yorkeskitchen.core.FoodTypes.EXTRA: return 0xFFC98A12;
            case com.yorkeskitchen.core.FoodTypes.NOT_FREE: return 0xFFD9534F;
            default: return 0xFF888888;
        }
    }

    /** "5 Speed · 3 Free · 1 Healthy Extra · 50% Speed" */
    public static String foodSummary(Recipe r, List<String> staples) {
        List<String> parts = new ArrayList<>();
        for (java.util.Map.Entry<String, Integer> e : com.yorkeskitchen.core.FoodTypes.counts(r, staples).entrySet()) {
            if (e.getValue() > 0) parts.add(e.getValue() + " " + com.yorkeskitchen.core.FoodTypes.label(e.getKey()));
        }
        if (parts.isEmpty()) return "";
        parts.add(com.yorkeskitchen.core.FoodTypes.speedPercent(r, staples) + "% Speed");
        return String.join(" · ", parts);
    }

    /** Stars and a heart for the right-hand side of a recipe row. */
    public static String badges(Recipe r) {
        String s = r.rating > 0 ? "★" + r.rating : "";
        if (r.favourite) s = s.isEmpty() ? "♥" : s + "  ♥";
        // a photo recipe: "Awaiting processing", "Ready to check" or "Couldn't be read"
        String label = r.photoLabel();
        if (!label.isEmpty()) s = s.isEmpty() ? label : label + "  " + s;
        return s;
    }

    /**
     * Background for a row in a grouped panel: big rounded corners on the outside of the
     * group, small ones between rows, with a ripple when tapped.
     */
    public static android.graphics.drawable.Drawable groupBackground(Context c, boolean first, boolean last) {
        float big = dp(c, 20), small = dp(c, 5);
        float top = first ? big : small, bottom = last ? big : small;
        float[] radii = {top, top, top, top, bottom, bottom, bottom, bottom};
        android.graphics.drawable.GradientDrawable shape = new android.graphics.drawable.GradientDrawable();
        shape.setCornerRadii(radii);
        int surface = MaterialColors.getColor(c, com.google.android.material.R.attr.colorSurfaceVariant, 0xFFE7E0EC);
        shape.setColor((surface & 0x00FFFFFF) | 0x8C000000);
        android.graphics.drawable.GradientDrawable mask = new android.graphics.drawable.GradientDrawable();
        mask.setCornerRadii(radii);
        mask.setColor(0xFFFFFFFF);
        int ripple = MaterialColors.getColor(c, com.google.android.material.R.attr.colorControlHighlight, 0x22000000);
        return new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(ripple), shape, mask);
    }

    public static void toast(Context c, String msg) {
        Toast.makeText(c, msg, Toast.LENGTH_SHORT).show();
    }

    public static void confirm(Context c, String title, String message, String yes, Runnable onYes) {
        new MaterialAlertDialogBuilder(c)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton(yes, (d, w) -> onYes.run())
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ---------- building forms in code ----------

    public static LinearLayout form(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        int p = dp(c, 20);
        l.setPadding(p, dp(c, 8), p, 0);
        return l;
    }

    public static TextInputEditText field(LinearLayout form, String hint, String value, int inputType) {
        Context c = form.getContext();
        TextInputLayout til = new TextInputLayout(c);
        TextInputEditText et = new TextInputEditText(til.getContext());
        et.setInputType(inputType);
        et.setText(value);
        til.addView(et);
        til.setHint(hint);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(c, 8);
        form.addView(til, lp);
        return et;
    }

    /**
     * A box for ingredient names that suggests the ones the household already uses as you
     * type, so everyone picks the same spelling. Several can be typed with commas.
     */
    public static android.widget.MultiAutoCompleteTextView ingredientField(LinearLayout form, String hint,
                                                                           String value, List<String> known) {
        Context c = form.getContext();
        TextInputLayout til = new TextInputLayout(c);
        android.widget.MultiAutoCompleteTextView et = new android.widget.MultiAutoCompleteTextView(til.getContext());
        et.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_AUTO_COMPLETE);
        et.setAdapter(new android.widget.ArrayAdapter<>(c, android.R.layout.simple_dropdown_item_1line, known));
        et.setTokenizer(new android.widget.MultiAutoCompleteTextView.CommaTokenizer());
        et.setThreshold(1);
        et.setText(value);
        til.addView(et);
        til.setHint(hint);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(c, 8);
        form.addView(til, lp);
        return et;
    }

    public static TextInputEditText textField(LinearLayout form, String hint, String value) {
        return field(form, hint, value, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
    }

    public static TextInputEditText numberField(LinearLayout form, String hint, int value) {
        return field(form, hint, value == 0 ? "" : String.valueOf(value), InputType.TYPE_CLASS_NUMBER);
    }

    /** A drop-down you can also type into. */
    public static MaterialAutoCompleteTextView dropDown(LinearLayout form, String hint, String value, List<String> choices) {
        Context c = form.getContext();
        TextInputLayout til = new TextInputLayout(c);
        MaterialAutoCompleteTextView ac = new MaterialAutoCompleteTextView(til.getContext());
        ac.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        til.addView(ac);
        til.setEndIconMode(TextInputLayout.END_ICON_DROPDOWN_MENU);
        til.setHint(hint);
        ac.setSimpleItems(choices.toArray(new String[0]));
        ac.setText(value, false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(c, 8);
        form.addView(til, lp);
        return ac;
    }

    public static String text(android.widget.TextView t) {
        return t.getText() == null ? "" : t.getText().toString().trim();
    }

    public static int number(android.widget.TextView t, int def) {
        try {
            return Integer.parseInt(text(t));
        } catch (NumberFormatException e) {
            return def;
        }
    }

    /**
     * True if two list pictures look the same: the same photo, or both drawn art (whose
     * look follows the recipe's name, compared separately). New picture objects are made
     * on every redraw, so comparing the objects themselves would always say "changed".
     */
    public static boolean sameImage(android.graphics.drawable.Drawable a, android.graphics.drawable.Drawable b) {
        if (a == b) return true;
        if (a == null || b == null) return false;
        if (a instanceof android.graphics.drawable.BitmapDrawable && b instanceof android.graphics.drawable.BitmapDrawable) {
            return ((android.graphics.drawable.BitmapDrawable) a).getBitmap() == ((android.graphics.drawable.BitmapDrawable) b).getBitmap();
        }
        return a.getClass() == b.getClass() && a instanceof RecipeArt;
    }

    /** A soft filled button (Material 3 "tonal"). */
    public static com.google.android.material.button.MaterialButton tonalButton(android.view.ViewGroup parent, String label) {
        com.google.android.material.button.MaterialButton b = (com.google.android.material.button.MaterialButton)
                android.view.LayoutInflater.from(parent.getContext()).inflate(R.layout.button_tonal, parent, false);
        b.setText(label);
        return b;
    }

    /** Big heading at the top of a tab: a small line above ("Good evening") and a title. */
    public static void pageTitle(android.view.ViewGroup parent, String kicker, String headline) {
        android.view.View v = android.view.LayoutInflater.from(parent.getContext()).inflate(R.layout.page_title, parent, false);
        ((android.widget.TextView) v.findViewById(R.id.kicker)).setText(kicker);
        ((android.widget.TextView) v.findViewById(R.id.headline)).setText(headline);
        parent.addView(v);
    }

    public static String greeting() {
        int h = java.time.LocalTime.now().getHour();
        return h < 12 ? "Good morning" : h < 18 ? "Good afternoon" : "Good evening";
    }

    // ---------- chips ----------

    public static Chip chip(ChipGroup group, String label, boolean checked) {
        // Material 3 filter chip (res/layout/chip_filter.xml)
        Chip chip = (Chip) android.view.LayoutInflater.from(group.getContext())
                .inflate(R.layout.chip_filter, group, false);
        chip.setText(label);
        chip.setCheckable(true);
        chip.setChecked(checked);
        chip.setId(View.generateViewId());
        group.addView(chip);
        return chip;
    }

    public static ChipGroup chipGroup(Context c, boolean single) {
        ChipGroup g = new ChipGroup(c);
        g.setSingleSelection(single);
        g.setSelectionRequired(single);
        return g;
    }
}
