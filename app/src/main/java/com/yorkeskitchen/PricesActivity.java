package com.yorkeskitchen;

import android.view.Menu;
import android.view.MenuItem;

import androidx.appcompat.widget.SearchView;

import com.yorkeskitchen.core.KitchenData;
import com.yorkeskitchen.core.PriceOverride;
import com.yorkeskitchen.core.Pricing;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Every product and price Trolley Trends shares, plus your own fixes. */
public class PricesActivity extends ListActivity {
    private String query = "";

    @Override
    protected void refresh() {
        KitchenData d = Store.get(this);
        List<Row> rows = new ArrayList<>();

        List<PriceOverride> fixes = new ArrayList<>(d.priceOverrides.values());
        fixes.removeIf(o -> !matches(o.ingredient + " " + o.product));
        if (!fixes.isEmpty()) {
            rows.add(Row.header("Your fixes (" + fixes.size() + ")"));
            for (PriceOverride o : fixes) {
                rows.add(Row.item(o.ingredient, o.describe(), "✎",
                        () -> PriceDialogs.edit(this, o.ingredient, null, this::refresh)));
            }
        }

        List<Pricing.Price> prices = new ArrayList<>(PriceSource.getNow(this));
        prices.removeIf(p -> !matches(p.product));
        if (!prices.isEmpty()) {
            rows.add(Row.header("From Trolley Trends (" + prices.size() + ")"));
            for (Pricing.Price p : prices) {
                String when = p.lastBought == null || p.lastBought.isEmpty() ? "" : ", last " + Ui.prettyDate(p.lastBought);
                rows.add(Row.item(p.product, "Bought " + p.times + "×" + when, Pricing.money(p.pence), null));
            }
        }
        show(rows, PriceSource.installed(this)
                ? "No prices yet. Read some orders in Trolley Trends, then come back."
                : "Install Trolley Trends to see prices here, or set your own by tapping an ingredient on any recipe.");
    }

    private boolean matches(String text) {
        return query.isEmpty() || text.toLowerCase(Locale.ROOT).contains(query);
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        MenuItem item = menu.add("Search");
        item.setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS | MenuItem.SHOW_AS_ACTION_COLLAPSE_ACTION_VIEW);
        item.setIcon(R.drawable.ic_search);
        SearchView sv = new SearchView(this);
        sv.setQueryHint("Search products");
        sv.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
            @Override public boolean onQueryTextSubmit(String q) { return true; }
            @Override public boolean onQueryTextChange(String q) {
                query = q.trim().toLowerCase(Locale.ROOT);
                refresh();
                return true;
            }
        });
        item.setActionView(sv);
        return true;
    }
}
