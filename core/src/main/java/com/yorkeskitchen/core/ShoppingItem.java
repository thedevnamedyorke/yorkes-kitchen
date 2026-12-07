package com.yorkeskitchen.core;

import java.util.ArrayList;
import java.util.List;

public class ShoppingItem {
    /** Stable key used to remember ticks. */
    public String key = "";
    /** Where it is in the shop, see Aisles. */
    public String aisle = Aisles.OTHER;
    public String name = "";
    /** Added-up amount, e.g. "800g", or "" when the recipes don't say. */
    public String amount = "";
    /** Lines that couldn't be added up, e.g. "1 tin" alongside "200g". */
    public List<String> extras = new ArrayList<>();
    public List<String> recipes = new ArrayList<>();
    /** You already have something matching this in the kitchen. */
    public boolean owned;
    public String ownedWhere = "";

    public String display() {
        StringBuilder sb = new StringBuilder();
        if (!amount.isEmpty()) sb.append(amount).append(' ');
        sb.append(name);
        for (String e : extras) sb.append(" + ").append(e);
        return sb.toString();
    }
}
