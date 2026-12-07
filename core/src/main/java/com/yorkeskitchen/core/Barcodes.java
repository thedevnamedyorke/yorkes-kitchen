package com.yorkeskitchen.core;

import java.util.Map;

/**
 * Turns a product barcode into a name, using Open Food Facts (a free, open database of
 * food products). The app does the download; this reads the answer.
 */
public final class Barcodes {
    private Barcodes() {}

    public static String lookupUrl(String barcode) {
        return "https://world.openfoodfacts.org/api/v2/product/" + barcode.replaceAll("\\D", "")
                + ".json?fields=product_name,product_name_en,generic_name,brands,quantity";
    }

    /** "Chopped Tomatoes", or "" if the product isn't known. */
    public static String nameFrom(String json) {
        Map<String, Object> m;
        try {
            m = Json.obj(Json.parse(json));
        } catch (RuntimeException e) {
            return "";
        }
        if (Json.integer(m, "status", 0) != 1) return "";
        Map<String, Object> p = Json.obj(m.get("product"));
        String name = Json.str(p, "product_name_en", "");
        if (name.isEmpty()) name = Json.str(p, "product_name", "");
        if (name.isEmpty()) name = Json.str(p, "generic_name", "");
        return name.replaceAll("\\s+", " ").trim();
    }

    /** "400 g", or "". */
    public static String quantityFrom(String json) {
        try {
            return Json.str(Json.obj(Json.obj(Json.parse(json)).get("product")), "quantity", "").trim();
        } catch (RuntimeException e) {
            return "";
        }
    }
}
