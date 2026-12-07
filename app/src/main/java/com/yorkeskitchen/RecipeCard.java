package com.yorkeskitchen;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.pdf.PdfDocument;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;

import com.yorkeskitchen.core.FoodTypes;
import com.yorkeskitchen.core.Ingredient;
import com.yorkeskitchen.core.Recipe;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * A printable recipe card: the dish picture across the top with the name on it, then
 * ingredients on the left and numbered method steps on the right. Drawn in points
 * (A4 is 595 x 842) so the same drawing makes the PDF and, scaled up, a picture.
 * If a long recipe won't fit on A4 the text gets a little smaller; if it still won't,
 * the page gets longer rather than the text unreadable.
 */
public final class RecipeCard {
    private static final float W = 595, A4_H = 842, M = 36;

    private RecipeCard() {}

    public static File pdf(Context c, Recipe r) throws IOException {
        float scale = fitScale(c, r);
        float h = Math.max(A4_H, render(c, null, r, scale));
        PdfDocument doc = new PdfDocument();
        PdfDocument.Page page = doc.startPage(new PdfDocument.PageInfo.Builder((int) W, (int) Math.ceil(h), 1).create());
        render(c, page.getCanvas(), r, scale);
        doc.finishPage(page);
        File out = shareFile(c, safeName(r.name) + ".pdf");
        try (FileOutputStream os = new FileOutputStream(out)) {
            doc.writeTo(os);
        } finally {
            doc.close();
        }
        return out;
    }

    public static File png(Context c, Recipe r) throws IOException {
        float scale = fitScale(c, r);
        float h = Math.max(A4_H, render(c, null, r, scale));
        float px = 2f; // 1190 pixels wide: sharp on phones and in messages
        Bitmap bmp = Bitmap.createBitmap((int) (W * px), (int) Math.ceil(h * px), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        canvas.scale(px, px);
        render(c, canvas, r, scale);
        File out = shareFile(c, safeName(r.name) + ".png");
        try (FileOutputStream os = new FileOutputStream(out)) {
            bmp.compress(Bitmap.CompressFormat.PNG, 100, os);
        }
        bmp.recycle();
        return out;
    }

    static File shareFile(Context c, String name) {
        File dir = new File(c.getCacheDir(), "share");
        dir.mkdirs();
        return new File(dir, name);
    }

    static String safeName(String name) {
        String n = name.replaceAll("[^A-Za-z0-9 ]", "").trim().replaceAll("\\s+", " ");
        return n.isEmpty() ? "Recipe" : n;
    }

    /** Largest text size (down to 80%) that fits on one A4 page. */
    private static float fitScale(Context c, Recipe r) {
        for (float s = 1f; s >= 0.8f; s -= 0.05f) {
            if (render(c, null, r, s) <= A4_H) return s;
        }
        return 0.8f;
    }

    /** Draws the card (or only measures it when canvas is null). Returns the height used. */
    private static float render(Context c, Canvas canvas, Recipe r, float s) {
        int primary = Ui.primaryColor(c) | 0xFF000000;
        // print-friendly: dark text on white, whatever the phone's theme
        if (canvas != null) canvas.drawColor(Color.WHITE);

        // picture
        float artH = 230;
        if (canvas != null) {
            Drawable art = RecipeArt.forRecipe(c, r, 1400);
            if (art instanceof android.graphics.drawable.BitmapDrawable) {
                // crop a photo to fill the band
                Bitmap b = ((android.graphics.drawable.BitmapDrawable) art).getBitmap();
                float k = Math.max(W / b.getWidth(), artH / b.getHeight());
                float bw = b.getWidth() * k, bh = b.getHeight() * k;
                canvas.save();
                canvas.clipRect(0, 0, W, artH);
                canvas.drawBitmap(b, null, new android.graphics.RectF((W - bw) / 2, (artH - bh) / 2,
                        (W + bw) / 2, (artH + bh) / 2), new Paint(Paint.FILTER_BITMAP_FLAG));
                canvas.restore();
            } else {
                art.setBounds(0, 0, (int) W, (int) artH);
                art.draw(canvas);
            }
            Paint fade = new Paint();
            fade.setShader(new LinearGradient(0, artH * 0.45f, 0, artH, 0x00000000, 0xB0000000, Shader.TileMode.CLAMP));
            canvas.drawRect(0, artH * 0.45f, W, artH, fade);
        }
        TextPaint title = text(26 * s, Color.WHITE, true);
        title.setShadowLayer(4, 0, 1, 0x80000000);
        StaticLayout t = layout(r.name, title, W - 2 * M);
        draw(canvas, t, M, artH - 16 - t.getHeight());

        // facts line
        float y = artH + 16;
        List<String> facts = new ArrayList<>();
        if (!r.cuisine.isEmpty()) facts.add(r.cuisine);
        if (!r.protein.isEmpty()) facts.add(r.protein);
        if (r.prepMinutes > 0) facts.add("Prep " + Ui.minutes(r.prepMinutes));
        if (r.cookMinutes > 0) facts.add("Cook " + Ui.minutes(r.cookMinutes));
        if (r.serves > 0) facts.add("Serves " + r.serves);
        StaticLayout f = layout(String.join("  ·  ", facts), text(10 * s, 0xFF555555, false), W - 2 * M);
        draw(canvas, f, M, y);
        y += f.getHeight() + 14;
        if (canvas != null) {
            Paint rule = new Paint();
            rule.setColor(0xFFE6E0D8);
            canvas.drawRect(M, y - 7, W - M, y - 6, rule);
        }

        // two columns
        float gap = 24;
        float leftW = (W - 2 * M - gap) * 0.38f;
        float rightX = M + leftW + gap, rightW = W - M - rightX;

        float ly = y;
        StaticLayout ih = layout("Ingredients", text(14 * s, primary, true), leftW);
        draw(canvas, ih, M, ly);
        ly += ih.getHeight() + 6;
        TextPaint body = text(10.5f * s, 0xFF222222, false);
        for (Ingredient i : r.ingredients) {
            String type = FoodTypes.of(i);
            String badge = type.isEmpty() ? "" : "  " + FoodTypes.badge(type);
            StaticLayout l = layout("•  " + i.text + badge, body, leftW);
            draw(canvas, l, M, ly);
            ly += l.getHeight() + 3 * s;
        }

        float ry = y;
        StaticLayout mh = layout("Method", text(14 * s, primary, true), rightW);
        draw(canvas, mh, rightX, ry);
        ry += mh.getHeight() + 6;
        float circle = 9 * s;
        Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
        dot.setColor(primary);
        TextPaint num = text(9 * s, Color.WHITE, true);
        num.setTextAlign(Paint.Align.CENTER);
        for (int n = 0; n < r.method.size(); n++) {
            StaticLayout l = layout(r.method.get(n), body, rightW - circle * 2 - 8);
            if (canvas != null) {
                canvas.drawCircle(rightX + circle, ry + circle, circle, dot);
                canvas.drawText(String.valueOf(n + 1), rightX + circle, ry + circle + num.getTextSize() * 0.35f, num);
            }
            draw(canvas, l, rightX + circle * 2 + 8, ry);
            ry += Math.max(l.getHeight(), circle * 2) + 8 * s;
        }
        if (!r.notes.isEmpty()) {
            TextPaint notes = text(9.5f * s, 0xFF555555, false);
            notes.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.ITALIC));
            StaticLayout l = layout(r.notes, notes, rightW);
            ry += 4;
            draw(canvas, l, rightX, ry);
            ry += l.getHeight();
        }

        // footer
        float bottom = Math.max(ly, ry) + 28;
        float pageH = Math.max(A4_H, bottom + 24);
        if (canvas != null) {
            String foot = "Yorke's Kitchen" + (r.collections.isEmpty() ? "" : "  ·  " + String.join(", ", r.collections));
            TextPaint fp = text(8, 0xFF999999, false);
            canvas.drawText(foot, M, pageH - 20, fp);
        }
        return bottom + 24;
    }

    private static TextPaint text(float size, int color, boolean bold) {
        TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        p.setTextSize(size);
        p.setColor(color);
        if (bold) p.setTypeface(Typeface.DEFAULT_BOLD);
        return p;
    }

    private static StaticLayout layout(String s, TextPaint p, float width) {
        return StaticLayout.Builder.obtain(s, 0, s.length(), p, Math.max(10, (int) width))
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(0, 1.15f)
                .build();
    }

    private static void draw(Canvas canvas, StaticLayout l, float x, float y) {
        if (canvas == null) return;
        canvas.save();
        canvas.translate(x, y);
        l.draw(canvas);
        canvas.restore();
    }
}
