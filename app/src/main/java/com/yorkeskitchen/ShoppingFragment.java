package com.yorkeskitchen;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.widget.LinearLayout;

import com.google.android.material.button.MaterialButton;
import com.yorkeskitchen.core.KitchenData;
import com.yorkeskitchen.core.ShoppingItem;
import com.yorkeskitchen.core.ShoppingList;

import java.util.ArrayList;
import java.util.List;

public class ShoppingFragment extends TabFragment {
    private List<ShoppingItem> items = new ArrayList<>();
    private android.widget.TextView progressText;
    private com.google.android.material.progressindicator.LinearProgressIndicator progress;

    @Override
    protected void setUp() {
        Ui.pageTitle(header, "For this week's meals", "Shopping");
        progressText = new android.widget.TextView(requireContext());
        progressText.setAlpha(0.75f);
        header.addView(progressText);
        progress = new com.google.android.material.progressindicator.LinearProgressIndicator(requireContext());
        progress.setTrackCornerRadius(Ui.dp(requireContext(), 4));
        progress.setTrackThickness(Ui.dp(requireContext(), 8));
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        plp.topMargin = Ui.dp(requireContext(), 6);
        plp.bottomMargin = Ui.dp(requireContext(), 10);
        header.addView(progress, plp);
        LinearLayout buttons = new LinearLayout(requireContext());
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        addButton(buttons, "📤 Share", v -> share());
        addButton(buttons, "📋 Copy", v -> copy());
        addButton(buttons, "↺ Untick", v -> {
            data().shoppingTicked.clear();
            save();
            refresh();
        });
        header.addView(buttons);
    }

    private void addButton(LinearLayout row, String label, android.view.View.OnClickListener click) {
        MaterialButton b = Ui.tonalButton(row, label);
        b.setOnClickListener(click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMarginEnd(Ui.dp(requireContext(), 6));
        row.addView(b, lp);
    }

    @Override
    protected void refresh() {
        KitchenData d = data();
        items = ShoppingList.build(d);
        int toBuyCount = 0, tickedCount = 0;
        for (ShoppingItem i : items) {
            if (i.owned) continue;
            toBuyCount++;
            if (d.shoppingTicked.contains(i.key)) tickedCount++;
        }
        progressText.setText(toBuyCount == 0 ? "Nothing to buy" : tickedCount + " of " + toBuyCount + " in the trolley");
        progress.setMax(Math.max(1, toBuyCount));
        progress.setProgressCompat(tickedCount, true);
        List<Row> rows = new ArrayList<>();
        List<ShoppingItem> toBuy = new ArrayList<>();
        List<ShoppingItem> owned = new ArrayList<>();
        for (ShoppingItem i : items) (i.owned ? owned : toBuy).add(i);

        // grouped by aisle, in the order you walk round the shop
        String aisle = null;
        for (ShoppingItem i : toBuy) {
            if (!i.aisle.equals(aisle)) {
                aisle = i.aisle;
                rows.add(Row.header(aisle));
            }
            rows.add(tickRow(d, i, "For " + String.join(", ", i.recipes)));
        }
        if (!owned.isEmpty() && d.settings.showOwnedOnShoppingList) {
            rows.add(Row.header("Already in your kitchen"));
            for (ShoppingItem i : owned) {
                Row r = tickRow(d, i, "In the " + i.ownedWhere.toLowerCase(java.util.Locale.UK)
                        + " · for " + String.join(", ", i.recipes));
                r.dimmed = true;
                rows.add(r);
            }
        }
        show(rows, d.plan == null || d.plan.remaining() == 0
                ? "🛒\n\nPlan some meals on This week and everything you need shows up here."
                : "✅\n\nYou've got everything you need.");
    }

    private Row tickRow(KitchenData d, ShoppingItem i, String subtitle) {
        Row r = Row.item(i.display(), subtitle, "", null);
        r.checkable = true;
        r.strikeWhenChecked = true;
        r.checked = d.shoppingTicked.contains(i.key);
        r.onCheck = checked -> {
            if (checked) d.shoppingTicked.add(i.key); else d.shoppingTicked.remove(i.key);
            save();
            refresh();
        };
        return r;
    }

    private String listText() {
        KitchenData d = data();
        return ShoppingList.toText(items, d.shoppingTicked, d.settings.shoppingListHeader);
    }

    private void share() {
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_TEXT, listText());
        startActivity(Intent.createChooser(send, "Send shopping list"));
    }

    private void copy() {
        ClipboardManager cm = (ClipboardManager) requireContext().getSystemService(Context.CLIPBOARD_SERVICE);
        cm.setPrimaryClip(ClipData.newPlainText("Shopping list", listText()));
        Ui.toast(requireContext(), "Copied. Paste it into your supermarket app's search or a note.");
    }
}
