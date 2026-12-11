package com.yorkeskitchen;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;

import androidx.annotation.NonNull;
import androidx.core.graphics.PathParser;

import com.yorkeskitchen.core.DishArt;
import com.yorkeskitchen.core.Recipe;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The picture for a recipe: your photo of the dish if there is one, otherwise an
 * illustration of it from above (drawn from core/DishArt), on a table in the
 * recipe's colours. It scales to any size, so cards and the big header share it.
 */
public class RecipeArt extends Drawable {
    private final DishArt.Art art;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bg = new Paint();
    private final Map<DishArt.Shape, Path> paths = new HashMap<>();
    private final RectF rect = new RectF();

    public RecipeArt(Recipe r) {
        art = DishArt.compose(r);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
    }

    /**
     * The size to load pictures for recipe cards: the card's width (360dp), but never more
     * than 1080 pixels. Bigger only costs memory the screen can't show.
     */
    public static int cardPx(Context c) {
        return Math.min(Ui.dp(c, 360), 1080);
    }

    /** Dish photo (sized for {@code maxPx}) or the illustration. */
    public static Drawable forRecipe(Context c, Recipe r, int maxPx) {
        return forRecipe(c, r, maxPx, true);
    }

    /** With {@code load} false, uses the dish photo only if it's already loaded (no waiting). */
    public static Drawable forRecipe(Context c, Recipe r, int maxPx, boolean load) {
        String path = photoFor(r);
        Bitmap b = load ? Photos.cached(path, maxPx) : Photos.peek(path, maxPx);
        if (b != null) return new BitmapDrawable(c.getResources(), b);
        return new RecipeArt(r);
    }

    /**
     * The picture for a recipe: the dish photo, or while it's still only a photo of the
     * card waiting to be read, the card itself (drawn art of "Recipe photo" means nothing).
     */
    public static String photoFor(Recipe r) {
        if (r.dishPhotoPath.isEmpty() && r.awaitingPhoto() && !r.photoPath.isEmpty()) return r.photoPath;
        return r.dishPhotoPath;
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        Rect b = getBounds();
        float w = b.width(), h = b.height();
        if (w <= 0 || h <= 0) return;
        bg.setShader(new LinearGradient(b.left, b.top, b.right, b.bottom,
                0xFF000000 | art.backgroundTop, 0xFF000000 | art.backgroundBottom, Shader.TileMode.CLAMP));
        canvas.drawRect(b, bg);

        // the dish fills the height (or the width, if the space is tall), centred
        float side = Math.min(w, h) * 0.94f;
        float scale = side / 100f;
        canvas.save();
        canvas.clipRect(b);
        canvas.translate(b.left + (w - side) / 2f, b.top + (h - side) / 2f);
        canvas.scale(scale, scale);
        drawAll(canvas, art.decor);
        drawAll(canvas, art.dish);
        canvas.restore();
    }

    private void drawAll(Canvas canvas, List<DishArt.Shape> shapes) {
        for (DishArt.Shape s : shapes) {
            paint.setColor(0xFF000000 | s.color);
            paint.setAlpha(Math.round(255 * s.alpha));
            paint.setStyle(s.stroke > 0 ? Paint.Style.STROKE : Paint.Style.FILL);
            paint.setStrokeWidth(s.stroke);
            switch (s.kind) {
                case DishArt.Shape.CIRCLE:
                    canvas.drawCircle(s.x, s.y, s.w, paint);
                    break;
                case DishArt.Shape.ELLIPSE:
                    canvas.save();
                    canvas.rotate(s.rotation, s.x, s.y);
                    rect.set(s.x - s.w, s.y - s.h, s.x + s.w, s.y + s.h);
                    canvas.drawOval(rect, paint);
                    canvas.restore();
                    break;
                case DishArt.Shape.RECT:
                    canvas.save();
                    canvas.rotate(s.rotation, s.x, s.y);
                    rect.set(s.x - s.w / 2, s.y - s.h / 2, s.x + s.w / 2, s.y + s.h / 2);
                    canvas.drawRoundRect(rect, s.corner, s.corner, paint);
                    canvas.restore();
                    break;
                default:
                    Path p = paths.get(s);
                    if (p == null) {
                        try {
                            p = PathParser.createPathFromPathData(s.path);
                        } catch (RuntimeException e) {
                            p = new Path();
                        }
                        paths.put(s, p);
                    }
                    canvas.drawPath(p, paint);
            }
        }
    }

    @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }

    @Override public void setColorFilter(ColorFilter cf) { paint.setColorFilter(cf); }

    @Override public int getOpacity() { return PixelFormat.OPAQUE; }
}
