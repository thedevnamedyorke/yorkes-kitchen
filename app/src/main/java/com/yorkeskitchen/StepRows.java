package com.yorkeskitchen;

import android.content.Context;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * The method on the recipe form: one numbered box per step, with ✕ to remove
 * a step and "Add step" (in the layout) to add one. The numbers update as steps
 * come and go.
 */
public class StepRows {
    private final Context c;
    private final LinearLayout container;
    private final List<View> rows = new ArrayList<>();
    private final List<EditText> texts = new ArrayList<>();
    private final List<TextView> numbers = new ArrayList<>();

    public StepRows(Context c, LinearLayout container) {
        this.c = c;
        this.container = container;
    }

    public void set(List<String> steps) {
        container.removeAllViews();
        rows.clear();
        texts.clear();
        numbers.clear();
        for (String s : steps) if (s != null && !s.trim().isEmpty()) add(s, false);
        if (steps.isEmpty()) add("", false);
    }

    /** The steps as typed, empty ones left out. */
    public List<String> get() {
        List<String> out = new ArrayList<>();
        for (EditText e : texts) {
            String s = Ui.text(e);
            if (!s.isEmpty()) out.add(s);
        }
        return out;
    }

    /** Adds an empty step at the end and puts the cursor in it. */
    public void addEmpty() {
        add("", true);
    }

    private void add(String text, boolean focus) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.TOP);
        row.setBackgroundResource(R.drawable.step_card);
        row.setPadding(Ui.dp(c, 10), Ui.dp(c, 8), Ui.dp(c, 2), Ui.dp(c, 8));

        TextView n = new TextView(c);
        n.setBackgroundResource(R.drawable.step_circle);
        n.setGravity(Gravity.CENTER);
        n.setTextSize(13);
        n.setTextColor(Ui.onPrimaryColor(c));
        LinearLayout.LayoutParams nLp = new LinearLayout.LayoutParams(Ui.dp(c, 26), Ui.dp(c, 26));
        nLp.topMargin = Ui.dp(c, 6);
        row.addView(n, nLp);

        EditText e = new EditText(c);
        e.setText(text);
        e.setHint("What to do");
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        e.setBackground(null);
        e.setTextSize(15);
        e.setMinLines(1);
        LinearLayout.LayoutParams eLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
        eLp.setMarginStart(Ui.dp(c, 8));
        row.addView(e, eLp);

        ImageButton remove = new ImageButton(c);
        remove.setImageResource(R.drawable.ic_close);
        remove.setContentDescription("Remove step");
        TypedValue bg = new TypedValue();
        c.getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, bg, true);
        remove.setBackgroundResource(bg.resourceId);
        remove.setOnClickListener(v -> {
            int i = rows.indexOf(row);
            if (i < 0) return;
            rows.remove(i);
            texts.remove(i);
            numbers.remove(i);
            container.removeView(row);
            if (rows.isEmpty()) add("", false);
            renumber();
        });
        row.addView(remove, new LinearLayout.LayoutParams(Ui.dp(c, 36), Ui.dp(c, 36)));

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Ui.dp(c, 6);
        container.addView(row, lp);
        rows.add(row);
        texts.add(e);
        numbers.add(n);
        renumber();
        if (focus) e.requestFocus();
    }

    private void renumber() {
        for (int i = 0; i < numbers.size(); i++) numbers.get(i).setText(String.valueOf(i + 1));
    }
}
