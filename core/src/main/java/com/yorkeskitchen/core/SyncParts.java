package com.yorkeskitchen.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * Splits {@link KitchenData} into small pieces for syncing, one per recipe,
 * history entry, kitchen item and ready meal. In "state": "main" holds settings and
 * price fixes, "plan" the week's plan, and each ticked shopping item is its own
 * "tick-..." piece. Only pieces that changed are sent, so two people editing
 * different things at once (or both ticking the shopping list) don't overwrite
 * each other. If both change the same piece, the last save wins.
 */
public final class SyncParts {
    public static final String RECIPES = "recipes";
    public static final String HISTORY = "history";
    public static final String PANTRY = "pantry";
    public static final String PREPARED = "prepared";
    public static final String STATE = "state";
    public static final String STATE_ID = "main";
    public static final String PLAN_ID = "plan";
    public static final String TICK = "tick-";
    public static final List<String> COLLECTIONS =
            Arrays.asList(RECIPES, HISTORY, PANTRY, PREPARED, STATE);

    private SyncParts() {}

    /** collection -> id -> JSON */
    public static Map<String, Map<String, String>> split(KitchenData d) {
        Map<String, Map<String, String>> out = new LinkedHashMap<>();
        Map<String, String> recipes = new LinkedHashMap<>();
        for (Recipe r : d.recipes) {
            // photos live on the phone that took them, so their paths aren't shared
            Recipe shared = r.copy();
            shared.photoPath = "";
            shared.extraPhotos.clear();
            shared.dishPhotoPath = "";
            recipes.put(r.id, Json.write(Codec.recipe(shared)));
        }
        out.put(RECIPES, recipes);
        Map<String, String> history = new LinkedHashMap<>();
        for (HistoryEntry h : d.history) history.put(h.id, Json.write(Codec.history(h)));
        out.put(HISTORY, history);
        Map<String, String> pantry = new LinkedHashMap<>();
        for (PantryItem p : d.pantry) pantry.put(p.id, Json.write(Codec.pantry(p)));
        out.put(PANTRY, pantry);
        Map<String, String> prepared = new LinkedHashMap<>();
        for (PreparedMeal p : d.prepared) prepared.put(p.id, Json.write(Codec.prepared(p)));
        out.put(PREPARED, prepared);
        Map<String, String> state = new LinkedHashMap<>();
        state.put(STATE_ID, stateJson(d));
        if (d.plan != null) state.put(PLAN_ID, Json.write(Codec.plan(d.plan)));
        for (String key : d.shoppingTicked) state.put(TICK + key, "true");
        out.put(STATE, state);
        return out;
    }

    static String stateJson(KitchenData d) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("settings", Codec.settings(d.settings));
        m.put("priceOverrides", Codec.overrides(d.priceOverrides));
        return Json.write(m);
    }

    /** Applies one piece from the other phone. {@code json == null} means it was deleted there. */
    public static void apply(KitchenData d, String collection, String id, String json) {
        switch (collection) {
            case RECIPES: {
                Recipe old = d.recipe(id);
                d.recipes.removeIf(r -> r.id.equals(id));
                if (json != null) {
                    Recipe r = Codec.recipeFrom(Json.obj(Json.parse(json)));
                    r.id = id;
                    if (old != null) { // keep this phone's own photos
                        r.photoPath = old.photoPath;
                        r.extraPhotos = new ArrayList<>(old.extraPhotos);
                        r.dishPhotoPath = old.dishPhotoPath;
                    }
                    d.recipes.add(r);
                }
                break;
            }
            case HISTORY: {
                d.history.removeIf(h -> h.id.equals(id));
                if (json != null) {
                    HistoryEntry h = Codec.historyFrom(Json.obj(Json.parse(json)));
                    h.id = id;
                    d.history.add(h);
                }
                break;
            }
            case PANTRY: {
                d.pantry.removeIf(p -> p.id.equals(id));
                if (json != null) {
                    PantryItem p = Codec.pantryFrom(Json.obj(Json.parse(json)));
                    p.id = id;
                    d.pantry.add(p);
                }
                break;
            }
            case PREPARED: {
                d.prepared.removeIf(p -> p.id.equals(id));
                if (json != null) {
                    PreparedMeal p = Codec.preparedFrom(Json.obj(Json.parse(json)));
                    p.id = id;
                    d.prepared.add(p);
                }
                break;
            }
            case STATE: {
                if (id.startsWith(TICK)) {
                    String key = id.substring(TICK.length());
                    if (json == null) d.shoppingTicked.remove(key); else d.shoppingTicked.add(key);
                    break;
                }
                if (PLAN_ID.equals(id)) {
                    d.plan = json == null ? null : Codec.planFrom(Json.obj(Json.parse(json)));
                    break;
                }
                // only "main" holds settings: anything else is from a newer version, so leave it
                if (json == null || !STATE_ID.equals(id)) break;
                Map<String, Object> m = Json.obj(Json.parse(json));
                d.settings = Codec.settingsFrom(Json.obj(m.get("settings")));
                d.priceOverrides = Codec.overridesFrom(m.get("priceOverrides"));
                // older versions kept the plan and ticks in here
                if (m.containsKey("plan")) d.plan = Codec.planFrom(Json.obj(m.get("plan")));
                if (m.containsKey("shoppingTicked")) d.shoppingTicked = new LinkedHashSet<>(Json.strings(m, "shoppingTicked"));
                break;
            }
            default:
                // a newer version of the app syncs something this one doesn't know about
                break;
        }
    }
}
