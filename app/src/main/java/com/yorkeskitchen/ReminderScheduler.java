package com.yorkeskitchen;

import android.app.AlarmManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;

import com.yorkeskitchen.core.Reminders;

import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * Meal reminders. Only the next one is ever booked with Android's AlarmManager;
 * when it goes off we show it and book the one after. It's rebooked whenever the
 * plan changes (Store.saveLocal) and after the phone restarts.
 * The settings are per phone, so Emily can have hers in the morning.
 */
public class ReminderScheduler extends BroadcastReceiver {
    private static final String ACTION_FIRE = "com.yorkeskitchen.REMINDER";
    private static final String CHANNEL = "meals";

    public static String mode(Context c) {
        return prefs(c).getString("reminderMode", Reminders.NIGHT_BEFORE);
    }

    public static int minutes(Context c) {
        return prefs(c).getInt("reminderMinutes", Reminders.MORNING.equals(mode(c)) ? 8 * 60 : 20 * 60);
    }

    public static void set(Context c, String mode, int minutes) {
        prefs(c).edit().putString("reminderMode", mode).putInt("reminderMinutes", minutes).apply();
        schedule(c);
    }

    /** "Night before at 20:00", "Morning of at 08:00" or "Off". */
    public static String describe(Context c) {
        String m = mode(c);
        if (Reminders.OFF.equals(m)) return "Off";
        int t = minutes(c);
        String time = String.format(java.util.Locale.UK, "%02d:%02d", t / 60, t % 60);
        return (Reminders.MORNING.equals(m) ? "Morning of, at " : "Night before, at ") + time;
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("app", Context.MODE_PRIVATE);
    }

    /** Books the next reminder, or cancels it if there's nothing to remind about. */
    public static void schedule(Context context) {
        Context c = context.getApplicationContext();
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        Reminders.Due due = Reminders.next(Store.get(c), mode(c), minutes(c), LocalDateTime.now());
        Intent i = new Intent(c, ReminderScheduler.class).setAction(ACTION_FIRE);
        if (due != null) {
            i.putExtra("title", due.title).putExtra("text", due.text).putExtra("recipeId", due.recipeId);
        }
        PendingIntent pi = PendingIntent.getBroadcast(c, 1, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        am.cancel(pi);
        if (due == null) return;
        long at = due.when.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        // Not to the exact second (that needs an extra permission), but within a few minutes.
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        if (ACTION_FIRE.equals(intent.getAction())) {
            show(context, intent.getStringExtra("title"), intent.getStringExtra("text"),
                    intent.getStringExtra("recipeId"));
        }
        // after a reminder, a restart or an app update: book the next one
        schedule(context);
    }

    private static void show(Context c, String title, String text, String recipeId) {
        if (title == null) return;
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(c,
                android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Meal reminders",
                NotificationManager.IMPORTANCE_DEFAULT));
        Intent open = new Intent(c, CookActivity.class)
                .putExtra(CookActivity.EXTRA_ID, recipeId)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent tap = PendingIntent.getActivity(c, recipeId == null ? 0 : recipeId.hashCode(), open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        NotificationCompat.Builder b = new NotificationCompat.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.ic_launcher_monochrome)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(tap)
                .setAutoCancel(true);
        nm.notify(recipeId == null ? 1 : recipeId.hashCode(), b.build());
    }
}
