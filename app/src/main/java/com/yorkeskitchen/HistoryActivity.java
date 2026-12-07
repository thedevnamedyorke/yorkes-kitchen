package com.yorkeskitchen;

import android.content.Intent;

import com.yorkeskitchen.core.HistoryEntry;
import com.yorkeskitchen.core.KitchenData;
import com.yorkeskitchen.core.Recipe;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Everything you've cooked, newest first, by month. */
public class HistoryActivity extends ListActivity {

    @Override
    protected void refresh() {
        KitchenData d = Store.get(this);
        List<HistoryEntry> entries = new ArrayList<>(d.history);
        entries.sort((a, b) -> b.date.compareTo(a.date));
        List<Row> rows = new ArrayList<>();
        String month = "";
        for (HistoryEntry h : entries) {
            String m = monthOf(h.date);
            if (!m.equals(month)) {
                rows.add(Row.header(m));
                month = m;
            }
            Recipe r = d.recipe(h.recipeId);
            Runnable open = r == null ? null : () -> startActivity(
                    new Intent(this, RecipeDetailActivity.class).putExtra(RecipeDetailActivity.EXTRA_ID, r.id));
            rows.add(Row.item(h.recipeName, Ui.prettyDate(h.date) + (h.note.isEmpty() ? "" : " · 📝 " + h.note),
                    Ui.stars(h.rating), open)
                    .longClick(() -> Ui.confirm(this, "Remove this entry?",
                            h.recipeName + " on " + Ui.prettyDate(h.date), "Remove", () -> {
                                d.history.remove(h);
                                Store.save(this);
                                refresh();
                            })));
        }
        show(rows, "Nothing cooked yet.\nWhen you finish a meal, tap \"mark as cooked\" and it shows up here.");
    }

    private static String monthOf(String iso) {
        try {
            return LocalDate.parse(iso).format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.UK));
        } catch (RuntimeException e) {
            return "Undated";
        }
    }
}
