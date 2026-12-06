package com.yorkeskitchen.core;

/** An ingredient you already have, in the fridge, freezer or cupboard. */
public class PantryItem {
    public String id = Ids.newId();
    public String name = "";
    public String location = "Fridge";
    /** Free text such as "500g" or "half a bag". */
    public String amount = "";
    /** yyyy-MM-dd */
    public String addedOn = "";
}
