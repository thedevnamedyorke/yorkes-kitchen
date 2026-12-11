package com.yorkeskitchen.core;

import java.util.Locale;

/**
 * Which pages in the recipe browser are worth reading for a recipe.
 *
 * Reading a page means taking all its text, which on a long Slimming World list (after a
 * few "load more"s) is a lot of work, done every time you go back to the list. Slimming
 * World's recipes are always at slimmingworld.co.uk/recipes/&lt;recipe-name&gt;, so its other
 * pages (lists, searches, categories) are skipped. Other sites are read as before.
 */
public final class BrowseRules {
    private BrowseRules() {}

    public static boolean worthReading(String url) {
        if (url == null) return false;
        String u = url.toLowerCase(Locale.ROOT);
        if (!u.contains("slimmingworld.")) return true; // other sites: as before
        String path = u.replaceFirst("^[a-z]+://[^/]+", "");
        int q = path.indexOf('?');
        if (q >= 0) path = path.substring(0, q);
        int h = path.indexOf('#');
        if (h >= 0) path = path.substring(0, h);
        while (path.endsWith("/")) path = path.substring(0, path.length() - 1);
        // "/recipes/<name>" and nothing more; "/recipes" itself and searches are lists
        return path.matches("/recipes/[^/]+") && !path.matches("/recipes/(search|category|categories|collections?|all)");
    }
}
