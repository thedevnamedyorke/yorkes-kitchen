package com.yorkeskitchen;

import android.app.Activity;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.yorkeskitchen.core.Codec;
import com.yorkeskitchen.core.Json;
import com.yorkeskitchen.core.RecipeWebParser;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Adds a recipe from a web page: downloads the page, reads the recipe in it
 * (core/RecipeWebParser) and its picture, then opens the form to check and save.
 * Also used when you share a link to Yorke's Kitchen from your browser.
 */
public final class WebImport {
    private static final ExecutorService WORK = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Pattern URL_IN_TEXT = Pattern.compile("https?://\\S+");

    private WebImport() {}

    /** The first web address in some text, or "". */
    public static String findUrl(CharSequence text) {
        if (text == null) return "";
        Matcher m = URL_IN_TEXT.matcher(text);
        return m.find() ? m.group().replaceAll("[)\\].,]+$", "") : "";
    }

    /** Asks for a link, filling in one you've copied. */
    public static void askForLink(Activity a) {
        String copied = "";
        ClipboardManager cm = (ClipboardManager) a.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null && cm.getPrimaryClip() != null && cm.getPrimaryClip().getItemCount() > 0) {
            copied = findUrl(cm.getPrimaryClip().getItemAt(0).coerceToText(a));
        }
        LinearLayout form = Ui.form(a);
        EditText url = Ui.field(form, "Recipe web address", copied, InputType.TYPE_TEXT_VARIATION_URI | InputType.TYPE_CLASS_TEXT);
        new MaterialAlertDialogBuilder(a)
                .setTitle("Add from a web link")
                .setMessage("Tip: in your browser you can also tap Share → Yorke's Kitchen.")
                .setView(form)
                .setPositiveButton("Get recipe", (d, w) -> fetch(a, findUrl(Ui.text(url))))
                .setNegativeButton("Cancel", null)
                .show();
    }

    public static void fetch(Activity a, String url) {
        if (url.isEmpty()) {
            Ui.toast(a, "That doesn't look like a web address");
            return;
        }
        AlertDialog busy = new MaterialAlertDialogBuilder(a)
                .setMessage("Reading the recipe…")
                .setCancelable(false)
                .show();
        WORK.execute(() -> {
            RecipeWebParser.Imported im = null;
            String error = null;
            try {
                String html = download(url);
                im = RecipeWebParser.fromHtml(html, url, Store.get(a).settings);
                if (im == null) error = "Couldn't find a recipe on that page.";
            } catch (Exception e) {
                error = "Couldn't open that page. Check you're online.";
            }
            RecipeWebParser.Imported result = im;
            String err = error;
            MAIN.post(() -> {
                busy.dismiss();
                if (a.isFinishing()) return;
                if (result == null) {
                    new MaterialAlertDialogBuilder(a)
                            .setTitle("No recipe found")
                            .setMessage(err + "\n\nSome sites (like members-only pages) need you to be signed in. "
                                    + "Try finding it with Add recipe → Browse recipe sites, or take a photo of the recipe instead.")
                            .setPositiveButton("OK", null)
                            .show();
                    return;
                }
                open(a, result);
            });
        });
    }

    /** Fetches the recipe's picture, then opens the form to check and save it. */
    public static void open(Activity a, RecipeWebParser.Imported im) {
        WORK.execute(() -> {
            String pic = im.imageUrl.isEmpty() ? "" : downloadPicture(a, im.imageUrl, im.recipe.id);
            MAIN.post(() -> {
                if (a.isFinishing()) return;
                a.startActivity(new Intent(a, RecipeEditActivity.class)
                        .putExtra(RecipeEditActivity.EXTRA_IMPORT, Json.write(Codec.recipeJson(im.recipe)))
                        .putExtra(RecipeEditActivity.EXTRA_IMPORT_PHOTO, pic));
            });
        });
    }

    private static String download(String url) throws Exception {
        HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
        con.setInstanceFollowRedirects(true);
        con.setConnectTimeout(10000);
        con.setReadTimeout(15000);
        // some sites only serve the full page to normal browsers
        con.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 "
                + "(KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36");
        con.setRequestProperty("Accept", "text/html,application/xhtml+xml");
        con.setRequestProperty("Accept-Language", "en-GB,en;q=0.9");
        try (InputStream in = con.getInputStream()) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[16 * 1024];
            int n;
            while ((n = in.read(buf)) > 0 && out.size() < 4_000_000) out.write(buf, 0, n);
            return new String(out.toByteArray(), java.nio.charset.StandardCharsets.UTF_8);
        }
    }

    /** Saves the page's picture as the dish photo. Returns its path, or "". */
    private static String downloadPicture(Context c, String url, String recipeId) {
        try {
            HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
            con.setInstanceFollowRedirects(true);
            con.setConnectTimeout(10000);
            con.setReadTimeout(15000);
            File out = Photos.newFile(c, recipeId + "-dish");
            try (InputStream in = con.getInputStream(); OutputStream os = new FileOutputStream(out)) {
                byte[] buf = new byte[16 * 1024];
                int n;
                long total = 0;
                while ((n = in.read(buf)) > 0) {
                    os.write(buf, 0, n);
                    total += n;
                    if (total > 8_000_000) break;
                }
            }
            if (Photos.load(out.getAbsolutePath(), 64) == null) { // not a picture we can show
                out.delete();
                return "";
            }
            return out.getAbsolutePath();
        } catch (Exception e) {
            return "";
        }
    }
}
