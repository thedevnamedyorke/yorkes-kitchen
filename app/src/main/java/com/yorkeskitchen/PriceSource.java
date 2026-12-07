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

    /** The prices, read at most every 10 minutes. Empty if there aren't any. */
    public static synchronized List<Pricing.Price> get(Context c) {
        if (System.currentTimeMillis() - loadedAt < KEEP_MS) return cache;
        loadedAt = System.currentTimeMillis();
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
        cache = out;
        return cache;
    }

    /** Forget the cached prices, e.g. after you allow access. */
    public static synchronized void reload() {
        loadedAt = 0;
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
