package com.yorkeskitchen.core;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Splits an ingredient line into amount, unit, name and note.
 * <pre>
 *   "200g chicken breast, diced"          -> 200, g, chicken breast, diced
 *   "2 x 400g tins chopped tomatoes"      -> 800, g, chopped tomatoes
 *   "1½ tsp smoked paprika"               -> 1.5, tsp, smoked paprika
 *   "1 onion, finely chopped"             -> 1, "", onion, finely chopped
 *   "salt and pepper"                     -> null, "", salt and pepper
 * </pre>
 */
public final class IngredientParser {
    private IngredientParser() {}

    private static final Map<String, String> UNITS = new HashMap<>();

    static {
        alias("g", "g", "gr", "gram", "grams", "gm", "gms");
        alias("kg", "kg", "kgs", "kilo", "kilos", "kilogram", "kilograms");
        alias("ml", "ml", "mls", "millilitre", "millilitres", "milliliter", "milliliters");
        alias("l", "l", "litre", "litres", "liter", "liters", "ltr");
        alias("tsp", "tsp", "tsps", "teaspoon", "teaspoons", "tspn");
        alias("tbsp", "tbsp", "tbsps", "tablespoon", "tablespoons", "tbs", "tblsp", "tbl");
        alias("cup", "cup", "cups");
        alias("oz", "oz", "ounce", "ounces");
        alias("lb", "lb", "lbs", "pound", "pounds");
        alias("clove", "clove", "cloves");
        alias("tin", "tin", "tins", "can", "cans");
        alias("pack", "pack", "packs", "packet", "packets", "pkt");
        alias("bunch", "bunch", "bunches");
        alias("pinch", "pinch", "pinches");
        alias("slice", "slice", "slices");
        alias("rasher", "rasher", "rashers");
        alias("handful", "handful", "handfuls");
        alias("sachet", "sachet", "sachets");
        alias("jar", "jar", "jars");
        alias("bag", "bag", "bags");
        alias("sprig", "sprig", "sprigs");
        alias("stick", "stick", "sticks");
        alias("cube", "cube", "cubes");
        alias("pot", "pot", "pots");
        alias("bottle", "bottle", "bottles");
    }

    private static void alias(String unit, String... names) {
        for (String n : names) UNITS.put(n, unit);
    }

    private static final String NUM = "(\\d+\\s+\\d+/\\d+|\\d+/\\d+|\\d+(?:\\.\\d+)?)";
    /** amount, optional range end */
    private static final Pattern QTY = Pattern.compile(
            "^" + NUM + "(?:\\s*(?:-|–|to)\\s*" + NUM + ")?\\s*", Pattern.CASE_INSENSITIVE);
    private static final Pattern TIMES = Pattern.compile("^(?:x|×)\\s*", Pattern.CASE_INSENSITIVE);
    private static final Pattern WORD = Pattern.compile("^([a-zA-Z]+)\\.?(?=\\s|$|,)");
    private static final Pattern BULLET = Pattern.compile("^[\\s•·▪◦*\\-–—>»oO](?=\\s)\\s*|^[•·▪◦*]\\s*");

    public static Ingredient parse(String line) {
        Ingredient ing = new Ingredient();
        String text = cleanLine(line);
        ing.text = text;
        String rest = text;

        Double qty = null;
        String unit = "";

        Matcher m = QTY.matcher(rest);
        if (m.find()) {
            qty = number(m.group(2) != null ? m.group(2) : m.group(1));
            rest = rest.substring(m.end());

            // "2 x 400g tins ..." -> multiply
            Matcher t = TIMES.matcher(rest);
            if (t.find()) {
                String afterX = rest.substring(t.end());
                Matcher m2 = QTY.matcher(afterX);
                if (m2.find()) {
                    Double inner = number(m2.group(2) != null ? m2.group(2) : m2.group(1));
                    if (inner != null && qty != null) qty = qty * inner;
                    rest = afterX.substring(m2.end());
                } else {
                    rest = afterX;
                }
            }

            unit = readUnit(rest);
            if (!unit.isEmpty()) {
                rest = rest.substring(unitLength(rest)).trim();
                // "400g tin chopped tomatoes": a container word after a weight is just packaging
                if (isMeasure(unit)) {
                    String container = readUnit(rest);
                    if (container.equals("tin") || container.equals("pack") || container.equals("jar")
                            || container.equals("bag") || container.equals("pot") || container.equals("bottle")) {
                        rest = rest.substring(unitLength(rest)).trim();
                    }
                }
            }
            if (rest.toLowerCase(Locale.ROOT).startsWith("of ")) rest = rest.substring(3);
        }

        String name = rest.trim();
        String note = "";
        int cut = indexOfNote(name);
        if (cut >= 0) {
            note = name.substring(cut).replaceFirst("^[,(\\-–\\s]+", "").replaceAll("\\)$", "").trim();
            name = name.substring(0, cut).trim();
        }

        ing.quantity = qty;
        ing.unit = unit;
        ing.name = name;
        ing.note = note;
        return ing;
    }

    /** Removes bullets and OCR noise and turns ½ into 1/2. */
    public static String cleanLine(String line) {
        if (line == null) return "";
        String s = line.trim()
                .replace("½", " 1/2").replace("¼", " 1/4").replace("¾", " 3/4")
                .replace("⅓", " 1/3").replace("⅔", " 2/3").replace("⅛", " 1/8")
                .replace("⁄", "/");
        s = BULLET.matcher(s.trim()).replaceFirst("");
        s = s.replaceAll("\\s+", " ").trim();
        // "1 1/2" stays, but a lone leading space from "½" replacements is trimmed above
        s = s.replaceAll("(\\d)\\s+(\\d+/\\d+)", "$1 $2");
        return s;
    }

    private static String readUnit(String rest) {
        Matcher w = WORD.matcher(rest);
        if (!w.find()) return "";
        String u = UNITS.get(w.group(1).toLowerCase(Locale.ROOT));
        return u == null ? "" : u;
    }

    private static int unitLength(String rest) {
        Matcher w = WORD.matcher(rest);
        return w.find() ? w.end() : 0;
    }

    static boolean isMeasure(String unit) {
        switch (unit) {
            case "g": case "kg": case "ml": case "l": case "oz": case "lb": return true;
            default: return false;
        }
    }

    private static int indexOfNote(String name) {
        int comma = name.indexOf(',');
        int paren = name.indexOf('(');
        int dash = name.indexOf(" - ");
        int best = -1;
        for (int i : new int[]{comma, paren, dash}) {
            if (i > 0 && (best < 0 || i < best)) best = i;
        }
        return best;
    }

    static Double number(String s) {
        if (s == null) return null;
        s = s.trim();
        try {
            if (s.contains(" ")) {
                String[] parts = s.split("\\s+");
                return Double.parseDouble(parts[0]) + fraction(parts[1]);
            }
            if (s.contains("/")) return fraction(s);
            return Double.parseDouble(s);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static double fraction(String s) {
        String[] p = s.split("/");
        double den = Double.parseDouble(p[1]);
        return den == 0 ? 0 : Double.parseDouble(p[0]) / den;
    }

    /** 1.5 -> "1½", 0.25 -> "¼", 800 -> "800". */
    public static String formatQuantity(double q) {
        long whole = (long) Math.floor(q);
        double frac = q - whole;
        String f = "";
        if (Math.abs(frac) < 0.05) f = "";
        else if (Math.abs(frac - 0.25) < 0.05) f = "¼";
        else if (Math.abs(frac - 0.333) < 0.05) f = "⅓";
        else if (Math.abs(frac - 0.5) < 0.05) f = "½";
        else if (Math.abs(frac - 0.667) < 0.05) f = "⅔";
        else if (Math.abs(frac - 0.75) < 0.05) f = "¾";
        else if (Math.abs(frac - 1) < 0.05) { whole++; f = ""; }
        else return String.format(Locale.ROOT, "%.1f", q);
        if (whole == 0 && !f.isEmpty()) return f;
        return whole + f;
    }

    /** "800g", "2 tins", "1½ tsp", "3" */
    public static String formatAmount(Double qty, String unit) {
        if (qty == null) return "";
        String q = formatQuantity(qty);
        if (unit == null || unit.isEmpty()) return q;
        if (isMeasure(unit)) return q + unit;
        String u = unit;
        if (qty > 1.05 && !unit.equals("tsp") && !unit.equals("tbsp")) {
            u = unit.endsWith("ch") || unit.endsWith("sh") ? unit + "es" : unit + "s";
        }
        return q + " " + u;
    }
}
