package com.yorkeskitchen;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/** Keeps a copy of each recipe's photo in the app's private folder. */
public final class Photos {
    private Photos() {}

    /** Copies the picture at {@code uri} to photos/<recipeId>.jpg and returns its path. */
    public static String keepCopy(Context c, Uri uri, String recipeId) throws IOException {
        File dir = new File(c.getFilesDir(), "photos");
        if (!dir.exists() && !dir.mkdirs()) throw new IOException("Couldn't make " + dir);
        File out = new File(dir, recipeId + ".jpg");
        try (InputStream in = c.getContentResolver().openInputStream(uri);
             OutputStream os = new FileOutputStream(out)) {
            if (in == null) throw new IOException("Couldn't open the photo");
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
        }
        return out.getAbsolutePath();
    }

    /** Loads a photo no bigger than {@code maxSize} pixels on its long side, the right way up. */
    public static Bitmap load(String path, int maxSize) {
        if (path == null || path.isEmpty() || !new File(path).exists()) return null;
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, bounds);
        int sample = 1;
        while (Math.max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSize) sample *= 2;
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = sample;
        Bitmap bmp = BitmapFactory.decodeFile(path, opts);
        if (bmp == null) return null;
        try {
            int o = new ExifInterface(path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            int degrees = o == ExifInterface.ORIENTATION_ROTATE_90 ? 90
                    : o == ExifInterface.ORIENTATION_ROTATE_180 ? 180
                    : o == ExifInterface.ORIENTATION_ROTATE_270 ? 270 : 0;
            if (degrees != 0) {
                Matrix m = new Matrix();
                m.postRotate(degrees);
                bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.getWidth(), bmp.getHeight(), m, true);
            }
        } catch (IOException ignored) {
            // show it as it is
        }
        return bmp;
    }

    public static void delete(String path) {
        if (path != null && !path.isEmpty()) new File(path).delete();
    }
}
