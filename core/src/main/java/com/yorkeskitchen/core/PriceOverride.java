package com.yorkeskitchen.core;

/**
 * Your own fix for pricing one ingredient, used in every recipe that has it.
 * Either link it to a product you've bought, type your own price, or don't price it.
 */
public class PriceOverride {
    /** Ingredient name as Names.normalise gives it, e.g. "garlic clove". */
    public String ingredient = "";
    /** Product from Trolley Trends to use, or "". */
    public String product = "";
    /** Your own price in pence (0 = not set), for the pack described below. */
    public int pence;
    /** What that price buys: "500g", "1kg", "4" (items) or "" for one. */
    public String pack = "";
    /** Leave this ingredient out of prices. */
    public boolean ignore;

    public String describe() {
        if (ignore) return "Not priced";
        if (!product.isEmpty()) return "Uses " + product;
        if (pence > 0) return Pricing.money(pence) + (pack.isEmpty() ? " each" : " for " + pack);
        return "Automatic";
    }
}
