package com.yorkeskitchen;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.widget.RemoteViews;

import com.yorkeskitchen.core.KitchenData;
import com.yorkeskitchen.core.Reminders;
import com.yorkeskitchen.core.Tonight;

import java.time.LocalDate;

/**
 * Home-screen widget: tonight's meal (or the next one planned) with its picture and
 * what to take out of the freezer. Tap it to start cooking. It refreshes whenever
 * the plan changes (Store.saveLocal) and every half an hour.
 */
public class TonightWidget extends AppWidgetProvider {

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        draw(context, manager, ids);
    }

    /** Redraws every Tonight widget on the home screen. */
    /** What the widget last showed, so a save that doesn't change it doesn't redraw it. */
    private static String lastShown = "";

    /**
     * Redraws the widget if what it shows changed. Called on every save, so it's done in
     * the background (it loads the meal's photo), and skipped when tonight's meal is the same.
     */
    public static void refresh(Context context) {
        Context c = context.getApplicationContext();
        AppWidgetManager manager = AppWidgetManager.getInstance(c);
        int[] ids = manager.getAppWidgetIds(new ComponentName(c, TonightWidget.class));
        if (ids.length == 0) return;
        Tonight.Pick pick = Tonight.pick(Store.get(c), LocalDate.now());
        String now = pick == null ? "none" : pick.recipe.id + "|" + pick.recipe.name + "|" + pick.recipe.dishPhotoPath
                + "|" + LocalDate.now() + "|" + pick.when;
        synchronized (TonightWidget.class) {
            if (now.equals(lastShown)) return;
            lastShown = now;
        }
        Background.quick(() -> draw(c, manager, ids), null);
    }

    private static void draw(Context c, AppWidgetManager manager, int[] ids) {
        KitchenData d = Store.get(c);
        Tonight.Pick pick = Tonight.pick(d, LocalDate.now());
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_tonight);
        Intent open;
        if (pick == null) {
            v.setTextViewText(R.id.widget_when, "This week");
            v.setTextViewText(R.id.widget_name, "Nothing planned");
            v.setTextViewText(R.id.widget_text, "Tap to plan your meals");
            v.setImageViewResource(R.id.widget_image, R.mipmap.ic_launcher);
            open = new Intent(c, MainActivity.class);
        } else {
            v.setTextViewText(R.id.widget_when, pick.when);
            v.setTextViewText(R.id.widget_name, pick.recipe.name);
            v.setTextViewText(R.id.widget_text, Reminders.message(d, pick.recipe));
            v.setImageViewBitmap(R.id.widget_image, picture(c, pick));
            open = new Intent(c, CookActivity.class).putExtra(CookActivity.EXTRA_ID, pick.recipe.id);
        }
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        v.setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(c, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        manager.updateAppWidget(ids, v);
    }

    /** The dish photo or illustration as a small bitmap (widgets can't draw our own drawables). */
    private static Bitmap picture(Context c, Tonight.Pick pick) {
        int w = 330, h = 330;
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Drawable art = RecipeArt.forRecipe(c, pick.recipe, 600);
        if (art instanceof android.graphics.drawable.BitmapDrawable) {
            Bitmap src = ((android.graphics.drawable.BitmapDrawable) art).getBitmap();
            float k = Math.max((float) w / src.getWidth(), (float) h / src.getHeight());
            Canvas canvas = new Canvas(b);
            float sw = src.getWidth() * k, sh = src.getHeight() * k;
            canvas.drawBitmap(src, null, new android.graphics.RectF((w - sw) / 2, (h - sh) / 2, (w + sw) / 2, (h + sh) / 2),
                    new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG));
        } else {
            art.setBounds(0, 0, w, h);
            art.draw(new Canvas(b));
        }
        return b;
    }
}
