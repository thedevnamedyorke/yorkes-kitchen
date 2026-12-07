package com.yorkeskitchen;

import com.yorkeskitchen.core.Stats;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Fun numbers from what you've cooked. */
public class StatsActivity extends ListActivity {

    @Override
    protected void refresh() {
        Stats s = Stats.of(Store.get(this), LocalDate.now());
        List<Row> rows = new ArrayList<>();
        if (s.totalCooked > 0) {
            rows.add(Row.header("At a glance"));
            rows.add(Row.item("Meals cooked", "All time", String.valueOf(s.totalCooked), null));
            rows.add(Row.item("This month", "", String.valueOf(s.cookedThisMonth), null));
            rows.add(Row.item("Week streak", "Weeks in a row with a home-cooked meal · best " + s.bestWeekStreak,
                    s.weekStreak + (s.weekStreak >= 3 ? " 🔥" : ""), null));
            rows.add(Row.item("Different recipes cooked", s.neverTried + " still to try", String.valueOf(s.differentRecipes), null));
            if (s.averageRating > 0) {
                rows.add(Row.item("Average rating", "", String.format(Locale.UK, "★ %.1f", s.averageRating), null));
            }
            addTop(rows, "Most cooked", s.topMeals);
            addTop(rows, "Favourite cuisines", s.byCuisine);
            addTop(rows, "Meat, fish or veggie", s.byProtein);
        }
        show(rows, "Cook a few meals and mark them as cooked: your stats show up here.");
    }

    private void addTop(List<Row> rows, String title, Map<String, Integer> counts) {
        if (counts.isEmpty()) return;
        rows.add(Row.header(title));
        int i = 1;
        for (Map.Entry<String, Integer> e : counts.entrySet()) {
            rows.add(Row.item(i++ + ".  " + e.getKey(), "", e.getValue() + "×", null));
        }
    }
}
