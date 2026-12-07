package com.yorkeskitchen.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Draws a recipe as an illustration: the dish seen from above, on a plate or in a bowl,
 * on a table, with colours from its ingredients. It's a list of simple shapes so the app
 * can paint it (RecipeArt) and tests can turn it into an SVG to look at.
 *
 * Units: the dish sits in a 100 x 100 square. Table decorations go wider (x from -160
 * to 260) so wide cards are filled too.
 */
public final class DishArt {
    private DishArt() {}

    public static final class Shape {
        public static final int CIRCLE = 0, ELLIPSE = 1, RECT = 2, PATH = 3;
        public int kind;
        public float x, y, w, h, corner, rotation;
        public int color;
        public float alpha = 1f;
        /** 0 = filled, otherwise a line this wide. */
        public float stroke;
        /** SVG path data for PATH shapes. */
        public String path = "";
    }

    public static final class Art {
        public int backgroundTop, backgroundBottom;
        public List<Shape> decor = new ArrayList<>();
        public List<Shape> dish = new ArrayList<>();
    }

    // ---------- the drawing kit ----------

    private static final class Kit {
        final List<Shape> out;
        final Random rnd;

        Kit(List<Shape> out, Random rnd) {
            this.out = out;
            this.rnd = rnd;
        }

        Shape circle(float x, float y, float r, int color) {
            Shape s = new Shape();
            s.kind = Shape.CIRCLE; s.x = x; s.y = y; s.w = r; s.color = color;
            out.add(s);
            return s;
        }

        Shape ellipse(float x, float y, float rx, float ry, float rot, int color) {
            Shape s = new Shape();
            s.kind = Shape.ELLIPSE; s.x = x; s.y = y; s.w = rx; s.h = ry; s.rotation = rot; s.color = color;
            out.add(s);
            return s;
        }

        Shape rect(float x, float y, float w, float h, float corner, float rot, int color) {
            Shape s = new Shape();
            s.kind = Shape.RECT; s.x = x; s.y = y; s.w = w; s.h = h; s.corner = corner; s.rotation = rot;
            s.color = color;
            out.add(s);
            return s;
        }

        Shape path(String d, int color) {
            Shape s = new Shape();
            s.kind = Shape.PATH; s.path = d; s.color = color;
            out.add(s);
            return s;
        }

        Shape line(String d, int color, float width) {
            Shape s = path(d, color);
            s.stroke = width;
            return s;
        }

        float f(float lo, float hi) { return lo + rnd.nextFloat() * (hi - lo); }

        /** A random point inside a circle. */
        float[] in(float cx, float cy, float r) {
            double a = rnd.nextDouble() * Math.PI * 2, d = Math.sqrt(rnd.nextDouble()) * r;
            return new float[]{(float) (cx + Math.cos(a) * d), (float) (cy + Math.sin(a) * d)};
        }

        Shape leaf(float x, float y, float size, float rot, int color) {
            Shape s = ellipse(x, y, size, size * 0.45f, rot, color);
            line(String.format(Locale.ROOT, "M%.1f %.1f L%.1f %.1f",
                    x - (float) Math.cos(Math.toRadians(rot)) * size * 0.8f,
                    y - (float) Math.sin(Math.toRadians(rot)) * size * 0.8f,
                    x + (float) Math.cos(Math.toRadians(rot)) * size * 0.8f,
                    y + (float) Math.sin(Math.toRadians(rot)) * size * 0.8f), shade(color, -0.25f), 0.35f).alpha = 0.6f;
            return s;
        }

        void herbs(float cx, float cy, float r, int n) {
            for (int i = 0; i < n; i++) {
                float[] p = in(cx, cy, r);
                leaf(p[0], p[1], f(1.3f, 2.2f), f(0, 360), pick(0x3E8E3E, 0x55A84A, 0x2F7A3A));
            }
        }

        int pick(int... colors) { return colors[rnd.nextInt(colors.length)]; }
    }

    // ---------- colours ----------

    static int shade(int rgb, float amount) {
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        if (amount > 0) {
            r += (int) ((255 - r) * amount); g += (int) ((255 - g) * amount); b += (int) ((255 - b) * amount);
        } else {
            r = (int) (r * (1 + amount)); g = (int) (g * (1 + amount)); b = (int) (b * (1 + amount));
        }
        return (r << 16) | (g << 8) | b;
    }

    private static final int PLATE = 0xFBF8F3, RIM = 0xE9E2D6, GOLD = 0xE6B35C, RICE = 0xFBF5E6;

    private static int proteinColor(String p, String text) {
        if (text.contains("salmon")) return 0xF39A76;
        if (text.contains("prawn") || text.contains("shrimp")) return 0xF7A27A;
        switch (p) {
            case "beef": case "lamb": return 0x7A3A22;
            case "pork": return 0xE8B596;
            case "fish": return 0xF4EEE3;
            case "seafood": return 0xF7A27A;
            case "vegetarian": case "vegan": return text.contains("paneer") || text.contains("halloumi") ? 0xFFF1D2 : 0xE2B04A;
            default: return 0xF0C98F; // chicken, turkey
        }
    }

    private static int sauceColor(String kind, String text) {
        if (text.contains("coconut") || text.contains("korma")) return 0xF0C27A;
        if (text.contains("green curry") || text.contains("spinach") || text.contains("saag") || text.contains("pesto")) return 0x6E9A3C;
        if (text.contains("tomato") || text.contains("passata") || text.contains("chilli") || text.contains("arrabbiata")) {
            return kind.equals("curry") ? 0xC2502A : 0xB8322A;
        }
        if (text.contains("mushroom")) return 0xB08A64;
        if (text.contains("butternut") || text.contains("squash") || text.contains("carrot") || text.contains("sweet potato")) return 0xE88A2E;
        if (text.contains("pea") && kind.equals("soup")) return 0x7FB548;
        if (text.contains("cheese") || text.contains("carbonara")) return 0xF3DFA2;
        if (kind.equals("curry")) return 0xD9792B;
        if (kind.equals("stew")) return 0x8A3A22;
        return 0xC8642E;
    }

    /** Veg from the ingredients, as colours to scatter: tomato red, pepper colours, greens... */
    private static List<Integer> vegColors(String text) {
        List<Integer> v = new ArrayList<>();
        if (text.contains("red pepper") || text.contains("peppers")) v.add(0xD6362B);
        if (text.contains("yellow pepper")) v.add(0xF2C230);
        if (text.contains("green pepper")) v.add(0x4E9A3A);
        if (text.contains("tomato")) v.add(0xD9402F);
        if (text.contains("pea")) v.add(0x7CB342);
        if (text.contains("spinach") || text.contains("kale")) v.add(0x2E6B2E);
        if (text.contains("broccoli")) v.add(0x3D7A33);
        if (text.contains("carrot")) v.add(0xEF8A2B);
        if (text.contains("sweetcorn")) v.add(0xF5CF3B);
        if (text.contains("mushroom")) v.add(0xBFA184);
        if (text.contains("courgette")) v.add(0x5E8F3E);
        if (text.contains("onion")) v.add(0xE9D4E8);
        if (v.isEmpty()) { v.add(0x5E9E3E); v.add(0xD6402F); }
        return v;
    }

    // ---------- which picture ----------

    static String kind(Recipe r) {
        String n = r.name.toLowerCase(Locale.ROOT);
        String[][] kinds = {
                {"pizza", "pizza"}, {"burger", "burger"}, {"taco", "taco"}, {"fajita", "taco"}, {"burrito", "taco"},
                {"wrap", "taco"}, {"enchilada", "taco"}, {"quesadilla", "taco"},
                {"soup", "soup"}, {"broth", "soup"}, {"chowder", "soup"},
                {"salad", "salad"},
                {"noodle", "stirfry"}, {"stir fry", "stirfry"}, {"stir-fry", "stirfry"}, {"chow mein", "stirfry"},
                {"ramen", "stirfry"}, {"pad thai", "stirfry"},
                {"pasta", "pasta"}, {"spaghetti", "pasta"}, {"bolognese", "pasta"}, {"carbonara", "pasta"},
                {"penne", "pasta"}, {"tagliatelle", "pasta"}, {"linguine", "pasta"}, {"lasagne", "pie"},
                {"lasagna", "pie"}, {"mac", "pasta"},
                {"pie", "pie"}, {"bake", "pie"}, {"quiche", "pie"}, {"gratin", "pie"},
                {"biryani", "rice"}, {"risotto", "rice"}, {"paella", "rice"}, {"fried rice", "rice"}, {"pilaf", "rice"},
                {"curry", "curry"}, {"tikka", "curry"}, {"masala", "curry"}, {"korma", "curry"}, {"dhal", "curry"},
                {"dal", "curry"}, {"jalfrezi", "curry"}, {"bhuna", "curry"}, {"madras", "curry"}, {"katsu", "curry"},
                {"chilli", "stew"}, {"chili", "stew"}, {"stew", "stew"}, {"casserole", "stew"}, {"hotpot", "stew"},
                {"goulash", "stew"}, {"tagine", "stew"},
                {"omelette", "breakfast"}, {"frittata", "breakfast"}, {"breakfast", "breakfast"}, {"egg", "breakfast"},
                {"shakshuka", "breakfast"},
                {"cake", "dessert"}, {"cheesecake", "dessert"}, {"trifle", "dessert"}, {"pudding", "dessert"},
        };
        for (String[] k : kinds) if (n.matches("(?s).*\\b" + k[0] + ".*")) return k[1];
        return "plate";
    }

    public static Art compose(Recipe r) {
        StringBuilder sb = new StringBuilder(r.name.toLowerCase(Locale.ROOT)).append(' ');
        for (Ingredient i : r.ingredients) sb.append(i.text.toLowerCase(Locale.ROOT)).append(' ');
        String text = sb.toString();
        String protein = r.protein.toLowerCase(Locale.ROOT);
        if (protein.isEmpty()) {
            for (String p : new String[]{"chicken", "beef", "pork", "lamb", "turkey", "salmon", "prawn", "fish"}) {
                if (text.contains(p)) { protein = p.equals("salmon") || p.equals("prawn") ? "fish" : p; break; }
            }
        }
        Random rnd = new Random(r.id.hashCode() * 31L + r.name.hashCode());
        Art art = new Art();
        int[] palette = RecipeLook.palette(r);
        art.backgroundTop = shade(palette[0], 0.35f);
        art.backgroundBottom = shade(palette[1], 0.1f);

        Kit decor = new Kit(art.decor, new Random(rnd.nextLong()));
        table(decor, text);

        Kit k = new Kit(art.dish, rnd);
        String kind = kind(r);
        switch (kind) {
            case "curry": bowl(k); curry(k, protein, text); break;
            case "soup": bowl(k); soup(k, text); break;
            case "stew": bowl(k); stew(k, protein, text); break;
            case "stirfry": bowl(k); stirFry(k, protein, text); break;
            case "pasta": plate(k); pasta(k, protein, text); break;
            case "salad": plate(k); salad(k, protein, text); break;
            case "rice": plate(k); rice(k, protein, text); break;
            case "pie": plate(k); pie(k, text); break;
            case "pizza": board(k); pizza(k, text); break;
            case "burger": plate(k); burger(k); break;
            case "taco": plate(k); tacos(k, protein, text); break;
            case "breakfast": plate(k); breakfast(k, text); break;
            case "dessert": plate(k); dessert(k, text); break;
            default: plate(k); mainPlate(k, protein, text); break;
        }
        return art;
    }

    // ---------- table, plates and bowls ----------

    private static void table(Kit k, String text) {
        // a linen napkin and scattered herbs / peppercorns across the width
        for (int i = 0; i < 14; i++) {
            float x = k.f(-160, 260), y = k.f(-10, 110);
            if (x > -5 && x < 105) continue; // keep the dish area clear
            if (k.rnd.nextBoolean()) k.leaf(x, y, k.f(2, 3.4f), k.f(0, 360), k.pick(0x3E8E3E, 0x5FA84A)).alpha = 0.85f;
            else k.circle(x, y, k.f(0.9f, 1.5f), 0x3B2A20).alpha = 0.7f;
        }
        Shape fork = k.rect(-14, 50, 3.2f, 62, 1.6f, 0, 0xFFFFFF);
        fork.alpha = 0.55f;
        for (int t = -1; t <= 1; t++) k.rect(-14 + t * 1.6f, 19, 0.9f, 10, 0.45f, 0, 0xFFFFFF).alpha = 0.55f;
        Shape knife = k.path("M112 22 Q118 30 117 52 L117 82 L113 82 L113 52 Z", 0xFFFFFF);
        knife.alpha = 0.55f;
        if (text.contains("lemon") || text.contains("lime")) {
            k.circle(128, 78, 7, text.contains("lime") ? 0x8BC34A : 0xF6D547).alpha = 0.95f;
            k.circle(128, 78, 5.6f, text.contains("lime") ? 0xC5E1A5 : 0xFFF3B0);
        }
    }

    private static void shadow(Kit k, float r) {
        k.circle(51.5f, 53.5f, r, 0x000000).alpha = 0.16f;
    }

    private static void plate(Kit k) {
        shadow(k, 43);
        k.circle(50, 50, 43, PLATE);
        k.circle(50, 50, 34, RIM).stroke = 0.9f;
        k.circle(50, 50, 33.5f, 0xFFFFFF).alpha = 0.35f;
    }

    private static void bowl(Kit k) {
        shadow(k, 42);
        k.circle(50, 50, 42, 0xF3EEE5);
        k.circle(50, 50, 42, 0xD8CFC0).stroke = 1.2f;
        k.circle(50, 51, 34, 0xE7DFD2);
    }

    private static void board(Kit k) {
        shadow(k, 44);
        k.circle(50, 50, 44, 0xC9935B);
        k.circle(50, 50, 44, 0xA87442).stroke = 1.2f;
    }

    // ---------- dishes ----------

    private static void chunks(Kit k, float cx, float cy, float r, int n, int color, boolean round) {
        for (int i = 0; i < n; i++) {
            float[] p = k.in(cx, cy, r);
            int c = shade(color, k.f(-0.12f, 0.12f));
            if (round) k.circle(p[0], p[1], k.f(3.2f, 4.4f), c);
            else k.rect(p[0], p[1], k.f(6.5f, 9.5f), k.f(5, 7), 2.2f, k.f(0, 180), c);
            k.circle(p[0] - 0.8f, p[1] - 0.8f, 1.1f, 0xFFFFFF).alpha = 0.25f;
        }
    }

    private static void swirl(Kit k, float cx, float cy, int color) {
        k.line(String.format(Locale.ROOT,
                "M%.1f %.1f C%.1f %.1f %.1f %.1f %.1f %.1f S%.1f %.1f %.1f %.1f",
                cx - 9, cy + 2, cx - 6, cy - 7, cx + 4, cy - 7, cx + 6, cy, cx + 2, cy + 8, cx - 4, cy + 4),
                color, 2.2f).alpha = 0.85f;
    }

    private static void curry(Kit k, String protein, String text) {
        int sauce = sauceColor("curry", text);
        k.circle(50, 51, 30, sauce);
        k.circle(46, 47, 22, shade(sauce, 0.12f)).alpha = 0.5f;
        chunks(k, 50, 51, 21, 9, proteinColor(protein, text), !protein.equals("chicken"));
        if (text.contains("yogurt") || text.contains("cream") || text.contains("korma")) swirl(k, 52, 50, 0xFFF8EC);
        k.herbs(50, 51, 22, 9);
        if (text.contains("chilli")) for (int i = 0; i < 4; i++) {
            float[] p = k.in(50, 51, 18);
            k.circle(p[0], p[1], 1.1f, 0xC62828);
        }
    }

    private static void soup(Kit k, String text) {
        int c = sauceColor("soup", text);
        k.circle(50, 51, 31, c);
        k.circle(45, 46, 20, shade(c, 0.18f)).alpha = 0.45f;
        swirl(k, 50, 50, 0xFFF8EC);
        for (int i = 0; i < 6; i++) {
            float[] p = k.in(50, 51, 20);
            k.rect(p[0], p[1], 4, 4, 0.8f, k.f(0, 90), 0xE2B868);
        }
        k.herbs(50, 51, 18, 6);
    }

    private static void stew(Kit k, String protein, String text) {
        int c = sauceColor("stew", text);
        k.circle(50, 51, 31, c);
        chunks(k, 50, 51, 22, 8, proteinColor(protein.isEmpty() ? "beef" : protein, text), false);
        if (text.contains("bean")) for (int i = 0; i < 10; i++) {
            float[] p = k.in(50, 51, 23);
            k.ellipse(p[0], p[1], 2.2f, 1.4f, k.f(0, 180), 0x6D2418);
        }
        if (text.contains("carrot")) for (int i = 0; i < 5; i++) {
            float[] p = k.in(50, 51, 22);
            k.circle(p[0], p[1], 2.4f, 0xEF8A2B);
        }
        if (text.contains("sour cream") || text.contains("yogurt") || text.contains("chilli")) {
            k.ellipse(56, 44, 6, 4.5f, 20, 0xFFF8EC);
        }
        k.herbs(50, 51, 20, 7);
    }

    private static void noodles(Kit k, float cx, float cy, float r, int color, int n) {
        for (int i = 0; i < n; i++) {
            float[] a = k.in(cx, cy, r), b = k.in(cx, cy, r), c = k.in(cx, cy, r);
            k.line(String.format(Locale.ROOT, "M%.1f %.1f Q%.1f %.1f %.1f %.1f", a[0], a[1], b[0], b[1], c[0], c[1]),
                    shade(color, k.f(-0.08f, 0.1f)), 1.6f);
        }
    }

    private static void stirFry(Kit k, String protein, String text) {
        k.circle(50, 51, 31, 0x8A5A2B).alpha = 0.35f;
        noodles(k, 50, 51, 26, 0xEBC27A, 46);
        List<Integer> veg = vegColors(text);
        for (int i = 0; i < 10; i++) {
            float[] p = k.in(50, 51, 22);
            k.rect(p[0], p[1], 7, 2.2f, 1.1f, k.f(0, 180), veg.get(i % veg.size()));
        }
        chunks(k, 50, 51, 18, 6, proteinColor(protein, text), false);
        for (int i = 0; i < 14; i++) {
            float[] p = k.in(50, 51, 24);
            k.ellipse(p[0], p[1], 0.7f, 0.45f, k.f(0, 180), 0xFFF6DD);
        }
        k.rect(70, 22, 2.2f, 56, 1.1f, 38, 0x3B2A20);
        k.rect(75, 25, 2.2f, 56, 1.1f, 42, 0x3B2A20);
        k.herbs(50, 51, 16, 4);
    }

    private static void pasta(Kit k, String protein, String text) {
        noodles(k, 50, 50, 25, 0xF2C66F, 60);
        boolean red = text.contains("tomato") || text.contains("bolognese") || text.contains("passata")
                || text.contains("arrabbiata") || text.contains("mince");
        boolean green = text.contains("pesto");
        if (red || green) {
            int sauce = green ? 0x5E8F2E : 0xB8322A;
            k.circle(50, 49, 13, sauce);
            k.circle(47, 46, 8, shade(sauce, 0.15f)).alpha = 0.5f;
            if (text.contains("mince") || text.contains("bolognese") || protein.equals("beef")) {
                for (int i = 0; i < 16; i++) {
                    float[] p = k.in(50, 49, 12);
                    k.circle(p[0], p[1], k.f(0.9f, 1.6f), 0x6B2E17);
                }
            } else if (!protein.isEmpty() && !protein.equals("vegetarian") && !protein.equals("vegan")) {
                chunks(k, 50, 49, 10, 4, proteinColor(protein, text), true);
            }
        } else {
            k.circle(50, 50, 20, 0xFFF4D6).alpha = 0.55f;
            if (text.contains("bacon") || text.contains("ham")) for (int i = 0; i < 8; i++) {
                float[] p = k.in(50, 50, 18);
                k.rect(p[0], p[1], 4, 2.4f, 0.8f, k.f(0, 180), 0xC96A5A);
            }
        }
        for (int i = 0; i < 18; i++) {
            float[] p = k.in(50, 49, 16);
            k.rect(p[0], p[1], 1.3f, 0.7f, 0.2f, k.f(0, 180), 0xFFFBEA);
        }
        k.leaf(60, 40, 3.2f, 30, 0x3E8E3E);
        k.leaf(63, 43, 2.6f, 110, 0x55A84A);
    }

    private static void salad(Kit k, String protein, String text) {
        for (int i = 0; i < 26; i++) {
            float[] p = k.in(50, 50, 27);
            k.ellipse(p[0], p[1], k.f(4, 7), k.f(2.4f, 3.6f), k.f(0, 180), k.pick(0x6DAF4A, 0x4E9A3A, 0x8BC34A, 0x9CCC65));
        }
        for (int i = 0; i < 5; i++) {
            float[] p = k.in(50, 50, 22);
            k.circle(p[0], p[1], 3.2f, 0xD9402F);
            k.circle(p[0], p[1], 1.9f, 0xF08A73);
        }
        for (int i = 0; i < 4; i++) {
            float[] p = k.in(50, 50, 22);
            k.circle(p[0], p[1], 3.3f, 0xB8D99A);
            k.circle(p[0], p[1], 2.4f, 0xEAF5DC);
        }
        if (text.contains("feta") || text.contains("cheese") || text.contains("halloumi")) {
            for (int i = 0; i < 5; i++) {
                float[] p = k.in(50, 50, 20);
                k.rect(p[0], p[1], 3.4f, 3.4f, 0.6f, k.f(0, 90), 0xFFFDF5);
            }
        }
        if (!protein.isEmpty() && !protein.equals("vegetarian") && !protein.equals("vegan")) {
            int c = proteinColor(protein, text);
            for (int i = 0; i < 4; i++) k.rect(42 + i * 5.5f, 47, 4.2f, 15, 2, 12, shade(c, i % 2 == 0 ? 0 : -0.08f));
        }
    }

    private static void rice(Kit k, String protein, String text) {
        int c = text.contains("paella") || text.contains("biryani") || text.contains("turmeric") ? 0xF2C14E
                : text.contains("tomato") ? 0xE08A5A : RICE;
        k.circle(50, 50, 28, c);
        for (int i = 0; i < 120; i++) {
            float[] p = k.in(50, 50, 27);
            k.ellipse(p[0], p[1], 1.1f, 0.5f, k.f(0, 180), shade(c, k.f(-0.1f, 0.12f)));
        }
        List<Integer> veg = vegColors(text);
        for (int i = 0; i < 10; i++) {
            float[] p = k.in(50, 50, 23);
            k.circle(p[0], p[1], 1.6f, veg.get(i % veg.size()));
        }
        if (!protein.isEmpty() && !protein.equals("vegetarian") && !protein.equals("vegan")) {
            chunks(k, 50, 50, 18, 6, proteinColor(protein, text), protein.equals("fish"));
        }
        k.herbs(50, 50, 20, 6);
    }

    private static void pie(Kit k, String text) {
        boolean mash = text.contains("shepherd") || text.contains("cottage") || text.contains("mash");
        int top = mash ? 0xF3D9A4 : 0xE3A851;
        StringBuilder crimp = new StringBuilder();
        for (int i = 0; i <= 36; i++) {
            double a = Math.PI * 2 * i / 36;
            float rr = i % 2 == 0 ? 29 : 27;
            crimp.append(i == 0 ? "M" : "L").append(String.format(Locale.ROOT, "%.1f %.1f",
                    50 + Math.cos(a) * rr, 50 + Math.sin(a) * rr));
        }
        crimp.append("Z");
        k.path(crimp.toString(), shade(top, -0.12f));
        k.circle(50, 50, 25, top);
        k.circle(44, 44, 16, shade(top, 0.25f)).alpha = 0.45f;
        if (mash) {
            for (int i = 0; i < 9; i++) {
                float[] p = k.in(50, 50, 20);
                k.line(String.format(Locale.ROOT, "M%.1f %.1f q3 -3 6 0", p[0], p[1]), shade(top, -0.2f), 0.9f);
            }
        } else {
            k.line("M44 44 L50 50 M56 44 L50 50 M50 58 L50 50", shade(top, -0.3f), 1.3f);
        }
    }

    private static void pizza(Kit k, String text) {
        k.circle(50, 50, 36, 0xE0AA62);
        k.circle(50, 50, 31, 0xBF3A2B);
        for (int i = 0; i < 14; i++) {
            float[] p = k.in(50, 50, 26);
            k.ellipse(p[0], p[1], k.f(3, 5), k.f(2.5f, 4), k.f(0, 180), 0xF7E2A1);
        }
        boolean meat = text.contains("pepperoni") || text.contains("chorizo") || text.contains("ham");
        for (int i = 0; i < 8; i++) {
            float[] p = k.in(50, 50, 24);
            if (meat) k.circle(p[0], p[1], 3, 0xA32F25);
            else k.rect(p[0], p[1], 5, 1.8f, 0.9f, k.f(0, 180), k.pick(0xD6362B, 0x4E9A3A, 0xF2C230));
        }
        for (int s = 0; s < 6; s++) {
            double a = Math.PI * 2 * s / 6;
            k.line(String.format(Locale.ROOT, "M50 50 L%.1f %.1f", 50 + Math.cos(a) * 36, 50 + Math.sin(a) * 36),
                    0x9C6B35, 0.5f).alpha = 0.5f;
        }
        k.herbs(50, 50, 22, 6);
    }

    private static void burger(Kit k) {
        k.circle(44, 50, 22, 0xD99A4A);
        k.circle(40, 45, 14, 0xEDB76A).alpha = 0.6f;
        for (int i = 0; i < 14; i++) {
            float[] p = k.in(44, 50, 17);
            k.ellipse(p[0], p[1], 1.2f, 0.6f, k.f(0, 180), 0xFFF6DD);
        }
        k.path("M22 56 Q44 64 66 56 L66 59 Q44 67 22 59 Z", 0x5FA84A);
        for (int i = 0; i < 9; i++) k.rect(74 + (i % 3) * 3.4f, 40 + (i / 3) * 7, 2.4f, 14, 0.8f, k.f(-12, 12), 0xF2C14E);
    }

    private static void tacos(Kit k, String protein, String text) {
        for (int t = 0; t < 2; t++) {
            float cy = 38 + t * 24;
            k.path(String.format(Locale.ROOT, "M22 %.1f Q50 %.1f 78 %.1f Q50 %.1f 22 %.1f Z", cy, cy - 18, cy, cy + 10, cy),
                    0xF1D08B);
            int fill = proteinColor(protein, text);
            for (int i = 0; i < 9; i++) k.circle(30 + i * 5, cy - 3 + k.f(-1.5f, 1.5f), 2.2f, shade(fill, k.f(-0.15f, 0.1f)));
            for (int i = 0; i < 7; i++) k.rect(32 + i * 5.5f, cy - 6, 3.6f, 1.6f, 0.6f, k.f(0, 180), k.pick(0xD6362B, 0x6DAF4A, 0xF2C230));
        }
        k.circle(74, 76, 6, 0x8BC34A);
        k.circle(74, 76, 4.6f, 0xC5E1A5);
    }

    private static void breakfast(Kit k, String text) {
        for (int e = 0; e < 2; e++) {
            float x = 38 + e * 18, y = 42 + e * 6;
            k.path(String.format(Locale.ROOT, "M%.1f %.1f q9 -9 15 0 q6 9 -4 13 q-12 4 -13 -4 q-3 -6 2 -9z", x - 8, y - 2), 0xFFFFFF);
            k.circle(x, y + 1, 4.2f, 0xF6B21B);
            k.circle(x - 1.2f, y - 0.2f, 1.4f, 0xFFE082).alpha = 0.8f;
        }
        if (text.contains("toast") || text.contains("bread")) k.rect(66, 64, 18, 16, 3, -10, 0xD9A05B);
        if (text.contains("bean")) {
            for (int i = 0; i < 14; i++) {
                float[] p = k.in(36, 68, 9);
                k.ellipse(p[0], p[1], 1.8f, 1.2f, k.f(0, 180), 0xC0522E);
            }
        }
        if (text.contains("tomato")) { k.circle(66, 34, 5, 0xD9402F); k.circle(66, 34, 3, 0xF08A73); }
        if (text.contains("mushroom")) for (int i = 0; i < 3; i++) k.ellipse(30 + i * 6, 32, 3.4f, 2.6f, 0, 0xB08A64);
        k.herbs(50, 50, 20, 4);
    }

    private static void dessert(Kit k, String text) {
        k.path("M30 64 L70 64 L58 30 Z", 0xF7E6C4);
        k.path("M30 64 L70 64 L69 69 L31 69 Z", 0xC98B4A);
        boolean berry = text.contains("berr") || text.contains("raspberr") || text.contains("strawberr");
        k.path("M38 46 L62 46 L58 30 Z", berry ? 0xC2185B : 0x6D4C41).alpha = 0.85f;
        if (berry) for (int i = 0; i < 4; i++) k.circle(62 + i * 4, 30 + (i % 2) * 4, 2.4f, 0xAD1457);
        k.leaf(70, 26, 2.6f, 40, 0x55A84A);
    }

    /** Meat (or fish) and two veg: protein, a carb and greens in thirds of the plate. */
    private static void mainPlate(Kit k, String protein, String text) {
        // carb
        if (text.contains("rice")) {
            k.circle(36, 62, 13, RICE);
            for (int i = 0; i < 40; i++) {
                float[] p = k.in(36, 62, 12);
                k.ellipse(p[0], p[1], 1, 0.45f, k.f(0, 180), shade(RICE, -0.1f));
            }
        } else if (text.contains("mash")) {
            k.circle(36, 62, 12, 0xF6E7C1);
            k.line("M30 60 q3 -3 6 0 q3 3 6 0", 0xE2CC98, 0.9f);
        } else if (text.contains("chips") || text.contains("wedges")) {
            for (int i = 0; i < 8; i++) k.rect(28 + (i % 4) * 4.5f, 58 + (i / 4) * 7, 2.8f, 12, 1, k.f(-15, 15), 0xF2C14E);
        } else {
            for (int i = 0; i < 5; i++) {
                float[] p = k.in(36, 62, 9);
                k.circle(p[0], p[1], 4.2f, 0xE8C27A);
                k.circle(p[0] - 1, p[1] - 1, 1.6f, 0xF6DFA8).alpha = 0.8f;
            }
        }
        // greens
        List<Integer> veg = vegColors(text);
        for (int i = 0; i < 9; i++) {
            float[] p = k.in(64, 64, 10);
            int c = veg.get(i % veg.size());
            if (text.contains("green bean")) k.rect(p[0], p[1], 2, 11, 1, k.f(-20, 20), 0x4E9A3A);
            else k.circle(p[0], p[1], k.f(2.2f, 3.4f), c);
        }
        // protein
        int pc = proteinColor(protein, text);
        boolean fish = protein.equals("fish") || protein.equals("seafood") || text.contains("salmon") || text.contains("cod");
        if (fish) {
            k.rect(50, 34, 34, 15, 6, -6, pc);
            for (int i = 0; i < 5; i++) k.line(String.format(Locale.ROOT, "M%.1f 28 q2 6 0 12", 38f + i * 6), 0xFFFFFF, 0.7f).alpha = 0.6f;
            k.path("M70 26 L80 22 L80 34 Z", 0xF6D547);
        } else if (text.contains("sausage")) {
            for (int i = 0; i < 3; i++) k.rect(50, 28 + i * 7, 32, 6, 3, -4, 0x9C4A2A);
        } else if (protein.equals("vegetarian") || protein.equals("vegan")) {
            k.circle(50, 34, 12, 0xC9A15A);
            k.circle(50, 34, 12, 0x8D6E3F).stroke = 0.8f;
        } else {
            k.ellipse(50, 34, 17, 11, -8, pc);
            k.ellipse(46, 31, 10, 5, -8, shade(pc, 0.18f)).alpha = 0.5f;
            for (int i = 0; i < 4; i++) {
                k.line(String.format(Locale.ROOT, "M%.1f 26 L%.1f 42", 40f + i * 6, 36f + i * 6), shade(pc, -0.35f), 1.1f).alpha = 0.7f;
            }
        }
        if (text.contains("gravy") || text.contains("sauce")) k.path("M38 40 q12 8 26 0 q-4 6 -13 6 q-9 0 -13 -6z", 0x6B3A1F).alpha = 0.8f;
        k.herbs(50, 34, 8, 3);
    }

    // ---------- SVG, for previews and tests ----------

    public static String toSvg(Art a, int width, int height) {
        float scale = height / 100f;
        float offset = (width - 100 * scale) / 2f;
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.ROOT,
                "<svg xmlns='http://www.w3.org/2000/svg' width='%d' height='%d'><defs><linearGradient id='bg' x1='0' y1='0' x2='1' y2='1'>"
                        + "<stop offset='0' stop-color='#%06x'/><stop offset='1' stop-color='#%06x'/></linearGradient></defs>"
                        + "<rect width='%d' height='%d' fill='url(#bg)'/><g transform='translate(%.1f 0) scale(%.3f)'>",
                width, height, a.backgroundTop, a.backgroundBottom, width, height, offset, scale));
        for (List<Shape> list : java.util.Arrays.asList(a.decor, a.dish)) {
            for (Shape s : list) {
                String paint = s.stroke > 0
                        ? String.format(Locale.ROOT, "fill='none' stroke='#%06x' stroke-width='%.2f' stroke-linecap='round'", s.color, s.stroke)
                        : String.format(Locale.ROOT, "fill='#%06x'", s.color);
                String op = String.format(Locale.ROOT, " opacity='%.2f'", s.alpha);
                switch (s.kind) {
                    case Shape.CIRCLE:
                        sb.append(String.format(Locale.ROOT, "<circle cx='%.2f' cy='%.2f' r='%.2f' %s%s/>", s.x, s.y, s.w, paint, op));
                        break;
                    case Shape.ELLIPSE:
                        sb.append(String.format(Locale.ROOT, "<ellipse cx='%.2f' cy='%.2f' rx='%.2f' ry='%.2f' transform='rotate(%.1f %.2f %.2f)' %s%s/>",
                                s.x, s.y, s.w, s.h, s.rotation, s.x, s.y, paint, op));
                        break;
                    case Shape.RECT:
                        sb.append(String.format(Locale.ROOT, "<rect x='%.2f' y='%.2f' width='%.2f' height='%.2f' rx='%.2f' transform='rotate(%.1f %.2f %.2f)' %s%s/>",
                                s.x - s.w / 2, s.y - s.h / 2, s.w, s.h, s.corner, s.rotation, s.x, s.y, paint, op));
                        break;
                    default:
                        sb.append(String.format(Locale.ROOT, "<path d='%s' %s%s/>", s.path, paint, op));
                }
            }
        }
        sb.append("</g></svg>");
        return sb.toString();
    }
}
