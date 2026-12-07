package com.yorkeskitchen;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.widget.NestedScrollView;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;

/**
 * A panel that slides up from the bottom with a title, an optional message and a list
 * of actions, the modern replacement for pop-up choice boxes.
 *
 * <pre>
 *   Sheet.of(this, "Garlic", "Not priced yet.")
 *        .action("🛒", "Pick a product you've bought", () -> ...)
 *        .action("✎", "Type my own price", () -> ...)
 *        .show();
 * </pre>
 */
public final class Sheet {
    private final Context context;
    private final BottomSheetDialog dialog;
    private final LinearLayout body;

    private Sheet(Context c, String title, String message) {
        context = c;
        dialog = new BottomSheetDialog(c);
        body = new LinearLayout(c);
        body.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(c, 20);
        body.setPadding(p, Ui.dp(c, 10), p, Ui.dp(c, 24));

        View handle = new View(c);
        GradientDrawable pill = new GradientDrawable();
        pill.setColor(MaterialColors.getColor(c, com.google.android.material.R.attr.colorOutline, 0xFF888888));
        pill.setCornerRadius(Ui.dp(c, 4));
        handle.setBackground(pill);
        handle.setAlpha(0.5f);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(Ui.dp(c, 36), Ui.dp(c, 4));
        hp.gravity = Gravity.CENTER_HORIZONTAL;
        hp.bottomMargin = Ui.dp(c, 14);
        body.addView(handle, hp);

        if (title != null && !title.isEmpty()) {
            TextView t = new TextView(c);
            t.setText(title);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
            t.setTypeface(Typeface.DEFAULT_BOLD);
            body.addView(t);
        }
        if (message != null && !message.isEmpty()) {
            TextView m = new TextView(c);
            m.setText(message);
            m.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            m.setAlpha(0.75f);
            m.setPadding(0, Ui.dp(c, 4), 0, Ui.dp(c, 6));
            body.addView(m);
        }

        NestedScrollView scroll = new NestedScrollView(c);
        scroll.addView(body);
        dialog.setContentView(scroll);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        dialog.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        dialog.getBehavior().setSkipCollapsed(true);
    }

    public static Sheet of(Context c, String title, String message) {
        return new Sheet(c, title, message);
    }

    public static Sheet of(Context c, String title) {
        return new Sheet(c, title, null);
    }

    /** A tappable row: an icon (emoji is fine) and a label. Closes the panel, then runs. */
    public Sheet action(String icon, String label, Runnable run) {
        return action(icon, label, null, run);
    }

    public Sheet action(String icon, String label, String detail, Runnable run) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int v = Ui.dp(context, 12);
        row.setPadding(Ui.dp(context, 4), v, Ui.dp(context, 4), v);
        TypedValue tv = new TypedValue();
        context.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
        row.setBackgroundResource(tv.resourceId);

        TextView badge = new TextView(context);
        badge.setText(icon == null ? "" : icon);
        badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        badge.setGravity(Gravity.CENTER);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(MaterialColors.getColor(context,
                com.google.android.material.R.attr.colorPrimaryContainer, 0xFFFFD9E0));
        badge.setBackground(circle);
        badge.setTextColor(MaterialColors.getColor(context,
                com.google.android.material.R.attr.colorOnPrimaryContainer, 0xFF000000));
        row.addView(badge, new LinearLayout.LayoutParams(Ui.dp(context, 42), Ui.dp(context, 42)));

        LinearLayout text = new LinearLayout(context);
        text.setOrientation(LinearLayout.VERTICAL);
        text.setPadding(Ui.dp(context, 16), 0, 0, 0);
        TextView l = new TextView(context);
        l.setText(label);
        l.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        text.addView(l);
        if (detail != null && !detail.isEmpty()) {
            TextView d = new TextView(context);
            d.setText(detail);
            d.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            d.setAlpha(0.7f);
            text.addView(d);
        }
        row.addView(text, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.setOnClickListener(x -> {
            dialog.dismiss();
            if (run != null) run.run();
        });
        body.addView(row);
        return this;
    }

    /** Any view, e.g. a small form. */
    public Sheet view(View v) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(context, 8);
        body.addView(v, lp);
        return this;
    }

    /** A big filled button at the bottom. Closes the panel, then runs. */
    public Sheet button(String label, Runnable run) {
        MaterialButton b = new MaterialButton(context);
        b.setText(label);
        b.setOnClickListener(x -> {
            dialog.dismiss();
            if (run != null) run.run();
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(context, 56));
        lp.topMargin = Ui.dp(context, 16);
        body.addView(b, lp);
        return this;
    }

    public void show() {
        dialog.show();
    }

    public void dismiss() {
        dialog.dismiss();
    }
}
