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
            "^(method|directions|instructions|preparation|how to make( it)?|steps|to make|let[’']?s cook|cook it|how to cook)\\b\\s*:?\\s*(.*)$",
            Pattern.CASE_INSENSITIVE);

    private static final String TIME =
            "((?:\\d+\\s*(?:h|hr|hrs|hour|hours)\\b\\s*(?:and\\s*)?)?(?:\\d+\\s*(?:m|min|mins|minute|minutes)\\b)?)";
    private static final Pattern PREP = Pattern.compile(
            "\\bprep(?:aration)?(?:\\s*time)?\\s*[:\\-]?\\s*" + TIME, Pattern.CASE_INSENSITIVE);
    private static final Pattern COOK = Pattern.compile(
            "\\bcook(?:ing)?(?:\\s*time)?\\s*[:\\-]?\\s*" + TIME, Pattern.CASE_INSENSITIVE);
    private static final Pattern TOTAL = Pattern.compile(
            "\\b(?:ready in|total(?:\\s*time)?|takes|take you)\\s*[:\\-]?\\s*" + TIME, Pattern.CASE_INSENSITIVE);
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
                    + "suitable for freezing|page \\d+|\\d+|recipe\\s*(no\\.?\\s*)?\\d+|\\(?allergens.*|free|"
                    + ".*\\b(high protein|source of fibre|plant varieties)\\b.*)$", Pattern.CASE_INSENSITIVE);
    /** "2 portions", "4 portions", or "2 portions 4 portions" on one line (recipe box tables). */
    private static final Pattern PORTIONS = Pattern.compile("(\\d+)\\s*portions?", Pattern.CASE_INSENSITIVE);
    private static final Pattern PORTIONS_LINE = Pattern.compile(
            "^(\\(?allergens in bold\\)?\\s*)?(\\d+\\s*portions?\\s*)+$", Pattern.CASE_INSENSITIVE);
    /** One amount in a table cell: "300g", "1 tbsp", "1 handful", "½". */
    private static final String AMOUNT = "(?:\\d+(?:[./]\\d+)?|½|¼|¾)\\s*(?:g|kg|ml|l|tsp|tbsp|handfuls?|tins?|cans?|cloves?|pinch(?:es)?|bunch(?:es)?|x)?";
    private static final Pattern AMOUNT_ONLY = Pattern.compile("^" + AMOUNT + "$", Pattern.CASE_INSENSITIVE);
    private static final Pattern TRAILING_AMOUNT = Pattern.compile("^(.*\\S)\\s+(" + AMOUNT + ")$", Pattern.CASE_INSENSITIVE);
    /** "you'll also need: low-calorie cooking spray, and salt and pepper" */
    private static final Pattern ALSO_NEED = Pattern.compile(
            "^you[’']?ll also need\\s*:?\\s*(.*)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern BULLET_LINE = Pattern.compile("^[•·▪◦*\\-–]\\s*(.*)$");

    public static Recipe parse(String text, Settings settings) {
        return parse(text, settings, "");
    }

    /**
     * {@code titleHint}: the name if the photo reader could tell (the biggest text on the
     * page), so a badge like "recipe 18" isn't taken for it.
     */
    public static Recipe parse(String text, Settings settings, String titleHint) {
        Recipe r = new Recipe();
        List<String> lines = new ArrayList<>();
        List<String> alsoNeed = new ArrayList<>();
        String hint = titleHint == null ? "" : titleHint.trim();
        boolean afterAlso = false;
        for (String l : text.split("\\r?\\n")) {
            String t = l.trim();
            if (t.isEmpty()) continue;
            Matcher also = ALSO_NEED.matcher(t);
            // "you'll also need: spray," and, on the next line, "and salt and pepper" -> ingredients
            boolean more = afterAlso && t.length() < 60 && Character.isLowerCase(t.charAt(0))
                    && !INGREDIENTS_HEADER.matcher(t).matches() && !METHOD_HEADER.matcher(t).matches();
            if (also.matches() || more) {
                for (String item : (more ? t : also.group(1)).split(",")) {
                    String x = item.trim().replaceFirst("(?i)^and\\s+", "");
                    if (!x.isEmpty()) alsoNeed.add(x);
                }
                afterAlso = (more ? t : also.group(1)).trim().endsWith(","); // the list goes on
                continue;
            }
            afterAlso = false;
            if (!hint.isEmpty() && t.equalsIgnoreCase(hint)) continue; // the name, handled below
            lines.add(t);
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
            if (PORTIONS_LINE.matcher(l).matches()) continue; // "2 portions  4 portions": the table's header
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

        // Name: the biggest text if we know it, else the first line before the ingredients
        // that isn't metadata or a badge like "Extra Easy" or "recipe 18".
        int nameLimit = ingStart >= 0 ? ingStart : (methodStart >= 0 ? methodStart : lines.size());
        if (!hint.isEmpty() && hint.matches(".*[A-Za-z]{3,}.*") && !NOISE.matcher(hint).matches()) {
            r.name = tidyTitle(hint);
            nameLimit = 0;
        }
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
        if (ingStart >= 0 && methodStart == ingStart + 1 && ingInline.isEmpty()) {
            // Tabs on web pages: "Ingredients" and "Method" side by side, then both lists.
            // The ingredients are the short lines; the method starts at the first sentence.
            int split = methodStart + 1;
            while (split < lines.size() && !looksLikeStep(lines.get(split))) split++;
            for (int i = methodStart + 1; i < split; i++) if (!used[i]) ingLines.add(lines.get(i));
            methodStart = split - 1;
            methodInline = "";
        } else if (ingStart >= 0) {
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
        ingLines = portionTable(ingLines, r, settings);
        // always amount first, and only the first column: "basmati rice 140g 280g" -> "140g basmati rice"
        for (int i = 0; i < ingLines.size(); i++) ingLines.set(i, amountFirst(ingLines.get(i)));
        String current = null;
        for (String l : ingLines) {
            String c = IngredientParser.cleanLine(l);
            if (c.isEmpty() || NOISE.matcher(c).matches()) continue;
            if (c.endsWith(":")) continue; // "For the sauce:"
            boolean continuation = current != null && Character.isLowerCase(c.charAt(0))
                    && !STARTS_WITH_AMOUNT.matcher(c).find() && !c.matches(".*\\d.*");
            if (continuation) {
                current = current + " " + c;
            } else {
                if (current != null) r.ingredients.add(IngredientParser.parse(current));
                current = c;
            }
        }
        if (current != null) r.ingredients.add(IngredientParser.parse(current));
        for (String x : alsoNeed) r.ingredients.add(IngredientParser.parse(x));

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
        // the method may sit in a tab that isn't open yet: ingredients alone are enough
        if (r.ingredients.size() < 2) return null;
        r.protein = Guesser.protein(r, settings.proteins);
        r.cuisine = Guesser.cuisine(r, settings.cuisines);
        return r;
    }

    /** The steps from a page whose Method tab is open (what follows the "Ingredients" heading). */
    public static List<String> methodFromPageText(String text, Settings settings) {
        String[] all = text.split("\\r?\\n");
        StringBuilder body = new StringBuilder();
        boolean on = false;
        for (String l : all) {
            String t = l.trim();
            if (!on && PAGE_INGREDIENTS.matcher(t).matches()) on = true;
            if (!on) continue;
            if (PAGE_END.matcher(t).matches() && body.length() > 40) break;
            body.append(t).append('\n');
        }
        return parse(body.toString(), settings).method;
    }

    /** A method step rather than an ingredient: numbered, or a proper sentence. */
    static boolean looksLikeStep(String l) {
        String t = l.trim();
        if (STEP_NUMBER.matcher(t).matches() && t.length() > 12) return true;
        if (t.length() >= 60) return true;
        return t.endsWith(".") && t.split("\\s+").length >= 7;
    }

    /**
     * Recipe box cards list amounts in columns: "pork strips | 300g | 600g" under
     * "2 portions | 4 portions". Picks the column for the household size (2 by default),
     * sets "serves", and notes which column was used. Handles a row read as one line, or
     * the photo reader giving the names, then each column's amounts, separately.
     */
    static List<String> portionTable(List<String> lines, Recipe r, Settings settings) {
        List<Integer> portions = new ArrayList<>();
        java.util.Set<Integer> header = new java.util.HashSet<>();
        for (int i = 0; i < lines.size(); i++) {
            String l = lines.get(i).trim();
            if (!PORTIONS_LINE.matcher(l).matches()) continue;
            Matcher m = PORTIONS.matcher(l);
            while (m.find()) portions.add(Integer.parseInt(m.group(1)));
            header.add(i);
        }
        // read in pieces: "(allergens 2 4" then "in bold) portions portions"
        for (int i = 0; i + 1 < lines.size() && portions.size() < 2; i++) {
            List<Integer> found = jumbledHeader(lines.get(i).trim() + " " + lines.get(i + 1).trim());
            if (found.size() >= 2) {
                portions.clear();
                portions.addAll(found);
                header.add(i);
                header.add(i + 1);
            }
        }
        if (portions.size() < 2 && amountColumns(lines) == 2) {
            // a table with two columns of amounts but no header we could read:
            // recipe cards give 2 portions, then 4
            portions.clear();
            portions.add(2);
            portions.add(4);
        }
        if (portions.size() < 2) return lines;
        int col = portions.indexOf(settings.householdSize);
        if (col < 0) col = 0;
        int cols = portions.size();
        r.serves = portions.get(col);
        List<String> others = new ArrayList<>();
        for (int i = 0; i < cols; i++) if (i != col) others.add(String.valueOf(portions.get(i)));
        r.notes = (r.notes.isEmpty() ? "" : r.notes + "\n") + "Amounts are for " + portions.get(col)
                + " portions (the card also gives " + String.join(" and ", others) + ").";

        List<String> out = new ArrayList<>();
        List<String> names = new ArrayList<>(), amounts = new ArrayList<>();
        for (int li = 0; li < lines.size(); li++) {
            if (header.contains(li)) continue;
            String raw = lines.get(li);
            String l = IngredientParser.cleanLine(raw);
            if (l.isEmpty() || PORTIONS_LINE.matcher(l).matches()) continue;
            // a bare "2" is an amount here, not page noise
            if (AMOUNT_ONLY.matcher(l).matches()) { amounts.add(l); continue; }
            if (NOISE.matcher(l).matches()) continue;
            // a whole row on one line: name then one amount per column
            List<String> row = new ArrayList<>();
            String rest = l;
            Matcher t;
            while (row.size() < cols && (t = TRAILING_AMOUNT.matcher(rest)).matches()) {
                row.add(0, t.group(2).trim());
                rest = t.group(1).trim();
            }
            if (row.size() == cols) {
                flush(names, amounts, cols, col, out);
                out.add(row.get(col) + " " + rest);
                continue;
            }
            // the name wrapped onto a second line after the amounts: "ginger & garlic 4 tsp 8 tsp paste"
            Matcher mid = MIDDLE_AMOUNTS.matcher(l);
            if (cols == 2 && mid.matches()) {
                flush(names, amounts, cols, col, out);
                out.add(mid.group(2 + col).trim() + " " + mid.group(1).trim() + " " + mid.group(4).trim());
                continue;
            }
            if (!amounts.isEmpty()) flush(names, amounts, cols, col, out);
            names.add(l);
        }
        flush(names, amounts, cols, col, out);
        return out;
    }

    /** Pairs up names read separately from their amounts (a whole column at a time, or row by row). */
    /**
     * "onions 1 2" -> "1 onions", "basmati rice 140g" -> "140g basmati rice". A line that
     * already starts with an amount is left alone, so the 2-portion column is always used.
     */
    static String amountFirst(String line) {
        String l = line.trim();
        if (STARTS_WITH_AMOUNT.matcher(l).find()) return l;
        Matcher last = TRAILING_AMOUNT.matcher(l);
        if (!last.matches()) return l;
        String rest = last.group(1).trim(), amount = last.group(2).trim();
        Matcher first = TRAILING_AMOUNT.matcher(rest);
        if (first.matches() && first.group(1).matches(".*[A-Za-z].*")) {
            amount = first.group(2).trim(); // two columns: keep the first (2 portions)
            rest = first.group(1).trim();
        }
        if (!rest.matches(".*[A-Za-z]{2,}.*")) return l;
        return amount + " " + rest;
    }

    /** 2 if most ingredient lines are "name amount amount", like a recipe card table; else 0. */
    static int amountColumns(List<String> lines) {
        int rows = 0, all = 0;
        for (String raw : lines) {
            String l = IngredientParser.cleanLine(raw);
            if (l.isEmpty() || NOISE.matcher(l).matches()) continue;
            all++;
            Matcher a = TRAILING_AMOUNT.matcher(l);
            if (a.matches() && TRAILING_AMOUNT.matcher(a.group(1).trim()).matches()
                    && a.group(1).trim().matches(".*[A-Za-z].*") || MIDDLE_AMOUNTS.matcher(l).matches()) rows++;
        }
        return rows >= 3 && rows * 2 >= all ? 2 : 0;
    }

    /** "name 4 tsp 8 tsp rest of name" (two columns of amounts in the middle). */
    private static final Pattern MIDDLE_AMOUNTS = Pattern.compile(
            "^(.*?[A-Za-z)].*?)\\s+(" + AMOUNT + ")\\s+(" + AMOUNT + ")\\s+([a-z][^0-9]*)$", Pattern.CASE_INSENSITIVE);

    /**
     * A portions header the photo reader split up, e.g. "(allergens 2 4 in bold) portions
     * portions": as many small numbers as there are "portions", and nothing else.
     */
    static List<Integer> jumbledHeader(String text) {
        List<Integer> out = new ArrayList<>();
        String t = text.toLowerCase(java.util.Locale.ROOT);
        int words = 0;
        Matcher w = Pattern.compile("\\bportions?\\b").matcher(t);
        while (w.find()) words++;
        if (words < 2) return out;
        String rest = t.replaceAll("\\bportions?\\b", " ").replaceAll("\\(?allergens|in bold\\)?|[()]", " ");
        for (String part : rest.trim().split("\\s+")) {
            if (part.isEmpty()) continue;
            if (!part.matches("\\d{1,2}")) return new ArrayList<>(); // something else: not the header
            out.add(Integer.parseInt(part));
        }
        return out.size() == words ? out : new ArrayList<>();
    }

    private static void flush(List<String> names, List<String> amounts, int cols, int col, List<String> out) {
        if (names.isEmpty()) {
            amounts.clear();
            return;
        }
        int n = names.size();
        for (int i = 0; i < n; i++) {
            String amount = "";
            if (amounts.size() == n * cols) amount = amounts.get(col * n + i);      // column by column
            else if (amounts.size() == n) amount = amounts.get(i);                // only one column read
            out.add(amount.isEmpty() ? names.get(i) : amount + " " + names.get(i));
        }
        names.clear();
        amounts.clear();
    }

    static List<String> steps(List<String> lines) {
        // Bulleted method (recipe cards): each bullet is a step; short lines without a full
        // stop just before a bullet are sub-headings ("Prep time!") and are left out.
        boolean bullets = false;
        for (String l : lines) if (BULLET_LINE.matcher(l.trim()).matches() && l.trim().length() > 3) { bullets = true; break; }
        if (bullets) {
            List<String> out = new ArrayList<>();
            StringBuilder cur = null;
            for (int i = 0; i < lines.size(); i++) {
                String l = lines.get(i).trim();
                if (l.isEmpty() || NOISE.matcher(l).matches()) continue;
                Matcher b = BULLET_LINE.matcher(l);
                if (b.matches()) {
                    if (cur != null) out.add(cur.toString().trim());
                    cur = new StringBuilder(b.group(1).trim());
                    continue;
                }
                boolean nextIsBullet = i + 1 < lines.size() && BULLET_LINE.matcher(lines.get(i + 1).trim()).matches();
                boolean heading = l.length() < 45 && !l.endsWith(".") && (nextIsBullet || cur == null
                        || Character.isUpperCase(l.charAt(0)) && endsSentence(cur));
                if (heading) continue;
                if (cur == null) cur = new StringBuilder(l);
                else {
                    if (cur.length() > 0 && cur.charAt(cur.length() - 1) == '-') cur.setLength(cur.length() - 1);
                    else cur.append(' ');
                    cur.append(l);
                }
            }
            if (cur != null && cur.length() > 0) out.add(cur.toString().trim());
            return out;
        }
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
        // ALL CAPS, all lower case (handwriting fonts on recipe cards) or misread capitals
        // in the middle of a word ("SMokin' spanish") get Title Case
        boolean oddCaps = s.matches(".*\\b\\p{L}\\p{Lu}\\p{Ll}.*") || s.matches(".*\\b\\p{Ll}+\\b.*") && !s.equals(s.toLowerCase(Locale.ROOT))
                && s.matches(".*\\p{Lu}{2}.*");
        if (!oddCaps && !s.equals(s.toUpperCase(Locale.ROOT)) && !s.equals(s.toLowerCase(Locale.ROOT))) return s;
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
