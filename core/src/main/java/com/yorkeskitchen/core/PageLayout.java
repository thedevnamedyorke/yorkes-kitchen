package com.yorkeskitchen.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Puts the lines read from a recipe photo in the order a person would read them.
 *
 * The photo reader gives back lines of text with a box saying where each one was.
 * Recipe cards are often in two columns: an ingredients table on the left (name,
 * 2-portion amount, 4-portion amount) and the method on the right. Read top to
 * bottom, those columns get mixed together, so this class:
 *  1. finds the "ingredients" and "method" (or "let's cook") headings;
 *  2. if the method heading is to the right, splits the page at that point;
 *  3. rebuilds each table row ("pork strips  300g  600g") from its cells;
 *  4. reads the method column on its own, top to bottom.
 * The photo can be a little tilted, so nothing depends on lines being exactly level.
 */
public final class PageLayout {
    private PageLayout() {}

    /** One line of text and where it was in the photo (pixels, top-left is 0,0). */
    public static final class Piece {
        public final String text;
        public final int left, top, right, bottom;

        public Piece(String text, int left, int top, int right, int bottom) {
            this.text = text;
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
        }

        int height() { return Math.max(1, bottom - top); }
        int width() { return Math.max(1, right - left); }
        int centerY() { return (top + bottom) / 2; }
        int centerX() { return (left + right) / 2; }
    }

    private static final Pattern INGREDIENTS = Pattern.compile("(?i)ingredients?\\s*:?");
    private static final Pattern METHOD = Pattern.compile(
            "(?i)(method|directions|instructions|let[’']?s cook|cook it|how to (make|cook)( it)?)\\s*:?");
    /** The line of badges at the bottom of a card. */
    private static final Pattern FOOTER = Pattern.compile(
            "(?i).*\\b(high protein|source of fibre|plant varieties)\\b.*|free");

    /** The text in reading order, one line per row. */
    public static String order(List<Piece> pieces) {
        if (pieces.isEmpty()) return "";
        Piece ing = null, met = null;
        for (Piece p : pieces) {
            String t = p.text.trim();
            if (ing == null && INGREDIENTS.matcher(t).matches()) ing = p;
            if (met == null && METHOD.matcher(t).matches()) met = p;
        }
        int width = 0;
        for (Piece p : pieces) width = Math.max(width, p.right);
        if (ing != null && met != null && met.left > ing.right && met.left - ing.left > width * 0.2) {
            return twoColumns(pieces, ing, met, width);
        }
        return simple(pieces, width);
    }

    /** Ingredients on the left, method on the right. */
    private static String twoColumns(List<Piece> pieces, Piece ing, Piece met, int width) {
        int split = met.left - width / 40;
        int headingsTop = Math.min(ing.top, met.top) - Math.min(ing.height(), met.height()) / 2;

        // the badges along the bottom are not part of either column
        int footerTop = Integer.MAX_VALUE;
        for (Piece p : pieces) {
            if (p.top > Math.max(ing.bottom, met.bottom) && FOOTER.matcher(p.text.trim()).matches()) {
                footerTop = Math.min(footerTop, p.top - p.height() / 2);
            }
        }

        List<Piece> head = new ArrayList<>(), left = new ArrayList<>(), right = new ArrayList<>();
        for (Piece p : pieces) {
            if (p == ing || p == met) continue;
            if (p.centerY() < headingsTop) head.add(p);
            else if (p.centerY() >= footerTop) continue;
            else if (p.left >= split) right.add(p);
            else left.add(p);
        }

        StringBuilder sb = new StringBuilder();
        for (String row : rows(head)) sb.append(row).append('\n');
        sb.append("Ingredients\n");
        for (String row : table(left)) sb.append(row).append('\n');
        sb.append("Method\n");
        for (String row : rows(right)) sb.append(row).append('\n');
        return sb.toString();
    }

    /**
     * Rebuilds table rows. The names are the pieces furthest left; every other piece (an
     * amount) belongs to the name whose middle is nearest its own. A name that wraps onto
     * a second line ("oyster sauce" / "(soya, wheat)") is joined back into one.
     */
    static List<String> table(List<Piece> cells) {
        List<String> out = new ArrayList<>();
        if (cells.isEmpty()) return out;
        int colLeft = Integer.MAX_VALUE, colRight = 0;
        for (Piece p : cells) {
            colLeft = Math.min(colLeft, p.left);
            colRight = Math.max(colRight, p.right);
        }
        int nameLimit = colLeft + (colRight - colLeft) * 3 / 10;

        List<Piece> names = new ArrayList<>(), amounts = new ArrayList<>();
        for (Piece p : cells) (p.left < nameLimit ? names : amounts).add(p);
        names.sort(Comparator.comparingInt(p -> p.top));

        // a name: one or more name pieces (same row, or wrapped onto the next line)
        List<List<Piece>> groups = new ArrayList<>();
        for (Piece p : names) {
            List<Piece> last = groups.isEmpty() ? null : groups.get(groups.size() - 1);
            if (last != null) {
                Piece prev = last.get(last.size() - 1);
                int h = Math.min(prev.height(), p.height());
                boolean sameRow = Math.abs(prev.centerY() - p.centerY()) < h / 2;
                boolean wrapped = p.top - prev.bottom < h * 3 / 10;
                if (sameRow || wrapped) {
                    last.add(p);
                    continue;
                }
            }
            List<Piece> g = new ArrayList<>();
            g.add(p);
            groups.add(g);
        }
        if (groups.isEmpty()) return rows(cells);

        List<List<Piece>> rowAmounts = new ArrayList<>();
        for (int i = 0; i < groups.size(); i++) rowAmounts.add(new ArrayList<>());
        for (Piece a : amounts) {
            int best = 0;
            long bestDist = Long.MAX_VALUE;
            for (int i = 0; i < groups.size(); i++) {
                long d = Math.abs(a.centerY() - middle(groups.get(i)));
                if (d < bestDist) { bestDist = d; best = i; }
            }
            rowAmounts.get(best).add(a);
        }

        for (int i = 0; i < groups.size(); i++) {
            StringBuilder row = new StringBuilder(inOrder(groups.get(i)));
            for (List<Piece> column : columns(rowAmounts.get(i))) {
                row.append("  ").append(inOrder(column));
            }
            out.add(row.toString().trim());
        }
        return out;
    }

    /** Pieces whose left-to-right spans overlap form one column (e.g. "1" over "handful"). */
    private static List<List<Piece>> columns(List<Piece> pieces) {
        List<Piece> sorted = new ArrayList<>(pieces);
        sorted.sort(Comparator.comparingInt(p -> p.left));
        List<List<Piece>> cols = new ArrayList<>();
        List<int[]> spans = new ArrayList<>();
        for (Piece p : sorted) {
            boolean placed = false;
            for (int i = 0; i < cols.size(); i++) {
                int[] s = spans.get(i);
                int overlap = Math.min(s[1], p.right) - Math.max(s[0], p.left);
                if (overlap > Math.min(s[1] - s[0], p.width()) / 3) {
                    cols.get(i).add(p);
                    s[0] = Math.min(s[0], p.left);
                    s[1] = Math.max(s[1], p.right);
                    placed = true;
                    break;
                }
            }
            if (!placed) {
                List<Piece> c = new ArrayList<>();
                c.add(p);
                cols.add(c);
                spans.add(new int[]{p.left, p.right});
            }
        }
        return cols;
    }

    /** Top to bottom, and left to right on the same line. */
    private static String inOrder(List<Piece> pieces) {
        StringBuilder sb = new StringBuilder();
        for (String r : rows(pieces)) sb.append(sb.length() == 0 ? "" : " ").append(r.replace("  ", " "));
        return sb.toString();
    }

    private static int middle(List<Piece> group) {
        int top = Integer.MAX_VALUE, bottom = 0;
        for (Piece p : group) {
            top = Math.min(top, p.top);
            bottom = Math.max(bottom, p.bottom);
        }
        return (top + bottom) / 2;
    }

    /** Lines top to bottom; pieces side by side on one line are joined left to right. */
    static List<String> rows(List<Piece> pieces) {
        List<Piece> sorted = new ArrayList<>(pieces);
        sorted.sort(Comparator.comparingInt(p -> p.top));
        List<List<Piece>> lines = new ArrayList<>();
        for (Piece p : sorted) {
            List<Piece> match = null;
            for (List<Piece> line : lines) {
                Piece first = line.get(0);
                int h = Math.min(first.height(), p.height());
                if (Math.abs(first.centerY() - p.centerY()) < h / 2) { match = line; break; }
            }
            if (match == null) {
                match = new ArrayList<>();
                lines.add(match);
            }
            match.add(p);
        }
        List<String> out = new ArrayList<>();
        for (List<Piece> line : lines) {
            line.sort(Comparator.comparingInt(p -> p.left));
            StringBuilder sb = new StringBuilder();
            for (Piece p : line) sb.append(sb.length() == 0 ? "" : "  ").append(p.text.trim());
            out.add(sb.toString());
        }
        return out;
    }

    /** No headings side by side: everything above "Ingredients" first, then top to bottom. */
    private static String simple(List<Piece> pieces, int width) {
        int ingredientsTop = Integer.MAX_VALUE;
        for (Piece p : pieces) {
            if (INGREDIENTS.matcher(p.text.trim()).matches()) ingredientsTop = Math.min(ingredientsTop, p.top);
        }
        List<Piece> head = new ArrayList<>(), left = new ArrayList<>(), right = new ArrayList<>();
        for (Piece p : pieces) {
            if (p.bottom <= ingredientsTop) head.add(p);
            else if (p.width() <= width * 0.6 && p.centerX() >= width / 2) right.add(p);
            else left.add(p);
        }
        StringBuilder sb = new StringBuilder();
        for (String r : rows(head)) sb.append(r).append('\n');
        if (left.size() >= 3 && right.size() >= 3) {
            for (String r : rows(left)) sb.append(r).append('\n');
            for (String r : rows(right)) sb.append(r).append('\n');
        } else {
            left.addAll(right);
            for (String r : rows(left)) sb.append(r).append('\n');
        }
        return sb.toString();
    }

    /** The line in the biggest letters, if it clearly stands out; "" otherwise. */
    public static String biggest(List<Piece> pieces) {
        List<Integer> heights = new ArrayList<>();
        Piece best = null;
        for (Piece p : pieces) {
            heights.add(p.height());
            String t = p.text.trim();
            if (!t.matches(".*[A-Za-z]{3,}.*") || t.matches("(?i)recipe\\s*\\d+.*") || t.contains(":")) continue;
            if (INGREDIENTS.matcher(t).matches() || METHOD.matcher(t).matches()) continue;
            if (best == null || p.height() > best.height()) best = p;
        }
        if (best == null) return "";
        java.util.Collections.sort(heights);
        int median = heights.get(heights.size() / 2);
        if (best.height() < median * 1.4) return "";
        // a title over two lines: the other line is just as big, right above or below
        List<Piece> title = new ArrayList<>();
        title.add(best);
        for (Piece p : pieces) {
            if (p == best || p.height() < best.height() * 3 / 4) continue;
            boolean overlaps = Math.min(p.right, best.right) - Math.max(p.left, best.left) > 0;
            boolean below = p.top >= best.bottom - best.height() / 3 && p.top - best.bottom < best.height();
            boolean above = best.top >= p.bottom - best.height() / 3 && best.top - p.bottom < best.height();
            if (overlaps && (below || above)) title.add(p);
        }
        title.sort(Comparator.comparingInt(p -> p.top));
        StringBuilder sb = new StringBuilder();
        for (Piece p : title) sb.append(sb.length() == 0 ? "" : " ").append(p.text.trim());
        return sb.toString();
    }
}
