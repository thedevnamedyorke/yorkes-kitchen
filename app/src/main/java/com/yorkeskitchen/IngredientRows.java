package com.yorkeskitchen;

import android.content.Context;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;

import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.yorkeskitchen.core.Ingredient;
import com.yorkeskitchen.core.IngredientBook;

import java.util.ArrayList;
import java.util.List;

/**
 * The ingredients on the recipe form: one row each, with three boxes.
 *
 *   [ Amount ] [ Ingredient          ] [ Prep     ] ✕
 *   [ 1      ] [ onion               ] [ chopped  ] ✕
 *
 * The ingredient box suggests the names the household already uses, so there's
 * one "onion" rather than five spellings of it. There's always an empty row at
 * the bottom to type the next one into.
 */
public class IngredientRows {
    private final Context c;
    private final LinearLayout container;
    private final List<String> known;
    private final ArrayAdapter<String> names;
    /** Food types picked for each row's ingredient, kept with the row. */
    private final List<Row> rows = new ArrayList<>();

    private static final class Row {
        View view;
        EditText amount, prep;
        MaterialAutoCompleteTextView name;
        String foodType = "";
    }

    public IngredientRows(Context c, LinearLayout container, List<String> known) {
        this.c = c;
        this.container = container;
        this.known = known;
        this.names = new ArrayAdapter<>(c, android.R.layout.simple_dropdown_item_1line, known);
    }

    /** True while the rows are being filled in, so that doesn't count as typing. */
    private boolean filling;

    /** Shows these ingredients, plus one empty row for the next one. */
    public void set(List<Ingredient> ingredients) {
        container.removeAllViews();
        rows.clear();
        filling = true;
        for (Ingredient i : ingredients) {
            String name = i.name.isEmpty() ? i.text : i.name;
            if (name == null || name.trim().isEmpty()) continue; // nothing to show
            Row r = addRow();
            r.amount.setText(IngredientBook.amountText(i));
            r.name.setText(name, false);
            r.prep.setText(i.note);
            r.foodType = i.foodType;
        }
        filling = false;
        addRow();
    }

    /** The ingredients as typed, tidied: blank rows left out. */
    public List<Ingredient> get() {
        List<Ingredient> out = new ArrayList<>();
        for (Row r : rows) {
            String name = Ui.text(r.name);
            if (name.isEmpty()) continue;
            Ingredient i = IngredientBook.of(Ui.text(r.amount), name, Ui.text(r.prep), known);
            i.foodType = r.foodType;
            out.add(i);
        }
        return out;
    }

    public boolean isEmpty() {
        return get().isEmpty();
    }

    /** Sets the food type of every row with this ingredient (from the Speed / Free / HE picker). */
    public void setFoodType(String ingredientName, String type) {
        for (Row r : rows) {
            if (IngredientBook.tidy(Ui.text(r.name), known).equals(ingredientName)) r.foodType = type;
        }
    }

    private Row addRow() {
        Row r = new Row();
        LinearLayout line = new LinearLayout(c);
        line.setOrientation(LinearLayout.HORIZONTAL);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setPadding(0, 0, 0, Ui.dp(c, 4));

        r.amount = box("Amount", InputType.TYPE_CLASS_TEXT);
        line.addView(r.amount, new LinearLayout.LayoutParams(Ui.dp(c, 76), LinearLayout.LayoutParams.WRAP_CONTENT));

        r.name = new MaterialAutoCompleteTextView(c);
        style(r.name, "Ingredient", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_AUTO_COMPLETE);
        r.name.setAdapter(names);
        r.name.setThreshold(1);
        LinearLayout.LayoutParams nameLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
        nameLp.setMarginStart(Ui.dp(c, 6));
        line.addView(r.name, nameLp);

        r.prep = box("Prep", InputType.TYPE_CLASS_TEXT);
        LinearLayout.LayoutParams prepLp = new LinearLayout.LayoutParams(Ui.dp(c, 92), LinearLayout.LayoutParams.WRAP_CONTENT);
        prepLp.setMarginStart(Ui.dp(c, 6));
        line.addView(r.prep, prepLp);

        ImageButton remove = new ImageButton(c);
        remove.setImageResource(R.drawable.ic_close);
        remove.setContentDescription("Remove ingredient");
        TypedValue bg = new TypedValue();
        c.getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, bg, true);
        remove.setBackgroundResource(bg.resourceId);
        remove.setOnClickListener(v -> remove(r));
        line.addView(remove, new LinearLayout.LayoutParams(Ui.dp(c, 36), Ui.dp(c, 36)));

        // typing in the last row adds a fresh empty row under it
        r.name.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int d) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int d) {}
            @Override public void afterTextChanged(Editable s) {
                if (!filling && s.length() > 0 && rows.indexOf(r) == rows.size() - 1) addRow();
            }
        });
        r.view = line;
        rows.add(r);
        container.addView(line);
        return r;
    }

    private void remove(Row r) {
        if (rows.size() <= 1) {
            r.amount.setText("");
            r.name.setText("");
            r.prep.setText("");
            return;
        }
        rows.remove(r);
        container.removeView(r.view);
        if (rows.isEmpty() || !Ui.text(rows.get(rows.size() - 1).name).isEmpty()) addRow();
    }

    private EditText box(String hint, int inputType) {
        EditText e = new EditText(c);
        style(e, hint, inputType);
        return e;
    }

    private void style(EditText e, String hint, int inputType) {
        e.setHint(hint);
        e.setInputType(inputType);
        e.setSingleLine(true);
        e.setTextSize(15);
        e.setBackgroundResource(R.drawable.field_box);
        e.setPadding(Ui.dp(c, 10), Ui.dp(c, 9), Ui.dp(c, 10), Ui.dp(c, 9));
    }
}
