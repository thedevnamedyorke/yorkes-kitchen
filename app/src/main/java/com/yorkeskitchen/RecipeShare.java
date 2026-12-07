package com.yorkeskitchen;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;
import android.print.PageRange;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;
import android.print.PrintDocumentInfo;
import android.print.PrintManager;

import androidx.core.content.FileProvider;

import com.yorkeskitchen.core.Codec;
import com.yorkeskitchen.core.Recipe;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

/** Print a recipe card, share it as a PDF or picture, or send the recipe to another Yorke's Kitchen. */
public final class RecipeShare {
    private RecipeShare() {}

    public static void show(Activity a, Recipe r) {
        Sheet.of(a, "Share or print", r.name)
                .action("🖨", "Print a recipe card", "A4, with the picture, ingredients and method", () -> print(a, r))
                .action("📄", "Share the card as a PDF", "Email, WhatsApp, save to Drive", () -> sharePdf(a, r))
                .action("🖼", "Share the card as a picture", "Easiest for messages", () -> sharePng(a, r))
                .action("📲", "Send to someone's Yorke's Kitchen", "They open the file and it's added to theirs",
                        () -> shareRecipeFile(a, r))
                .show();
    }

    private static void sharePdf(Activity a, Recipe r) {
        try {
            send(a, RecipeCard.pdf(a, r), "application/pdf", r.name);
        } catch (Exception e) {
            Ui.toast(a, "Couldn't make the card: " + e.getMessage());
        }
    }

    private static void sharePng(Activity a, Recipe r) {
        try {
            send(a, RecipeCard.png(a, r), "image/png", r.name);
        } catch (Exception e) {
            Ui.toast(a, "Couldn't make the card: " + e.getMessage());
        }
    }

    private static void shareRecipeFile(Activity a, Recipe r) {
        try {
            File f = RecipeCard.shareFile(a, RecipeCard.safeName(r.name) + ".json");
            Store.writeText(f, Codec.recipeFile(r));
            send(a, f, "application/json", r.name + " (Yorke's Kitchen recipe)");
        } catch (Exception e) {
            Ui.toast(a, "Couldn't save the recipe: " + e.getMessage());
        }
    }

    private static void send(Activity a, File f, String type, String subject) {
        Uri uri = FileProvider.getUriForFile(a, a.getPackageName() + ".files", f);
        Intent i = new Intent(Intent.ACTION_SEND)
                .setType(type)
                .putExtra(Intent.EXTRA_STREAM, uri)
                .putExtra(Intent.EXTRA_SUBJECT, subject)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        a.startActivity(Intent.createChooser(i, "Share " + subject));
    }

    /** Opens Android's print screen with the card. */
    private static void print(Activity a, Recipe r) {
        File pdf;
        try {
            pdf = RecipeCard.pdf(a, r);
        } catch (Exception e) {
            Ui.toast(a, "Couldn't make the card: " + e.getMessage());
            return;
        }
        PrintManager pm = (PrintManager) a.getSystemService(Context.PRINT_SERVICE);
        String job = "Yorke's Kitchen - " + r.name;
        pm.print(job, new PrintDocumentAdapter() {
            @Override
            public void onLayout(PrintAttributes old, PrintAttributes now, CancellationSignal cancel,
                                 LayoutResultCallback callback, Bundle extras) {
                if (cancel.isCanceled()) {
                    callback.onLayoutCancelled();
                    return;
                }
                callback.onLayoutFinished(new PrintDocumentInfo.Builder(RecipeCard.safeName(r.name) + ".pdf")
                        .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                        .setPageCount(1)
                        .build(), true);
            }

            @Override
            public void onWrite(PageRange[] pages, ParcelFileDescriptor destination, CancellationSignal cancel,
                                WriteResultCallback callback) {
                try (InputStream in = new FileInputStream(pdf);
                     OutputStream out = new FileOutputStream(destination.getFileDescriptor())) {
                    byte[] buf = new byte[16 * 1024];
                    int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                    callback.onWriteFinished(new PageRange[]{PageRange.ALL_PAGES});
                } catch (Exception e) {
                    callback.onWriteFailed(e.getMessage());
                }
            }
        }, new PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build());
    }
}
