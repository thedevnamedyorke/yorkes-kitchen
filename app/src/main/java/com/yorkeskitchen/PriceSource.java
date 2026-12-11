package com.yorkeskitchen;

import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;

import com.yorkeskitchen.core.Pricing;
import com.yorkeskitchen.core.Recipe;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Reads the average prices Trolley Trends shares (see its docs/sharing-prices.md).
 * Optional: if Trolley Trends isn't installed, or you haven't allowed it, there are
 * simply no prices and nothing is shown.
 */
public final class PriceSource {
    public static final String PERMISSION = "com.trolleytrends.permission.READ_PRICES";
    private static final String AUTHORITY = "com.trolleytrends.prices";
    private static final Uri URI = Uri.parse("content://" + AUTHORITY + "/prices");
    private static final long KEEP_MS = 10 * 60 * 1000;

    private static List<Pricing.Price> cache = Collections.emptyList();
    private static long loadedAt;

    private PriceSource() {}

    public static boolean installed(Context c) {
        return c.getPackageManager().resolveContentProvider(AUTHORITY, 0) != null;
    }

    public static boolean allowed(Context c) {
        return c.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED;
    }

    private static boolean loading;

    /**
     * The prices we have, without waiting. If they're more than 10 minutes old (or not read
     * yet), they're read again in the background and open screens are redrawn after.
     */
    public static synchronized List<Pricing.Price> get(Context c) {
        if (System.currentTimeMillis() - loadedAt >= KEEP_MS && !loading) {
            loading = true;
            Context app = c.getApplicationContext();
            Background.quick(() -> read(app), () -> {
                synchronized (PriceSource.class) { loading = false; }
                costs.clear();
                Sync.get(app).changed(); // redraw with the prices
            });
        }
        return cache;
    }

    /** The prices, reading them now if we never have. For screens about prices. */
    public static List<Pricing.Price> getNow(Context c) {
        synchronized (PriceSource.class) {
            if (loadedAt != 0 || loading) return get(c);
        }
        read(c.getApplicationContext());
        return cache;
    }

    private static List<Pricing.Price> read(Context c) {
        synchronized (PriceSource.class) { loadedAt = System.currentTimeMillis(); }
        List<Pricing.Price> out = new ArrayList<>();
        if (installed(c) && allowed(c)) {
            try (Cursor cur = c.getContentResolver().query(URI, null, null, null, null)) {
                while (cur != null && cur.moveToNext()) {
                    Pricing.Price p = new Pricing.Price();
                    p.product = cur.getString(cur.getColumnIndexOrThrow("product"));
                    p.pence = (int) cur.getLong(cur.getColumnIndexOrThrow("pence"));
                    p.times = cur.getInt(cur.getColumnIndexOrThrow("times"));
                    p.lastBought = cur.getString(cur.getColumnIndexOrThrow("last_bought"));
                    out.add(p);
                }
            } catch (RuntimeException e) {
                // Trolley Trends changed or was removed: just no prices
            }
        }
        synchronized (PriceSource.class) { cache = out; }
        return out;
    }

    /** Worked-out costs, by recipe, with what they were worked out from. */
    private static final java.util.Map<String, Object[]> costs = new java.util.concurrent.ConcurrentHashMap<>();

    private static String costKey(com.yorkeskitchen.core.KitchenData d, Recipe r) {
        return com.yorkeskitchen.core.Json.write(com.yorkeskitchen.core.Codec.recipeJson(r)) + "|" + cache.size()
                + "|" + com.yorkeskitchen.core.Json.write(com.yorkeskitchen.core.Codec.overrides(d.priceOverrides))
                + "|" + d.settings.staples;
    }

    /** The cost if it's already worked out, else null; work them out with warmCosts. */
    public static Pricing.Cost peekCost(Context c, Recipe r) {
        Object[] hit = costs.get(r.id);
        return hit != null && hit[0].equals(costKey(Store.get(c), r)) ? (Pricing.Cost) hit[1] : null;
    }

    /** Works out these recipes' costs in the background, then runs {@code done}. */
    public static void warmCosts(Context c, List<Recipe> recipes, Runnable done) {
        com.yorkeskitchen.core.KitchenData d = Store.get(c);
        // copies, so the screen can carry on changing things meanwhile
        List<Recipe> todo = new ArrayList<>();
        List<String> keys = new ArrayList<>();
        for (Recipe r : recipes) {
            Recipe copy = r.copy();
            copy.id = r.id;
            todo.add(copy);
            keys.add(costKey(d, r));
        }
        List<Pricing.Price> prices = new ArrayList<>(cache);
        List<String> staples = new ArrayList<>(d.settings.staples);
        java.util.Map<String, com.yorkeskitchen.core.PriceOverride> fixes = new java.util.HashMap<>(d.priceOverrides);
        Background.quick(() -> {
            for (int i = 0; i < todo.size(); i++) {
                costs.put(todo.get(i).id, new Object[]{keys.get(i), Pricing.cost(todo.get(i), prices, staples, fixes)});
            }
        }, done);
    }

    /** Forget the cached prices, e.g. after you allow access. */
    public static synchronized void reload() {
        loadedAt = 0;
        costs.clear();
    }

    /** True if there's anything to price with: Trolley Trends or your own prices. */
    public static boolean pricingOn(Context c) {
        return !get(c).isEmpty() || !Store.get(c).priceOverrides.isEmpty();
    }

    public static Pricing.Cost cost(Context c, Recipe r) {
        com.yorkeskitchen.core.KitchenData d = Store.get(c);
        return Pricing.cost(r, get(c), d.settings.staples, d.priceOverrides);
    }

    public static List<Pricing.Line> breakdown(Context c, Recipe r) {
        com.yorkeskitchen.core.KitchenData d = Store.get(c);
        return Pricing.breakdown(r, get(c), d.settings.staples, d.priceOverrides);
    }

    /** "About £3.40 · 85p a portion", or "" when there are no prices for it. */
    public static String costText(Context c, Recipe r) {
        if (!pricingOn(c)) return "";
        return cost(c, r).describe();
    }
}
