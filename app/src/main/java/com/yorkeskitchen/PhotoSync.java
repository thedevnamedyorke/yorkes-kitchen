package com.yorkeskitchen;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.util.Base64;
import android.util.Log;

import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentChange;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.QuerySnapshot;
import com.yorkeskitchen.core.Json;
import com.yorkeskitchen.core.KitchenData;
import com.yorkeskitchen.core.Recipe;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Shares recipe photos (the dish and the scanned pages) with the household, free,
 * through Firestore rather than paid file storage. Each photo is shrunk to a few
 * hundred KB and stored as text in "photodata/{id}"; a tiny entry in "photos/{id}"
 * says which recipe it belongs to and a fingerprint (hash), so phones only fetch
 * photos they don't already have.
 *
 * ids: "{recipeId}-dish", "{recipeId}-page0", "{recipeId}-page1", ...
 */
final class PhotoSync {
    private static final String TAG = "PhotoSync";
    private static final ExecutorService WORK = Executors.newSingleThreadExecutor();

    private final Context app;
    private final Sync sync;
    /** Photos whose recipe hasn't arrived yet: id -> {recipeId, hash}. */
    private final Map<String, String[]> waiting = new HashMap<>();

    PhotoSync(Context app, Sync sync) {
        this.app = app;
        this.sync = sync;
    }

    /** What we've sent or received: id -> "fileName|hash". */
    private SharedPreferences known() {
        return app.getSharedPreferences("photosync-" + sync.code(), Context.MODE_PRIVATE);
    }

    private CollectionReference index() { return sync.collection("photos"); }

    private CollectionReference data() { return sync.collection("photodata"); }

    /** This phone's photos: id -> local file. */
    /** Every photo the recipes mention (some may be missing from the phone). */
    private static Map<String, File> listed(KitchenData d) {
        Map<String, File> out = new LinkedHashMap<>();
        for (Recipe r : d.recipes) {
            if (!r.dishPhotoPath.isEmpty()) out.put(r.id + "-dish", new File(r.dishPhotoPath));
            int n = 0;
            for (String p : r.pagePhotos()) out.put(r.id + "-page" + n++, new File(p));
        }
        return out;
    }

    // ---------- sending ----------

    /** Uploads new or changed photos and removes deleted ones. Runs in the background. */
    void push(KitchenData d) {
        // only the list of photos is made here; checking the files are there is done in
        // the background (it reads the phone's storage, too slow to do on every save)
        Map<String, File> listed = listed(d);
        Map<String, String> recipeOf = new HashMap<>();
        for (Recipe r : d.recipes) {
            recipeOf.put(r.id + "-dish", r.id);
            for (int n = 0; n < r.pagePhotos().size(); n++) recipeOf.put(r.id + "-page" + n, r.id);
        }
        WORK.execute(() -> {
            Map<String, File> mine = new LinkedHashMap<>(listed);
            mine.values().removeIf(f -> !f.exists());
            SharedPreferences known = known();
            for (Map.Entry<String, File> e : mine.entrySet()) {
                String id = e.getKey();
                String was = known.getString(id, "");
                if (was.startsWith(e.getValue().getName() + "|")) continue; // already shared
                byte[] jpeg = shrink(e.getValue(), id.endsWith("-dish") ? 1080 : 1600);
                if (jpeg == null) continue;
                String hash = hash(jpeg);
                known.edit().putString(id, e.getValue().getName() + "|" + hash).apply();

                Map<String, Object> dataDoc = new HashMap<>();
                dataDoc.put("json", Base64.encodeToString(jpeg, Base64.NO_WRAP));
                dataDoc.put("updatedAt", FieldValue.serverTimestamp());
                Map<String, Object> info = new LinkedHashMap<>();
                info.put("recipeId", recipeOf.get(id));
                info.put("hash", hash);
                Map<String, Object> indexDoc = new HashMap<>();
                indexDoc.put("json", Json.write(info));
                indexDoc.put("updatedAt", FieldValue.serverTimestamp());
                // the photo first, then the entry that tells other phones to fetch it
                data().document(id).set(dataDoc)
                        .addOnSuccessListener(v -> index().document(id).set(indexDoc))
                        .addOnFailureListener(err -> {
                            Log.w(TAG, "Photo upload failed: " + id, err);
                            DeviceReport.problem(app, "Photo upload", "Couldn't upload photo " + id, err);
                            known.edit().remove(id).apply(); // try again next time
                        });
            }
            // photos removed on this phone
            for (String id : new HashSet<>(known.getAll().keySet())) {
                if (mine.containsKey(id)) continue;
                known.edit().remove(id).apply();
                index().document(id).delete();
                data().document(id).delete();
            }
        });
    }

    /** Smaller JPEG for sharing, under ~600 KB so it fits in one Firestore document. */
    private static byte[] shrink(File f, int maxPx) {
        Bitmap b = Photos.load(f.getAbsolutePath(), maxPx);
        if (b == null) return null;
        int quality = 80;
        while (true) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            b.compress(Bitmap.CompressFormat.JPEG, quality, out);
            if (out.size() < 600_000 || quality <= 35) return out.size() < 690_000 ? out.toByteArray() : null;
            quality -= 10;
        }
    }

    private static String hash(byte[] bytes) {
        try {
            byte[] h = MessageDigest.getInstance("SHA-1").digest(bytes);
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 6; i++) sb.append(String.format("%02x", h[i]));
            return sb.toString();
        } catch (Exception e) {
            return String.valueOf(bytes.length);
        }
    }

    // ---------- receiving ----------

    /** Called with changes to the photos index. Fetches photos we don't have yet. */
    void received(QuerySnapshot snap) {
        for (DocumentChange change : snap.getDocumentChanges()) {
            if (change.getDocument().getMetadata().hasPendingWrites()) continue;
            String id = change.getDocument().getId();
            if (change.getType() == DocumentChange.Type.REMOVED) {
                WORK.execute(() -> removeLocal(id));
                continue;
            }
            String json = change.getDocument().getString("json");
            if (json == null) continue;
            Map<String, Object> info = Json.obj(Json.parse(json));
            String recipeId = Json.str(info, "recipeId", "");
            String hash = Json.str(info, "hash", "");
            if (known().getString(id, "").endsWith("|" + hash)) continue; // we have this one
            if (Store.get(app).recipe(recipeId) == null) {
                waiting.put(id, new String[]{recipeId, hash}); // fetch once the recipe arrives
                continue;
            }
            fetch(id, recipeId, hash);
        }
    }

    /** Call after recipes arrive from another phone. */
    void recipesArrived() {
        for (Map.Entry<String, String[]> e : new HashMap<>(waiting).entrySet()) {
            if (Store.get(app).recipe(e.getValue()[0]) == null) continue;
            waiting.remove(e.getKey());
            fetch(e.getKey(), e.getValue()[0], e.getValue()[1]);
        }
    }

    private void fetch(String id, String recipeId, String hash) {
        data().document(id).get().addOnSuccessListener(doc -> {
            String b64 = doc.getString("json");
            if (b64 != null) WORK.execute(() -> saveLocal(id, recipeId, hash, b64));
        });
    }

    private void saveLocal(String id, String recipeId, String hash, String b64) {
        try {
            byte[] jpeg = Base64.decode(b64, Base64.DEFAULT);
            File dir = new File(app.getFilesDir(), "photos");
            dir.mkdirs();
            File out = new File(dir, id + "-" + hash + ".jpg");
            try (FileOutputStream os = new FileOutputStream(out)) {
                os.write(jpeg);
            }
            known().edit().putString(id, out.getName() + "|" + hash).apply();
            Sync.runOnMain(() -> {
                KitchenData d = Store.get(app);
                Recipe r = d.recipe(recipeId);
                if (r == null) return;
                setPath(r, id, out.getAbsolutePath());
                Store.saveLocal(app);
                sync.changed();
            });
        } catch (Exception e) {
            Log.w(TAG, "Couldn't save photo " + id, e);
        }
    }

    private void removeLocal(String id) {
        String was = known().getString(id, "");
        known().edit().remove(id).apply();
        if (was.isEmpty()) return;
        String file = was.substring(0, was.indexOf('|'));
        Sync.runOnMain(() -> {
            KitchenData d = Store.get(app);
            for (Recipe r : d.recipes) {
                if (r.dishPhotoPath.endsWith("/" + file)) r.dishPhotoPath = "";
                if (r.photoPath.endsWith("/" + file)) r.photoPath = "";
                r.extraPhotos.removeIf(p -> p.endsWith("/" + file));
            }
            Photos.delete(new File(new File(app.getFilesDir(), "photos"), file).getAbsolutePath());
            Store.saveLocal(app);
            sync.changed();
        });
    }

    /** Puts a received photo in the right place on the recipe, replacing the old one. */
    private static void setPath(Recipe r, String id, String path) {
        if (id.endsWith("-dish")) {
            if (!r.dishPhotoPath.equals(path)) Photos.delete(r.dishPhotoPath);
            r.dishPhotoPath = path;
            return;
        }
        int n = Integer.parseInt(id.substring(id.lastIndexOf("-page") + 5));
        if (n == 0) {
            if (!r.photoPath.equals(path)) Photos.delete(r.photoPath);
            r.photoPath = path;
        } else {
            while (r.extraPhotos.size() < n) r.extraPhotos.add("");
            if (r.extraPhotos.size() == n) r.extraPhotos.add(path);
            else {
                Photos.delete(r.extraPhotos.get(n - 1));
                r.extraPhotos.set(n - 1, path);
            }
        }
        r.extraPhotos.removeIf(String::isEmpty);
    }
}
