package com.yorkeskitchen.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads a recipe from a web page. Most recipe sites (BBC Good Food, Allrecipes, many
 * blogs) include a hidden, standard description of the recipe for search engines
 * ("schema.org/Recipe" in a JSON-LD script), so we read that rather than the page layout.
 */
public final class RecipeWebParser {
    private RecipeWebParser() {}

    public static final class Imported {
        public Recipe recipe;
        /** Picture of the dish on the page, or "". */
        public String imageUrl = "";
    }

    private static final Pattern LD_JSON = Pattern.compile(
            "<script[^>]*type\\s*=\\s*[\"']application/ld\\+json[\"'][^>]*>(.*?)</script>",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

    /** The recipe on the page, or null if the page doesn't describe one. */
    public static Imported fromHtml(String html, String url, Settings settings) {
        Matcher m = LD_JSON.matcher(html);
        while (m.find()) {
            Object json;
            try {
                json = Json.parse(m.group(1).trim());
            } catch (RuntimeException e) {
                continue;
            }
            Map<String, Object> found = findRecipe(json, 0);
            if (found != null) return toRecipe(found, url, settings);
        }
        return null;
    }

    private static Map<String, Object> findRecipe(Object o, int depth) {
        if (depth > 6) return null;
        if (o instanceof List) {
            for (Object x : Json.arr(o)) {
                Map<String, Object> r = findRecipe(x, depth + 1);
                if (r != null) return r;
            }
        } else if (o instanceof Map) {
            Map<String, Object> map = Json.obj(o);
            if (isRecipe(map.get("@type"))) return map;
            for (String key : new String[]{"@graph", "mainEntity", "mainEntityOfPage", "itemListElement"}) {
                Map<String, Object> r = findRecipe(map.get(key), depth + 1);
                if (r != null) return r;
            }
        }
        return null;
    }

    private static boolean isRecipe(Object type) {
        if (type instanceof String) return "Recipe".equalsIgnoreCase((String) type);
        for (Object t : Json.arr(type)) if ("Recipe".equalsIgnoreCase(String.valueOf(t))) return true;
        return false;
    }

    private static Imported toRecipe(Map<String, Object> m, String url, Settings settings) {
        Recipe r = new Recipe();
        r.name = clean(text(m.get("name")));
        r.sourceUrl = url == null ? "" : url;
        for (Object line : Json.arr(m.get("recipeIngredient"))) {
            String t = clean(text(line));
            if (!t.isEmpty()) r.ingredients.add(IngredientParser.parse(t));
        }
        if (r.ingredients.isEmpty()) {
            for (Object line : Json.arr(m.get("ingredients"))) {
                String t = clean(text(line));
                if (!t.isEmpty()) r.ingredients.add(IngredientParser.parse(t));
            }
        }
        steps(m.get("recipeInstructions"), r.method);
        r.prepMinutes = minutes(text(m.get("prepTime")));
        r.cookMinutes = minutes(text(m.get("cookTime")));
        if (r.prepMinutes == 0 && r.cookMinutes == 0) r.cookMinutes = minutes(text(m.get("totalTime")));
        r.serves = firstNumber(text(firstOf(m.get("recipeYield"))));

        String cuisine = clean(text(firstOf(m.get("recipeCuisine"))));
        r.cuisine = "";
        for (String c : settings.cuisines) if (c.equalsIgnoreCase(cuisine)) r.cuisine = c;
        if (r.cuisine.isEmpty()) r.cuisine = Guesser.cuisine(r, settings.cuisines);
        r.protein = Guesser.protein(r, settings.proteins);
        String description = clean(text(m.get("description")));
        if (!description.isEmpty()) r.notes = description;

        Imported out = new Imported();
        out.recipe = r;
        out.imageUrl = imageUrl(m.get("image"));
        return out;
    }

    private static void steps(Object o, List<String> out) {
        if (o == null) return;
        if (o instanceof String) {
            for (String line : clean((String) o).split("\\n+|(?<=\\.)\\s{2,}")) {
                String t = line.trim().replaceFirst("^\\d{1,2}[.)]\\s*", "");
                if (!t.isEmpty()) out.add(t);
            }
            return;
        }
        if (o instanceof List) {
            for (Object x : Json.arr(o)) steps(x, out);
            return;
        }
        Map<String, Object> m = Json.obj(o);
        String type = text(m.get("@type"));
        if ("HowToSection".equalsIgnoreCase(type)) {
            steps(m.get("itemListElement"), out);
        } else {
            String t = clean(text(m.containsKey("text") ? m.get("text") : m.get("name")));
            if (!t.isEmpty()) out.add(t);
        }
    }

    private static Object firstOf(Object o) {
        if (o instanceof List && !Json.arr(o).isEmpty()) return Json.arr(o).get(0);
        return o;
    }

    private static String text(Object o) {
        if (o == null) return "";
        if (o instanceof String) return (String) o;
        if (o instanceof Double) {
            double d = (Double) o;
            return d == Math.rint(d) ? String.valueOf((long) d) : String.valueOf(d);
        }
        if (o instanceof Map) return text(Json.obj(o).get("text"));
        return String.valueOf(o);
    }

    private static String imageUrl(Object o) {
        Object first = firstOf(o);
        if (first instanceof String) return (String) first;
        if (first instanceof Map) return Json.str(Json.obj(first), "url", "");
        return "";
    }

    /** "PT1H30M" -> 90 */
    static int minutes(String iso) {
        if (iso == null || iso.isEmpty()) return 0;
        String u = iso.toUpperCase(Locale.ROOT);
        String time = u.contains("T") ? u.substring(u.indexOf('T')) : u;
        int total = 0;
        Matcher h = Pattern.compile("(\\d+)H").matcher(time);
        if (h.find()) total += Integer.parseInt(h.group(1)) * 60;
        Matcher m = Pattern.compile("(\\d+)M").matcher(time);
        if (m.find()) total += Integer.parseInt(m.group(1));
        return total;
    }

    private static int firstNumber(String s) {
        Matcher m = Pattern.compile("(\\d+)").matcher(s);
        return m.find() ? Integer.parseInt(m.group(1)) : 0;
    }

    /** Removes HTML tags and turns &amp; and friends back into characters. */
    static String clean(String s) {
        if (s == null) return "";
        String t = s.replaceAll("(?i)<br\\s*/?>", "\n").replaceAll("<[^>]+>", "");
        Matcher m = Pattern.compile("&#(x?)([0-9a-fA-F]+);").matcher(t);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            int code = Integer.parseInt(m.group(2), m.group(1).isEmpty() ? 10 : 16);
            m.appendReplacement(sb, Matcher.quoteReplacement(new String(Character.toChars(code))));
        }
        m.appendTail(sb);
        t = sb.toString().replace("&amp;", "&").replace("&quot;", "\"").replace("&apos;", "'")
                .replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ")
                .replace("&frac12;", "½").replace("&frac14;", "¼").replace("&frac34;", "¾");
        return t.replaceAll("[ \\t]+", " ").trim();
    }
}
