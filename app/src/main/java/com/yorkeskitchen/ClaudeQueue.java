package com.yorkeskitchen;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;

import com.yorkeskitchen.core.KitchenData;
import com.yorkeskitchen.core.Recipe;

import java.util.HashSet;
import java.util.Set;

/**
 * Recipe photos waiting to be processed on the household laptop.
 *
 * A photo is saved straight away as a recipe marked waiting (greyed out, "Awaiting
 * processing"), and its photo goes up with the household sync. The PC reader on the
 * laptop (pc-reader/) picks it up whenever the laptop is on, has Claude Code read it
 * and puts the answer on the recipe. When that comes back through the sync, a phone
 * fills the recipe in and this posts a notification: "Pad thai is ready to check".
 *
 * The screens never say "Claude": to the family it's just "processing".
 */
public final class ClaudeQueue {
    private ClaudeQueue() {}

    private static final String CHANNEL = "reading";
    private static final int QUEUE_ID = 4100;

    /** Marks a recipe as waiting to be processed. Save afterwards. */
    public static void queue(Recipe r) {
        r.aiStatus = Recipe.AI_WAITING;
        r.checked = false;
    }

    public static int waiting(KitchenData d) {
        int n = 0;
        for (Recipe r : d.recipes) if (Recipe.AI_WAITING.equals(r.aiStatus)) n++;
        return n;
    }

    /** The ids waiting right now: give them to {@link #afterSync} once new recipes have arrived. */
    public static Set<String> waitingIds(KitchenData d) {
        Set<String> out = new HashSet<>();
        for (Recipe r : d.recipes) if (Recipe.AI_WAITING.equals(r.aiStatus)) out.add(r.id);
        return out;
    }

    /** After recipes arrive: a notification for each one the laptop has finished. */
    public static void afterSync(Context c, Set<String> wereWaiting) {
        KitchenData d = Store.get(c);
        // the laptop sends back Claude's answer; this phone turns it into the recipe (tested
        // in the core: ClaudeCard), and the save sends the result to the other phones
        java.util.List<String> known = null;
        boolean filled = false;
        for (Recipe r : d.recipes) {
            if (!Recipe.AI_READ.equals(r.aiStatus)) continue;
            if (known == null) known = com.yorkeskitchen.core.IngredientBook.known(d);
            filled |= com.yorkeskitchen.core.ClaudeCard.apply(r, known);
        }
        if (filled) Store.save(c);
        if (wereWaiting.isEmpty()) return;
        for (String id : wereWaiting) {
            Recipe r = d.recipe(id);
            if (r == null || Recipe.AI_WAITING.equals(r.aiStatus)) continue;
            if (Recipe.AI_DONE.equals(r.aiStatus)) {
                show(c, id.hashCode(), "✓ " + r.name + " is ready to check",
                        "Your photo has been turned into a recipe. Give it a quick look and tap \"Looks right\".", id);
            } else if (r.aiStatus.startsWith("failed")) {
                show(c, id.hashCode(), "A recipe photo couldn't be read",
                        r.failReason() + ". Open it to try again or type it in.", id);
            }
        }
        showQueued(c);
    }

    /** The "N photos waiting" notification, or none when the queue is empty. */
    public static void showQueued(Context c) {
        int n = waiting(Store.get(c));
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (n == 0) {
            nm.cancel(QUEUE_ID);
            return;
        }
        show(c, QUEUE_ID, n + (n == 1 ? " recipe is" : " recipes are") + " awaiting processing",
                "They'll be done when the household laptop is on. You'll get a message as each is ready to check.", null);
    }

    private static void show(Context c, int id, String title, String text, String recipeId) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(c,
                android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Reading recipe photos",
                NotificationManager.IMPORTANCE_DEFAULT));
        Intent open = recipeId == null
                ? new Intent(c, MainActivity.class)
                : new Intent(c, RecipeDetailActivity.class).putExtra(RecipeDetailActivity.EXTRA_ID, recipeId);
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent tap = PendingIntent.getActivity(c, id, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        NotificationCompat.Builder b = new NotificationCompat.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.ic_launcher_monochrome)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(tap)
                .setOnlyAlertOnce(id == QUEUE_ID)
                .setAutoCancel(true);
        nm.notify(id, b.build());
    }
}
