package com.yorkeskitchen;

import android.content.Context;

import com.yorkeskitchen.core.KitchenData;

import java.io.File;

/**
 * Starts the app again on this phone: takes it out of the household first (so nothing
 * is deleted from the other phones), then removes every recipe, photo, plan, history
 * entry, kitchen item and setting kept on this phone. The theme and update settings stay.
 */
public final class Reset {
    private Reset() {}

    public static void everything(Context c) {
        Store.endDemo(c); // reset your own kitchen, not the demo one
        Sync.get(c).leave(); // first, so the empty kitchen isn't sent to the old household
        File photos = new File(c.getFilesDir(), "photos");
        File[] files = photos.listFiles();
        if (files != null) for (File f : files) f.delete();
        Store.replace(c, new KitchenData());
        Sync.get(c).changed();
    }
}
