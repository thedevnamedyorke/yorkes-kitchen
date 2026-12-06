package com.yorkeskitchen;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;

import androidx.annotation.NonNull;

import com.yorkeskitchen.core.Recipe;
import com.yorkeskitchen.core.RecipeLook;

/**
 * The picture for a recipe: the photo of the finished dish if there is one,
 * otherwise a colourful card with a big food emoji (see core/RecipeLook).
 */
public class RecipeArt extends Drawable {
    private final int from, to;
    private final String emoji;
    private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);

    public RecipeArt(Recipe r) {
        int[] p = RecipeLook.palette(r);
        from = 0xFF000000 | p[0];
        to = 0xFF000000 | p[1];
        emoji = RecipeLook.emoji(r);
        ring.setStyle(Paint.Style.STROKE);
        ring.setColor(0x33FFFFFF);
        text.setTextAlign(Paint.Align.CENTER);
    }

    /** Dish photo (sized for {@code maxPx}) or the generated card. */
    public static Drawable forRecipe(Context c, Recipe r, int maxPx) {
        Bitmap b = Photos.cached(r.dishPhotoPath, maxPx);
        if (b != null) return new BitmapDrawable(c.getResources(), b);
        return new RecipeArt(r);
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        Rect b = getBounds();
        float w = b.width(), h = b.height();
        if (w <= 0 || h <= 0) return;
        bg.setShader(new LinearGradient(b.left, b.top, b.right, b.bottom, from, to, Shader.TileMode.CLAMP));
        canvas.drawRect(b, bg);

        float size = Math.min(w, h);
        glow.setShader(new RadialGradient(b.left + w * 0.3f, b.top + h * 0.2f, Math.max(w, h) * 0.8f,
                0x40FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        canvas.drawRect(b, glow);

        // plate rings behind the emoji
        float cx = b.exactCenterX(), cy = b.exactCenterY();
        ring.setStrokeWidth(Math.max(1f, size * 0.015f));
        canvas.drawCircle(cx, cy, size * 0.36f, ring);
        canvas.drawCircle(cx, cy, size * 0.46f, ring);

        text.setTextSize(size * 0.42f);
        text.setShadowLayer(size * 0.04f, 0, size * 0.02f, 0x55000000);
        Paint.FontMetrics fm = text.getFontMetrics();
        canvas.drawText(emoji, cx, cy - (fm.ascent + fm.descent) / 2f, text);
    }

    @Override public void setAlpha(int alpha) { bg.setAlpha(alpha); text.setAlpha(alpha); }

    @Override public void setColorFilter(ColorFilter cf) { bg.setColorFilter(cf); }

    @Override public int getOpacity() { return PixelFormat.OPAQUE; }
}
