package com.yorkeskitchen;

import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.text.InputType;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.zxing.BarcodeFormat;
import com.journeyapps.barcodescanner.BarcodeEncoder;
import com.journeyapps.barcodescanner.ScanContract;
import com.journeyapps.barcodescanner.ScanOptions;
import com.yorkeskitchen.core.Codec;
import com.yorkeskitchen.core.KitchenData;
import com.yorkeskitchen.core.Settings;
import com.yorkeskitchen.core.Transfer;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Change the lists and numbers the app uses, and move settings or everything to another phone. */
public class SettingsActivity extends ListActivity {
    /** What the next "save file" is for. */
    private boolean exportEverything;

    private final ActivityResultLauncher<String> createFile = registerForActivityResult(
            new ActivityResultContracts.CreateDocument("application/json"), this::writeExport);

    private final ActivityResultLauncher<String[]> openFile = registerForActivityResult(
            new ActivityResultContracts.OpenDocument(), this::readImport);

    private final ActivityResultLauncher<ScanOptions> scanQr = registerForActivityResult(
            new ScanContract(), result -> {
                if (result.getContents() == null) return;
                if (result.getContents().startsWith(SyncDialogs.QR_PREFIX)) {
                    SyncDialogs.joinCode(this, result.getContents());
                    return;
                }
                try {
                    importJson(Transfer.unpack(result.getContents()));
                } catch (RuntimeException e) {
                    Ui.toast(this, e.getMessage());
                }
            });

    private Settings s() { return Store.get(this).settings; }

    private void save() { Store.save(this); }

    @Override
    protected void refresh() {
        Settings s = s();
        List<Row> rows = new ArrayList<>();

        rows.add(Row.header("Look"));
        rows.add(Row.item("Theme", Themes.name(this) + " · colours and home-screen icon", "", this::pickTheme)
                .image(getDrawable(Themes.ICONS[Themes.index(this)])));

        rows.add(Row.header("Prices"));
        rows.add(Row.item("Prices from Trolley Trends", priceStatus(), "", this::connectPrices));
        rows.add(Row.item("Products & prices", "See every price, and your own fixes", "",
                () -> startActivity(new android.content.Intent(this, PricesActivity.class))));

        rows.add(Row.header("Cooking"));
        Row hands = Row.item("Hands-free cooking", "Step by step reads each step aloud; say \"next\", \"back\", "
                + "\"repeat\" or \"timer\"", "", null);
        hands.checkable = true;
        hands.checked = StepsActivity.handsFree(this);
        hands.onCheck = on -> StepsActivity.setHandsFree(this, on);
        rows.add(hands);

        rows.add(Row.header("Reminders"));
        rows.add(Row.item("Meal reminders", ReminderScheduler.describe(this)
                + "\nFor meals with a day set on This week", "", this::editReminders));

        rows.add(Row.header("Your lists"));
        rows.add(Row.item("Cuisines", String.join(", ", s.cuisines), "", () ->
                editList("Cuisines", s.cuisines)));
        rows.add(Row.item("Meat, fish and veggie", String.join(", ", s.proteins), "", () ->
                editList("Meat, fish and veggie", s.proteins)));
        rows.add(Row.item("Cooking time choices", timesText(s.timeChoices), "", this::editTimes));
        rows.add(Row.item("Kitchen places", String.join(", ", s.pantryLocations), "", () ->
                editList("Kitchen places", s.pantryLocations)));
        rows.add(Row.item("Tidy ingredient names", tidyStatus(), "", this::tidyNames));
        countLookAlikes();
        rows.add(Row.item("Always in the cupboard",
                "Left off shopping lists: " + String.join(", ", s.staples), "", () ->
                editList("Always in the cupboard", s.staples)));

        rows.add(Row.header("Planning"));
        rows.add(Row.item("People you cook for", s.householdSize + " · recipes and shopping scale to this", "", () ->
                editNumber("People you cook for", s.householdSize, 1, 20, v -> s.householdSize = v)));
        rows.add(Row.item("Most meals in a week", String.valueOf(s.maxMealsPerWeek), "", () ->
                editNumber("Most meals in a week", s.maxMealsPerWeek, 1, 14, v -> {
                    s.maxMealsPerWeek = v;
                    if (s.defaultMealsPerWeek > v) s.defaultMealsPerWeek = v;
                })));
        rows.add(Row.item("Meals to start the wizard on", String.valueOf(s.defaultMealsPerWeek), "", () ->
                editNumber("Meals to start the wizard on", s.defaultMealsPerWeek, 1, s.maxMealsPerWeek,
                        v -> s.defaultMealsPerWeek = v)));
        rows.add(Row.item("Don't repeat a meal within", s.avoidRepeatDays + " days", "", () ->
                editNumber("Don't repeat a meal within (days)", s.avoidRepeatDays, 0, 365,
                        v -> s.avoidRepeatDays = v)));

        rows.add(Row.header("Shopping list"));
        Row owned = Row.item("Show things you already have", "Listed separately so you can double check", "", null);
        owned.checkable = true;
        owned.checked = s.showOwnedOnShoppingList;
        owned.onCheck = checked -> { s.showOwnedOnShoppingList = checked; save(); };
        rows.add(owned);
        rows.add(Row.item("Heading when you share it", s.shoppingListHeader, "", this::editHeader));

        rows.add(Row.header("Sync with the family"));
        Sync sync = Sync.get(this);
        if (sync.code().isEmpty()) {
            rows.add(Row.item("Link this phone", sync.isAvailable()
                    ? "Make a household code, or join one from another phone"
                    : "Not switched on in this version of the app", "",
                    () -> SyncDialogs.setup(this, () -> scanQr.launch(
                            SyncDialogs.scanOptions("Scan the household code on the other phone")))));
        } else {
            rows.add(Row.item("Household code", sync.code() + " · tap to show or send it", "",
                    () -> SyncDialogs.showCode(this, sync.code())));
            rows.add(Row.item("Status", sync.status().isEmpty() ? "Starting…" : sync.status(), "", null));
            rows.add(Row.item("Switch household", "Make a new household, or join a different one", "",
                    () -> SyncDialogs.switchHousehold(this, () -> scanQr.launch(
                            SyncDialogs.scanOptions("Scan the household code on the other phone")))));
            int waiting = ClaudeQueue.waiting(Store.get(this));
            if (waiting > 0) {
                rows.add(Row.item("Awaiting processing", waiting + (waiting == 1 ? " recipe photo" : " recipe photos")
                        + " · done when the household laptop is on", "", null));
            }
            rows.add(Row.item("Stop syncing on this phone", "Everything stays on this phone, it just stops updating", "",
                    () -> Ui.confirm(this, "Stop syncing?",
                            "This phone keeps what it has but won't get changes from the others. "
                                    + "You can join again with the code.", "Stop", () -> {
                                sync.leave();
                                refresh();
                            })));
        }

        rows.add(Row.header("Show it off"));
        rows.add(Row.item("Demo mode", Store.isDemo()
                        ? "On · showing made-up recipes. Tap to go back to your own kitchen"
                        : "Off · tap to show made-up recipes instead of yours (yours are kept safe)", "", () -> {
                    if (Store.isDemo()) {
                        Store.endDemo(this);
                        Ui.toast(this, "Back to your own kitchen");
                    } else {
                        Store.startDemo(this);
                        Ui.toast(this, "Demo mode on. Nothing you do now is saved or synced.");
                    }
                    refresh();
                }));
        rows.add(Row.item("Make a demo video", "A 40-second captioned tour to screen-record and send", "",
                this::demoVideo));

        rows.add(Row.header("Start again"));
        rows.add(Row.item("Reset the app", "Removes everything on this phone and leaves the household", "", () ->
                Ui.confirm(this, "Reset the app?",
                        "Every recipe, photo, plan, kitchen item and bit of history on this phone is removed, "
                                + "and it leaves the household first, so the other phones keep theirs. "
                                + "This can't be undone.", "Reset", () -> {
                            Reset.everything(this);
                            Ui.toast(this, "Reset. You can make a new household or join one above.");
                            refresh();
                        })));

        rows.add(Row.header("Move to another phone without syncing"));
        rows.add(Row.item("Show settings as a QR code",
                "Scan it with Yorke's Kitchen on the other phone", "", this::showQr));
        rows.add(Row.item("Scan a settings QR code", "From another phone", "", () ->
                scanQr.launch(SyncDialogs.scanOptions("Point at the QR code on the other phone"))));
        rows.add(Row.item("Export settings", "Save a small file to send or keep", "", () -> {
            exportEverything = false;
            createFile.launch("yorkes-kitchen-settings.json");
        }));
        rows.add(Row.item("Export everything", "Recipes, plan, history, kitchen and settings. Photos stay on this phone.", "", () -> {
            exportEverything = true;
            createFile.launch("yorkes-kitchen-" + LocalDate.now() + ".json");
        }));
        rows.add(Row.item("Import from a file", "A settings or everything file", "", () ->
                openFile.launch(new String[]{"application/json", "application/octet-stream", "text/plain", "*/*"})));

        rows.add(Row.header("Games"));
        rows.add(Row.item("Who said it?", "How well do you know each other? A food quiz for two phones", "",
                () -> startActivity(new Intent(this, QuizActivity.class))));
        rows.add(Row.item("Reset Who said it?", "Ends the game on both phones; scores are kept", "",
                () -> QuizActivity.confirmReset(this, QuizLive.get(this))));
        rows.add(Row.item("Reset Swipe to match", "Clears the game, swipes and picks on every phone", "",
                () -> new MaterialAlertDialogBuilder(this)
                        .setTitle("Reset Swipe to match?")
                        .setMessage("Clears the game away on every phone, so you can start a fresh one. Nothing is added to the week.")
                        .setPositiveButton("Reset", (d, w) -> {
                            MatchLive.get(this).reset();
                            Ui.toast(this, "Swipe to match reset");
                        })
                        .setNegativeButton("Cancel", null)
                        .show()));

        rows.add(Row.header("Ideas"));
        rows.add(Row.item("Suggest a feature", "Send Lewis an idea; you'll hear back on this phone", "",
                () -> startActivity(new Intent(this, IdeasActivity.class))));

        rows.add(Row.header("About"));
        rows.add(Row.item("Yorke's Kitchen", "Version " + versionName() + " · tap to check for updates", "",
                () -> Updates.check(this, true)));
        rows.add(Row.item("Update alerts", Updates.alertsOn(this)
                        ? "On: you'll be told when there's a new version"
                        : "Tap to turn on (sign in once with the Google account you were invited with)", "",
                () -> Updates.firebaseUpdate(this, true)));
        show(rows, "");
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "?";
        }
    }

    // ---------- prices ----------

    private final ActivityResultLauncher<String> pricePermission = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> {
                PriceSource.reload();
                refresh();
                if (!granted) Ui.toast(this, "No problem: meals just won't show a price.");
            });

    private String priceStatus() {
        if (!PriceSource.installed(this)) return "Install Trolley Trends to see roughly what each meal costs";
        if (!PriceSource.allowed(this)) return "Tap to allow Yorke's Kitchen to read your average prices";
        int n = PriceSource.getNow(this).size();
        return n == 0 ? "Connected. Read some orders in Trolley Trends to get prices."
                : "Connected · " + n + " products priced";
    }

    private void connectPrices() {
        if (!PriceSource.installed(this)) {
            Ui.toast(this, "Trolley Trends isn't on this phone");
        } else if (!PriceSource.allowed(this)) {
            pricePermission.launch(PriceSource.PERMISSION);
        } else {
            PriceSource.reload();
            refresh();
            Ui.toast(this, "Prices refreshed");
        }
    }

    // ---------- reminders ----------

    private final ActivityResultLauncher<String> notifyPermission = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> {
                if (!granted) Ui.toast(this, "Reminders need notifications. You can allow them in Android settings.");
            });

    private void editReminders() {
        Sheet.of(this, "Meal reminders", "For meals with a day set on This week. Now: " + ReminderScheduler.describe(this))
                .action("🌙", "The night before", "Time to take things out of the freezer",
                        () -> reminderMode(com.yorkeskitchen.core.Reminders.NIGHT_BEFORE))
                .action("☀️", "The morning of", null, () -> reminderMode(com.yorkeskitchen.core.Reminders.MORNING))
                .action("🔕", "Off", null, () -> reminderMode(com.yorkeskitchen.core.Reminders.OFF))
                .show();
    }

    private void reminderMode(String mode) {
                {
                    if (com.yorkeskitchen.core.Reminders.OFF.equals(mode)) {
                        ReminderScheduler.set(this, mode, 0);
                        refresh();
                        return;
                    }
                    int current = mode.equals(ReminderScheduler.mode(this)) ? ReminderScheduler.minutes(this)
                            : (com.yorkeskitchen.core.Reminders.MORNING.equals(mode) ? 8 * 60 : 20 * 60);
                    com.google.android.material.timepicker.MaterialTimePicker picker =
                            new com.google.android.material.timepicker.MaterialTimePicker.Builder()
                                    .setTimeFormat(com.google.android.material.timepicker.TimeFormat.CLOCK_24H)
                                    .setHour(current / 60)
                                    .setMinute(current % 60)
                                    .setTitleText("What time?")
                                    .build();
                    picker.addOnPositiveButtonClickListener(v -> {
                        ReminderScheduler.set(this, mode, picker.getHour() * 60 + picker.getMinute());
                        refresh();
                        if (android.os.Build.VERSION.SDK_INT >= 33 && androidx.core.content.ContextCompat
                                .checkSelfPermission(this, android.Manifest.permission.POST_NOTIFICATIONS)
                                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                            notifyPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS);
                        }
                    });
                    picker.show(getSupportFragmentManager(), "time");
                }
    }

    // ---------- theme ----------

    private void pickTheme() {
        LinearLayout list = Ui.form(this);
        androidx.appcompat.app.AlertDialog[] dialog = new androidx.appcompat.app.AlertDialog[1];
        int current = Themes.index(this);
        for (int i = 0; i < Themes.NAMES.length; i++) {
            int choice = i;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            int pad = Ui.dp(this, 8);
            row.setPadding(0, pad, 0, pad);
            ImageView icon = new ImageView(this);
            icon.setImageDrawable(getDrawable(Themes.ICONS[i]));
            row.addView(icon, new LinearLayout.LayoutParams(Ui.dp(this, 56), Ui.dp(this, 56)));
            android.widget.TextView name = new android.widget.TextView(this);
            name.setText(Themes.NAMES[i] + (i == current ? "  ✓" : ""));
            name.setTextSize(18);
            name.setPadding(Ui.dp(this, 16), 0, 0, 0);
            row.addView(name);
            android.util.TypedValue tv = new android.util.TypedValue();
            getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
            row.setBackgroundResource(tv.resourceId);
            row.setOnClickListener(v -> {
                if (dialog[0] != null) dialog[0].dismiss();
                if (choice == Themes.index(this)) return;
                Themes.choose(this, choice);
                Ui.toast(this, "Your home-screen icon will change in a few seconds");
                recreate();
            });
            list.addView(row);
        }
        dialog[0] = new MaterialAlertDialogBuilder(this)
                .setTitle("Theme")
                .setView(list)
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ---------- editing ----------

    private void editList(String title, List<String> list) {
        LinearLayout form = Ui.form(this);
        EditText et = Ui.field(form, "One per line", String.join("\n", list),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        et.setMinLines(6);
        new MaterialAlertDialogBuilder(this)
                .setTitle(title)
                .setView(form)
                .setPositiveButton("Save", (d, w) -> {
                    list.clear();
                    for (String line : Ui.text(et).split("\n")) {
                        String t = line.trim();
                        if (!t.isEmpty() && !list.contains(t)) list.add(t);
                    }
                    save();
                    refresh();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private String timesText(List<Integer> times) {
        List<String> parts = new ArrayList<>();
        for (int t : times) parts.add(t == 0 ? "any" : Ui.minutes(t));
        return String.join(", ", parts);
    }

    private void editTimes() {
        Settings s = s();
        List<String> lines = new ArrayList<>();
        for (int t : s.timeChoices) lines.add(String.valueOf(t));
        LinearLayout form = Ui.form(this);
        EditText et = Ui.field(form, "Minutes, one per line (0 = any)", String.join("\n", lines),
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        et.setMinLines(6);
        new MaterialAlertDialogBuilder(this)
                .setTitle("Cooking time choices")
                .setView(form)
                .setPositiveButton("Save", (d, w) -> {
                    List<Integer> out = new ArrayList<>();
                    for (String line : Ui.text(et).split("\\s+")) {
                        try {
                            int v = Integer.parseInt(line.trim());
                            if (v >= 0 && !out.contains(v)) out.add(v);
                        } catch (NumberFormatException ignored) {
                            // skip anything that isn't a number
                        }
                    }
                    out.sort((a, b) -> a == 0 ? 1 : b == 0 ? -1 : Integer.compare(a, b));
                    if (!out.isEmpty()) s.timeChoices = out;
                    save();
                    refresh();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private interface IntSetter { void set(int v); }

    private void editNumber(String title, int value, int min, int max, IntSetter setter) {
        LinearLayout form = Ui.form(this);
        EditText et = Ui.numberField(form, min + " to " + max, value);
        new MaterialAlertDialogBuilder(this)
                .setTitle(title)
                .setView(form)
                .setPositiveButton("Save", (d, w) -> {
                    int v = Math.max(min, Math.min(max, Ui.number(et, value)));
                    setter.set(v);
                    save();
                    refresh();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void editHeader() {
        LinearLayout form = Ui.form(this);
        EditText et = Ui.textField(form, "Heading", s().shoppingListHeader);
        new MaterialAlertDialogBuilder(this)
                .setTitle("Shopping list heading")
                .setView(form)
                .setPositiveButton("Save", (d, w) -> {
                    s().shoppingListHeader = Ui.text(et);
                    save();
                    refresh();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ---------- moving between phones ----------

    private void showQr() {
        String code = Transfer.pack(Codec.settingsToJson(s()));
        if (code.length() > Transfer.QR_LIMIT) {
            Ui.toast(this, "Your settings are too big for a QR code. Use Export settings instead.");
            return;
        }
        try {
            Bitmap bmp = new BarcodeEncoder().encodeBitmap(code, BarcodeFormat.QR_CODE, 900, 900);
            ImageView iv = new ImageView(this);
            iv.setImageBitmap(bmp);
            iv.setAdjustViewBounds(true);
            int p = Ui.dp(this, 16);
            iv.setPadding(p, p, p, p);
            iv.setBackgroundColor(0xFFFFFFFF);
            new MaterialAlertDialogBuilder(this)
                    .setTitle("Scan on the other phone")
                    .setMessage("Settings → Scan a settings QR code")
                    .setView(iv)
                    .setPositiveButton("Done", null)
                    .show();
        } catch (Exception e) {
            Ui.toast(this, "Couldn't make the QR code: " + e.getMessage());
        }
    }

    private void writeExport(Uri uri) {
        if (uri == null) return;
        KitchenData d = Store.get(this);
        String json = exportEverything ? Codec.toJson(d) : Codec.settingsToJson(d.settings);
        try (OutputStream out = getContentResolver().openOutputStream(uri)) {
            if (out == null) throw new java.io.IOException("Couldn't open the file");
            out.write(json.getBytes(StandardCharsets.UTF_8));
            Ui.toast(this, "Saved. Send the file to the other phone and use Import there.");
        } catch (Exception e) {
            Ui.toast(this, "Couldn't save: " + e.getMessage());
        }
    }

    private void readImport(Uri uri) {
        if (uri == null) return;
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            if (in == null) throw new java.io.IOException("Couldn't open the file");
            importJson(Store.readText(in));
        } catch (Exception e) {
            Ui.toast(this, "Couldn't import: " + e.getMessage());
        }
    }

    private void importJson(String json) {
        String kind;
        KitchenData incoming;
        try {
            kind = Codec.kindOf(json);
            incoming = Codec.fromJson(json);
        } catch (RuntimeException e) {
            Ui.toast(this, e.getMessage() == null ? "That isn't a Yorke's Kitchen file" : e.getMessage());
            return;
        }
        if (Codec.KIND_SETTINGS.equals(kind)) {
            Ui.confirm(this, "Use these settings?",
                    "Your lists and choices are replaced. Recipes and everything else stay as they are.", "Use them", () -> {
                        Store.get(this).settings = incoming.settings;
                        save();
                        refresh();
                        Ui.toast(this, "Settings imported");
                    });
            return;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle("Import " + incoming.recipes.size() + " recipes and more?")
                .setMessage("Add keeps everything on this phone and adds anything new. Replace makes this phone a copy of the file.")
                .setPositiveButton("Add", (d, w) -> {
                    Codec.merge(Store.get(this), incoming);
                    save();
                    refresh();
                    Ui.toast(this, "Imported");
                })
                .setNegativeButton("Replace", (d, w) -> Ui.confirm(this, "Replace everything?",
                        "Recipes, plan, history and kitchen on this phone are replaced by the file.", "Replace", () -> {
                            Store.replace(this, incoming);
                            refresh();
                            Ui.toast(this, "Replaced");
                        }))
                .setNeutralButton("Cancel", null)
                .show();
    }

    // ---------- one spelling per ingredient ----------

    /** How many ingredients are spelt more than one way, from the last count (-1: not counted yet). */
    private int lookAlikes = -1;
    private boolean counting;

    private String tidyStatus() {
        int n = lookAlikes;
        if (n < 0) return "Checking spellings…";
        return n == 0 ? "All tidy: one spelling for each ingredient"
                : n + (n == 1 ? " ingredient is" : " ingredients are") + " spelt more than one way";
    }

    /**
     * Counts look-alike spellings in the background: comparing every ingredient name takes
     * a moment, and doing it while drawing the screen made Settings slow to open. The screen
     * is drawn again only if the number changed.
     */
    private void countLookAlikes() {
        if (counting) return;
        counting = true;
        KitchenData d = Store.get(this);
        int[] n = {lookAlikes};
        Background.quick(() -> {
            try {
                n[0] = com.yorkeskitchen.core.IngredientBook.lookAlikes(d).size();
            } catch (RuntimeException e) {
                // the recipes changed while counting (a sync came in): the next refresh counts again
            }
        }, () -> {
            counting = false;
            boolean changed = n[0] != lookAlikes;
            lookAlikes = n[0];
            if (changed && !isFinishing()) refresh();
        });
    }

    /** Lists ingredients spelt more than one way ("onion", "onions"); pick one to use everywhere. */
    private void tidyNames() {
        KitchenData d = Store.get(this);
        java.util.List<java.util.List<String>> groups = com.yorkeskitchen.core.IngredientBook.lookAlikes(d);
        if (groups.isEmpty()) {
            Ui.toast(this, "All tidy: every ingredient has one spelling");
            return;
        }
        String[] labels = new String[groups.size()];
        for (int i = 0; i < groups.size(); i++) labels[i] = String.join("  ·  ", groups.get(i));
        new MaterialAlertDialogBuilder(this)
                .setTitle("Spelt more than one way")
                .setItems(labels, (dlg, which) -> {
                    java.util.List<String> group = groups.get(which);
                    String[] choices = group.toArray(new String[0]);
                    new MaterialAlertDialogBuilder(this)
                            .setTitle("Which one should it be?")
                            .setItems(choices, (dlg2, pick) -> {
                                int n = com.yorkeskitchen.core.IngredientBook.rename(d, group, choices[pick]);
                                Store.save(this);
                                Ui.toast(this, "Changed " + n + (n == 1 ? " ingredient" : " ingredients")
                                        + " to \"" + choices[pick] + "\"");
                                refresh();
                                tidyNames(); // on to the next one
                            })
                            .setNegativeButton("Cancel", null)
                            .show();
                })
                .setNegativeButton("Close", null)
                .show();
    }

    // ---------- demo video ----------

    /** Explains how to record the tour, then plays it in demo mode. */
    private void demoVideo() {
        new MaterialAlertDialogBuilder(this)
                .setTitle("Make a demo video")
                .setMessage("1. Swipe down from the top of the screen and start your phone's Screen recorder "
                        + "(in the quick settings tiles).\n\n"
                        + "2. Come back here and tap Play the tour. It switches to demo mode (made-up recipes, "
                        + "yours are kept safe) and shows each part of the app with a caption, for about 40 seconds.\n\n"
                        + "3. Stop the recording. The video is in your Gallery, ready to send.\n\n"
                        + "Turn demo mode off in Settings afterwards.")
                .setPositiveButton("Play the tour", (d, w) -> {
                    Store.startDemo(this);
                    startActivity(new Intent(this, MainActivity.class)
                            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK)
                            .putExtra(MainActivity.EXTRA_TOUR, true));
                    finish();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}
