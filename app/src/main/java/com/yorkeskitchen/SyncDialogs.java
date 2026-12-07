package com.yorkeskitchen;

import com.yorkeskitchen.core.KitchenData;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.text.InputType;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.zxing.BarcodeFormat;
import com.journeyapps.barcodescanner.BarcodeEncoder;
import com.journeyapps.barcodescanner.ScanOptions;
import com.yorkeskitchen.core.HouseholdCode;

/** The household code screens: make a code on the first phone, join on the others. */
public final class SyncDialogs {
    /** What a household QR code holds, before the code itself. */
    public static final String QR_PREFIX = "YKH:";

    private SyncDialogs() {}

    public static ScanOptions scanOptions(String prompt) {
        ScanOptions o = new ScanOptions();
        o.setDesiredBarcodeFormats(ScanOptions.QR_CODE);
        o.setPrompt(prompt);
        o.setBeepEnabled(false);
        o.setOrientationLocked(false);
        return o;
    }

    /** First run, or from Settings. {@code scan} opens the QR scanner of the calling screen. */
    public static void setup(Activity a, Runnable scan) {
        Sync sync = Sync.get(a);
        if (!sync.isAvailable()) {
            new MaterialAlertDialogBuilder(a)
                    .setTitle("Sync isn't switched on yet")
                    .setMessage("This version of the app was built without the Firebase settings file. "
                            + "See docs/sync-setup.md in the repo. Everything still works on this phone.")
                    .setPositiveButton("OK", null)
                    .show();
            return;
        }
        sync.setAskedOnce();
        Sheet.of(a, "Share your kitchen?", "Link your phones so recipes, photos, the week's plan, "
                        + "shopping list, kitchen and history stay the same on all of them.")
                .action("✨", "This is our first phone", "Makes your household code, once", () -> confirmCreate(a))
                .action("🔗", "Join with a code", "From the phone that made it", () -> join(a, scan))
                .action("⏭", "Not now", "You can do it later in Settings", null)
                .show();
    }

    /** For a phone already in a household: make a new one, or join a different one. */
    public static void switchHousehold(Activity a, Runnable scan) {
        Sheet.of(a, "Switch household", "This phone is in " + Sync.get(a).code() + ". The other phones stay where they are.")
                .action("✨", "Make a new household", "A new code; you choose whether this phone's recipes come too",
                        () -> confirmCreate(a))
                .action("🔗", "Join a different household", "With the code from a phone that's in it",
                        () -> join(a, scan))
                .show();
    }

    private static void confirmCreate(Activity a) {
        KitchenData d = Store.get(a);
        if (d.recipes.isEmpty() && d.pantry.isEmpty() && d.history.isEmpty()) {
            confirmCreateCode(a);
            return;
        }
        // there's something on this phone already: take it into the new household, or start again?
        Sheet.of(a, "What should the new household start with?",
                        "You have " + d.recipes.size() + (d.recipes.size() == 1 ? " recipe" : " recipes")
                                + " and other things on this phone.")
                .action("📦", "Everything on this phone", "Recipes, photos, kitchen and history come too",
                        () -> confirmCreateCode(a))
                .action("🧹", "Nothing: start again", "Resets the app on this phone first", () ->
                        Ui.confirm(a, "Reset the app and start a new household?",
                                "Every recipe, photo, plan, kitchen item and bit of history on this phone is removed. "
                                        + "If this phone was in a household, it leaves it first, so other phones keep theirs.",
                                "Reset and start", () -> {
                                    Reset.everything(a);
                                    String code = HouseholdCode.newCode();
                                    Sync.get(a).join(code);
                                    showCode(a, code);
                                }))
                .show();
    }

    private static void confirmCreateCode(Activity a) {
        Ui.confirm(a, "Make a new household code?",
                "Only do this on the first phone. Every other phone should choose \"Join with a code\" "
                        + "and use the code this phone shows.", "Make the code", () -> {
                    String code = HouseholdCode.newCode();
                    Sync.get(a).join(code);
                    showCode(a, code);
                });
    }

    /** Shows the code as text and a QR code, with a button to send it. */
    public static void showCode(Activity a, String code) {
        LinearLayout form = Ui.form(a);
        android.widget.TextView text = new android.widget.TextView(a);
        text.setText(code);
        text.setTextSize(28);
        text.setTextIsSelectable(true);
        text.setGravity(android.view.Gravity.CENTER);
        form.addView(text);
        try {
            Bitmap bmp = new BarcodeEncoder().encodeBitmap(QR_PREFIX + code, BarcodeFormat.QR_CODE, 700, 700);
            ImageView iv = new ImageView(a);
            iv.setImageBitmap(bmp);
            iv.setAdjustViewBounds(true);
            iv.setBackgroundColor(0xFFFFFFFF);
            int p = Ui.dp(a, 12);
            iv.setPadding(p, p, p, p);
            form.addView(iv);
        } catch (Exception ignored) {
            // the text code is enough
        }
        new MaterialAlertDialogBuilder(a)
                .setTitle("Your household code")
                .setMessage("On the other phone: Settings → Sync with the family → Join with a code.")
                .setView(form)
                .setPositiveButton("Done", null)
                .setNeutralButton("Send it", (d, w) -> {
                    Intent send = new Intent(Intent.ACTION_SEND);
                    send.setType("text/plain");
                    send.putExtra(Intent.EXTRA_TEXT, "Join our Yorke's Kitchen with this code: " + code);
                    a.startActivity(Intent.createChooser(send, "Send the code"));
                })
                .show();
    }

    public static void join(Activity a, Runnable scan) {
        LinearLayout form = Ui.form(a);
        EditText et = Ui.field(form, "Household code, e.g. YK-7KQ4-M9TD", "",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        new MaterialAlertDialogBuilder(a)
                .setTitle("Join with a code")
                .setView(form)
                .setPositiveButton("Join", (d, w) -> joinCode(a, Ui.text(et)))
                .setNeutralButton("Scan QR instead", (d, w) -> scan.run())
                .setNegativeButton("Cancel", null)
                .show();
    }

    /** Joins after checking the household exists. Also used with a scanned QR code. */
    public static void joinCode(Activity a, String typed) {
        String raw = typed.startsWith(QR_PREFIX) ? typed.substring(QR_PREFIX.length()) : typed;
        String code = HouseholdCode.normalise(raw);
        if (code == null) {
            Ui.toast(a, "That doesn't look like a household code. It's YK- then 8 letters and numbers.");
            return;
        }
        Ui.toast(a, "Looking for that kitchen…");
        Sync.get(a).checkExists(code, (exists, error) -> {
            if (a.isFinishing()) return;
            if (error != null) {
                new MaterialAlertDialogBuilder(a)
                        .setTitle("Couldn't check the code")
                        .setMessage(error)
                        .setPositiveButton("OK", null)
                        .show();
            } else if (!exists) {
                Ui.toast(a, "No kitchen found with " + code + ". Check the code on the first phone.");
            } else {
                Sync.get(a).join(code);
                new MaterialAlertDialogBuilder(a)
                        .setTitle("Joined")
                        .setMessage("This phone now shares " + code + ". Anything already on this phone is added to the household too.")
                        .setPositiveButton("OK", null)
                        .show();
            }
        });
    }
}
