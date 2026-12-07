package com.yorkeskitchen.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns the text read from a photo of a recipe into a draft {@link Recipe}.
 * It looks for the usual headings ("Ingredients", "Method"), the prep and cook
 * times and servings, and treats the first real line as the name. A syns line
 * is copied into the notes as it was written.
 * The result is always shown to the user to check before saving.
 */
public final class RecipeTextParser {
    private RecipeTextParser() {}

    private static final Pattern INGREDIENTS_HEADER = Pattern.compile(
            "^(ingredients?|you('|’)?ll need|you will need|what you need|shopping list)\\b\\s*:?\\s*(.*)$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern METHOD_HEADER = Pattern.compile(
            "^(method|directions|instructions|preparation|how to make( it)?|steps|to make)\\b\\s*:?\\s*(.*)$",
            Pattern.CASE_INSENSITIVE);

    private static final String TIME =
            "((?:\\d+\\s*(?:h|hr|hrs|hour|hours)\\b\\s*(?:and\\s*)?)?(?:\\d+\\s*(?:m|min|mins|minute|minutes)\\b)?)";
    private static final Pattern PREP = Pattern.compile(
            "\\bprep(?:aration)?(?:\\s*time)?\\s*[:\\-]?\\s*" + TIME, Pattern.CASE_INSENSITIVE);
    private static final Pattern COOK = Pattern.compile(
            "\\bcook(?:ing)?(?:\\s*time)?\\s*[:\\-]?\\s*" + TIME, Pattern.CASE_INSENSITIVE);
    private static final Pattern TOTAL = Pattern.compile(
            "\\b(?:ready in|total(?:\\s*time)?|takes)\\s*[:\\-]?\\s*" + TIME, Pattern.CASE_INSENSITIVE);
    private static final Pattern SERVES = Pattern.compile(
            "\\b(?:serves|servings|makes|portions)\\s*[:\\-]?\\s*(\\d+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern SYNS = Pattern.compile(
            "(?:(\\d+(?:\\.\\d+)?|\\d+\\s*1/2|½)\\s*syns?\\b|\\bsyns?\\s*(?:per serving|each)?\\s*[:\\-]?\\s*(\\d+(?:\\.\\d+)?)|\\bsyn[\\s-]?free\\b)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern HOURS = Pattern.compile("(\\d+)\\s*(?:h|hr|hrs|hour|hours)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern MINUTES = Pattern.compile("(\\d+)\\s*(?:m|min|mins|minute|minutes)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern STEP_NUMBER = Pattern.compile("^(?:step\\s*)?(\\d{1,2})\\s*[.):\\-]\\s*(.*)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern STARTS_WITH_AMOUNT = Pattern.compile(
            "^(\\d|½|¼|¾|⅓|⅔|a\\s+(pinch|handful|few|little|bunch|splash|knob)\\b|pinch\\b|handful\\b)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern NOISE = Pattern.compile(
            "^(extra easy|slimming world|syn free|vegetarian|vegan|gluten free|dairy free|freezable|"
                    + "suitable for freezing|page \\d+|\\d+)$", Pattern.CASE_INSENSITIVE);

    public static Recipe parse(String text, Settings settings) {
        Recipe r = new Recipe();
        List<String> lines = new ArrayList<>();
        for (String l : text.split("\\r?\\n")) {
            String t = l.trim();
            if (!t.isEmpty()) lines.add(t);
        }

        int ingStart = -1, methodStart = -1;
        String ingInline = "", methodInline = "";
        for (int i = 0; i < lines.size(); i++) {
            Matcher mi = INGREDIENTS_HEADER.matcher(lines.get(i));
            if (ingStart < 0 && mi.matches()) { ingStart = i; ingInline = mi.group(3); continue; }
            Matcher mm = METHOD_HEADER.matcher(lines.get(i));
            if (methodStart < 0 && mm.matches() && (ingStart < 0 || i > ingStart)) {
                methodStart = i;
                methodInline = mm.group(3);
            }
        }

        // Metadata: only look outside the method so "cook for 20 mins" isn't taken as the cook time.
        boolean[] used = new boolean[lines.size()];
        int metaEnd = methodStart < 0 ? lines.size() : methodStart;
        int totalMinutes = 0;
        for (int i = 0; i < metaEnd; i++) {
            String l = lines.get(i);
            boolean meta = false;
            Matcher m;
            if ((m = PREP.matcher(l)).find() && !m.group(1).trim().isEmpty()) { r.prepMinutes = minutes(m.group(1)); meta = true; }
            if ((m = COOK.matcher(l)).find() && !m.group(1).trim().isEmpty()) { r.cookMinutes = minutes(m.group(1)); meta = true; }
            if ((m = TOTAL.matcher(l)).find() && !m.group(1).trim().isEmpty()) { totalMinutes = minutes(m.group(1)); meta = true; }
            if ((m = SERVES.matcher(l)).find()) { r.serves = Integer.parseInt(m.group(1)); meta = true; }
            if (SYNS.matcher(l).find()) {
                r.notes = (r.notes.isEmpty() ? "" : r.notes + "\n") + l;
                meta = true;
            }
            if (meta && l.length() < 60) used[i] = true;
        }
        if (r.prepMinutes == 0 && r.cookMinutes == 0 && totalMinutes > 0) r.cookMinutes = totalMinutes;

        // Name: first line before the ingredients that isn't metadata or a badge like "Extra Easy".
        int nameLimit = ingStart >= 0 ? ingStart : (methodStart >= 0 ? methodStart : lines.size());
        for (int i = 0; i < nameLimit; i++) {
            String l = lines.get(i);
            if (used[i] || NOISE.matcher(l).matches() || !l.matches(".*[A-Za-z]{3,}.*")) continue;
            if (STARTS_WITH_AMOUNT.matcher(l).find()) continue;
            r.name = tidyTitle(l);
            used[i] = true;
            break;
        }

        // Ingredients
        List<String> ingLines = new ArrayList<>();
        if (ingStart >= 0) {
            if (!ingInline.isEmpty()) ingLines.add(ingInline);
            int end = methodStart > ingStart ? methodStart : lines.size();
            for (int i = ingStart + 1; i < end; i++) if (!used[i]) ingLines.add(lines.get(i));
        } else {
            for (int i = 0; i < metaEnd; i++) {
                if (!used[i] && STARTS_WITH_AMOUNT.matcher(IngredientParser.cleanLine(lines.get(i))).find()) {
                    ingLines.add(lines.get(i));
                    used[i] = true;
                }
            }
        }
        String current = null;
        for (String l : ingLines) {
            String c = IngredientParser.cleanLine(l);
            if (c.isEmpty() || NOISE.matcher(c).matches()) continue;
            if (c.endsWith(":")) continue; // "For the sauce:"
            boolean continuation = current != null && Character.isLowerCase(c.charAt(0))
                    && !STARTS_WITH_AMOUNT.matcher(c).find();
            if (continuation) {
                current = current + " " + c;
            } else {
                if (current != null) r.ingredients.add(IngredientParser.parse(current));
                current = c;
            }
        }
        if (current != null) r.ingredients.add(IngredientParser.parse(current));

        // Method
        List<String> methodLines = new ArrayList<>();
        if (methodStart >= 0) {
            if (!methodInline.isEmpty()) methodLines.add(methodInline);
            for (int i = methodStart + 1; i < lines.size(); i++) methodLines.add(lines.get(i));
        } else if (ingStart < 0) {
            for (int i = 0; i < lines.size(); i++) {
                if (!used[i] && lines.get(i).length() >= 40) methodLines.add(lines.get(i));
            }
        }
        r.method = steps(methodLines);

        r.protein = Guesser.protein(r, settings.proteins);
        r.cuisine = Guesser.cuisine(r, settings.cuisines);
        return r;
    }

    private static final Pattern PAGE_INGREDIENTS = Pattern.compile("^ingredients?\\b.{0,25}$", Pattern.CASE_INSENSITIVE);
    private static final Pattern PAGE_END = Pattern.compile(
            "^(share( this)?|related( recipes)?|you (may|might) also like|more recipes|similar recipes|comments?"
                    + "|leave a (comment|reply)|rate this|reviews?|tags?|newsletter|sign up|latest|popular)\\b.{0,40}$",
            Pattern.CASE_INSENSITIVE);

    /**
     * Reads a recipe from the visible text of a web page (for sites without a hidden recipe
     * description): starts at the "Ingredients" heading, stops at things like "Share" or
     * "You might also like". The page title gives the name. Null if it doesn't look like a recipe.
     */
    public static Recipe fromPageText(String text, String pageTitle, Settings settings) {
        String[] all = text.split("\\r?\\n");
        int start = -1;
        for (int i = 0; i < all.length; i++) {
            if (PAGE_INGREDIENTS.matcher(all[i].trim()).matches()) { start = i; break; }
        }
        if (start < 0) return null;
        StringBuilder body = new StringBuilder();
        // lines just above the ingredients often hold "Serves 4", "Ready in 30 mins"
        for (int i = Math.max(0, start - 8); i < start; i++) {
            String l = all[i].trim();
            if (SERVES.matcher(l).find() || PREP.matcher(l).find() || COOK.matcher(l).find() || TOTAL.matcher(l).find()) {
                body.append(l).append('\n');
            }
        }
        for (int i = start; i < all.length; i++) {
            String l = all[i].trim();
            if (i > start + 2 && PAGE_END.matcher(l).matches()) break;
            body.append(l).append('\n');
        }
        Recipe r = parse(body.toString(), settings);
        String name = pageTitle == null ? "" : pageTitle.split("\\s+[|–—-]\\s+")[0].trim();
        if (!name.isEmpty()) r.name = name;
        if (r.ingredients.size() < 2 || r.method.isEmpty()) return null;
        r.protein = Guesser.protein(r, settings.proteins);
        r.cuisine = Guesser.cuisine(r, settings.cuisines);
        return r;
    }

    static List<String> steps(List<String> lines) {
        boolean numbered = false;
        for (String l : lines) if (STEP_NUMBER.matcher(l).matches()) { numbered = true; break; }

        List<String> out = new ArrayList<>();
        StringBuilder cur = null;
        for (String raw : lines) {
            String l = raw.trim();
            if (l.isEmpty() || NOISE.matcher(l).matches()) continue;
            boolean startNew;
            if (numbered) {
                Matcher m = STEP_NUMBER.matcher(l);
                startNew = m.matches();
                if (startNew) l = m.group(2).trim();
            } else {
                startNew = cur == null || (endsSentence(cur) && Character.isUpperCase(l.charAt(0)));
            }
            if (startNew || cur == null) {
                if (cur != null && cur.length() > 0) out.add(cur.toString().trim());
                cur = new StringBuilder(l);
            } else {
                // join words split across lines with a hyphen: "chop-\nped"
                if (cur.length() > 0 && cur.charAt(cur.length() - 1) == '-') cur.setLength(cur.length() - 1);
                else cur.append(' ');
                cur.append(l);
            }
        }
        if (cur != null && cur.length() > 0) out.add(cur.toString().trim());
        out.removeIf(String::isEmpty);
        return out;
    }

    private static boolean endsSentence(StringBuilder sb) {
        String s = sb.toString().trim();
        return s.endsWith(".") || s.endsWith("!") || s.endsWith(")");
    }

    static int minutes(String s) {
        int total = 0;
        Matcher h = HOURS.matcher(s);
        if (h.find()) total += Integer.parseInt(h.group(1)) * 60;
        Matcher m = MINUTES.matcher(s);
        if (m.find()) total += Integer.parseInt(m.group(1));
        return total;
    }

    /** "CHICKEN TIKKA MASALA" -> "Chicken Tikka Masala"; other text is left alone. */
    static String tidyTitle(String s) {
        s = s.replaceAll("\\s+", " ").trim();
        if (!s.equals(s.toUpperCase(Locale.ROOT))) return s;
        StringBuilder sb = new StringBuilder();
        for (String w : s.toLowerCase(Locale.ROOT).split(" ")) {
            if (sb.length() > 0) sb.append(' ');
            boolean small = sb.length() > 0 && (w.equals("and") || w.equals("with") || w.equals("of")
                    || w.equals("in") || w.equals("the") || w.equals("a") || w.equals("on"));
            sb.append(small || w.isEmpty() ? w : Character.toUpperCase(w.charAt(0)) + w.substring(1));
        }
        return sb.toString();
    }
}
