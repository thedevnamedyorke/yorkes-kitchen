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

    public static String syns(Double s) {
        if (s == null) return "";
        if (s == 0) return "Syn free";
        String v = s == Math.rint(s) ? String.valueOf(s.intValue()) : String.valueOf(s);
        return v + (s == 1 ? " syn" : " syns");
    }

    /** "Indian · Chicken · 45 min · 1.5 syns" */
    public static String summary(Recipe r) {
        List<String> parts = new ArrayList<>();
        if (!r.cuisine.isEmpty()) parts.add(r.cuisine);
        if (!r.protein.isEmpty()) parts.add(r.protein);
        if (r.totalMinutes() > 0) parts.add(minutes(r.totalMinutes()));
        if (r.serves > 0) parts.add("serves " + r.serves);
        if (r.syns != null) parts.add(syns(r.syns));
        return String.join(" · ", parts);
    }

    /** Stars and a heart for the right-hand side of a recipe row. */
    public static String badges(Recipe r) {
        String s = r.rating > 0 ? "★" + r.rating : "";
        if (r.favourite) s = s.isEmpty() ? "♥" : s + "  ♥";
        return s;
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

    // ---------- chips ----------

    public static Chip chip(ChipGroup group, String label, boolean checked) {
        Chip chip = new Chip(group.getContext());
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
