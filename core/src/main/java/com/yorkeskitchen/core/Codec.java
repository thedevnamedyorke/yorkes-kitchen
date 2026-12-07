package com.yorkeskitchen.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Turns {@link KitchenData} into JSON and back. The same format is used for the
 * app's own save file and for export files, so an export is just a copy.
 */
public final class Codec {
    public static final String APP = "yorkes-kitchen";
    public static final String KIND_SETTINGS = "settings";
    public static final String KIND_EVERYTHING = "everything";
    public static final String KIND_RECIPE = "recipe";

    private Codec() {}

    // ---------- whole file ----------

    public static String toJson(KitchenData d) {
        Map<String, Object> m = envelope(KIND_EVERYTHING);
        m.put("settings", settings(d.settings));
        List<Object> recipes = new ArrayList<>();
        for (Recipe r : d.recipes) recipes.add(recipe(r));
        m.put("recipes", recipes);
        if (d.plan != null) m.put("plan", plan(d.plan));
        List<Object> history = new ArrayList<>();
        for (HistoryEntry h : d.history) history.add(history(h));
        m.put("history", history);
        List<Object> pantry = new ArrayList<>();
        for (PantryItem p : d.pantry) pantry.add(pantry(p));
        m.put("pantry", pantry);
        List<Object> prepared = new ArrayList<>();
        for (PreparedMeal p : d.prepared) prepared.add(prepared(p));
        m.put("prepared", prepared);
        m.put("shoppingTicked", new ArrayList<>(d.shoppingTicked));
        m.put("priceOverrides", overrides(d.priceOverrides));
        return Json.write(m);
    }

    public static List<Object> overrides(Map<String, PriceOverride> map) {
        List<Object> out = new ArrayList<>();
        for (PriceOverride o : map.values()) {
            Map<String, Object> om = new LinkedHashMap<>();
            om.put("ingredient", o.ingredient);
            om.put("product", o.product);
            om.put("pence", o.pence);
            om.put("pack", o.pack);
            om.put("ignore", o.ignore);
            out.add(om);
        }
        return out;
    }

    static Map<String, PriceOverride> overridesFrom(Object list) {
        Map<String, PriceOverride> out = new LinkedHashMap<>();
        for (Object x : Json.arr(list)) {
            Map<String, Object> om = Json.obj(x);
            PriceOverride o = new PriceOverride();
            o.ingredient = Json.str(om, "ingredient", "");
            o.product = Json.str(om, "product", "");
            o.pence = Json.integer(om, "pence", 0);
            o.pack = Json.str(om, "pack", "");
            o.ignore = Json.bool(om, "ignore", false);
            if (!o.ingredient.isEmpty()) out.put(o.ingredient, o);
        }
        return out;
    }

    /** Reads a whole file or a settings-only file. Throws IllegalArgumentException if it isn't ours. */
    public static KitchenData fromJson(String json) {
        Map<String, Object> m = Json.obj(Json.parse(json));
        checkEnvelope(m);
        KitchenData d = new KitchenData();
        d.settings = settingsFrom(Json.obj(m.get("settings")));
        for (Object o : Json.arr(m.get("recipes"))) d.recipes.add(recipeFrom(Json.obj(o)));
        if (m.get("plan") != null) d.plan = planFrom(Json.obj(m.get("plan")));
        for (Object o : Json.arr(m.get("history"))) d.history.add(historyFrom(Json.obj(o)));
        for (Object o : Json.arr(m.get("pantry"))) d.pantry.add(pantryFrom(Json.obj(o)));
        for (Object o : Json.arr(m.get("prepared"))) d.prepared.add(preparedFrom(Json.obj(o)));
        d.shoppingTicked.addAll(Json.strings(m, "shoppingTicked"));
        d.priceOverrides = overridesFrom(m.get("priceOverrides"));
        return d;
    }

    /** "settings" or "everything". */
    public static String kindOf(String json) {
        Map<String, Object> m = Json.obj(Json.parse(json));
        checkEnvelope(m);
        return Json.str(m, "kind", KIND_EVERYTHING);
    }

    public static String settingsToJson(Settings s) {
        Map<String, Object> m = envelope(KIND_SETTINGS);
        m.put("settings", settings(s));
        return Json.write(m);
    }

    /**
     * Adds incoming recipes, history, pantry and prepared meals that aren't already
     * in {@code target} (matched by id), and takes the incoming settings.
     * Nothing already on this phone is removed.
     */
    public static void merge(KitchenData target, KitchenData incoming) {
        target.settings = incoming.settings;
        for (Recipe r : incoming.recipes) {
            if (target.recipe(r.id) == null) target.recipes.add(r);
        }
        for (HistoryEntry h : incoming.history) {
            boolean found = false;
            for (HistoryEntry x : target.history) if (x.id.equals(h.id)) { found = true; break; }
            if (!found) target.history.add(h);
        }
        for (PantryItem p : incoming.pantry) {
            boolean found = false;
            for (PantryItem x : target.pantry) if (x.id.equals(p.id)) { found = true; break; }
            if (!found) target.pantry.add(p);
        }
        for (PreparedMeal p : incoming.prepared) {
            boolean found = false;
            for (PreparedMeal x : target.prepared) if (x.id.equals(p.id)) { found = true; break; }
            if (!found) target.prepared.add(p);
        }
        if (target.plan == null) target.plan = incoming.plan;
        for (Map.Entry<String, PriceOverride> e : incoming.priceOverrides.entrySet()) {
            target.priceOverrides.putIfAbsent(e.getKey(), e.getValue());
        }
    }

    private static Map<String, Object> envelope(String kind) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("app", APP);
        m.put("format", KitchenData.FORMAT_VERSION);
        m.put("kind", kind);
        return m;
    }

    private static void checkEnvelope(Map<String, Object> m) {
        if (!APP.equals(Json.str(m, "app", ""))) {
            throw new IllegalArgumentException("This isn't a Yorke's Kitchen file");
        }
        if (Json.integer(m, "format", 0) > KitchenData.FORMAT_VERSION) {
            throw new IllegalArgumentException("This file is from a newer version of the app. Update the app first.");
        }
    }

    // ---------- settings ----------

    static Map<String, Object> settings(Settings s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("cuisines", s.cuisines);
        m.put("proteins", s.proteins);
        m.put("timeChoices", s.timeChoices);
        m.put("pantryLocations", s.pantryLocations);
        m.put("staples", s.staples);
        m.put("householdSize", s.householdSize);
        m.put("maxMealsPerWeek", s.maxMealsPerWeek);
        m.put("defaultMealsPerWeek", s.defaultMealsPerWeek);
        m.put("avoidRepeatDays", s.avoidRepeatDays);
        m.put("showOwnedOnShoppingList", s.showOwnedOnShoppingList);
        m.put("shoppingListHeader", s.shoppingListHeader);
        return m;
    }

    static Settings settingsFrom(Map<String, Object> m) {
        Settings s = new Settings();
        if (m.containsKey("cuisines")) s.cuisines = Json.strings(m, "cuisines");
        if (m.containsKey("proteins")) s.proteins = Json.strings(m, "proteins");
        if (m.containsKey("timeChoices")) {
            List<Integer> times = new ArrayList<>();
            for (Object o : Json.arr(m.get("timeChoices"))) {
                if (o instanceof Number) times.add(((Number) o).intValue());
            }
            s.timeChoices = times;
        }
        if (m.containsKey("pantryLocations")) s.pantryLocations = Json.strings(m, "pantryLocations");
        if (m.containsKey("staples")) s.staples = Json.strings(m, "staples");
        s.householdSize = Json.integer(m, "householdSize", s.householdSize);
        s.maxMealsPerWeek = Json.integer(m, "maxMealsPerWeek", s.maxMealsPerWeek);
        s.defaultMealsPerWeek = Json.integer(m, "defaultMealsPerWeek", s.defaultMealsPerWeek);
        s.avoidRepeatDays = Json.integer(m, "avoidRepeatDays", s.avoidRepeatDays);
        s.showOwnedOnShoppingList = Json.bool(m, "showOwnedOnShoppingList", s.showOwnedOnShoppingList);
        s.shoppingListHeader = Json.str(m, "shoppingListHeader", s.shoppingListHeader);
        return s;
    }

    // ---------- recipes ----------

    /** A single recipe to send to someone else's Yorke's Kitchen. Photos aren't included. */
    public static String recipeFile(Recipe r) {
        Recipe shared = r.copy();
        shared.photoPath = "";
        shared.extraPhotos.clear();
        shared.dishPhotoPath = "";
        shared.rating = 0;
        shared.favourite = false;
        Map<String, Object> m = envelope(KIND_RECIPE);
        m.put("recipe", recipe(shared));
        return Json.write(m);
    }

    /** The recipe in a file made by recipeFile. Throws IllegalArgumentException if it isn't one. */
    public static Recipe recipeFromFile(String json) {
        Map<String, Object> m = Json.obj(Json.parse(json));
        checkEnvelope(m);
        if (!KIND_RECIPE.equals(Json.str(m, "kind", ""))) throw new IllegalArgumentException("This file isn't a recipe");
        return recipeFrom(Json.obj(m.get("recipe")));
    }

    /** One recipe as JSON (to pass between screens, or to send to someone). */
    public static Map<String, Object> recipeJson(Recipe r) {
        return recipe(r);
    }

    public static Recipe recipeFromJson(String json) {
        return recipeFrom(Json.obj(Json.parse(json)));
    }

    static Map<String, Object> recipe(Recipe r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", r.id);
        m.put("name", r.name);
        m.put("cuisine", r.cuisine);
        m.put("protein", r.protein);
        m.put("prepMinutes", r.prepMinutes);
        m.put("cookMinutes", r.cookMinutes);
        m.put("serves", r.serves);
        List<Object> ings = new ArrayList<>();
        for (Ingredient i : r.ingredients) {
            Map<String, Object> im = new LinkedHashMap<>();
            im.put("text", i.text);
            im.put("quantity", i.quantity);
            im.put("unit", i.unit);
            im.put("name", i.name);
            im.put("note", i.note);
            im.put("foodType", i.foodType);
            ings.add(im);
        }
        m.put("ingredients", ings);
        m.put("method", r.method);
        m.put("notes", r.notes);
        m.put("photoPath", r.photoPath);
        m.put("extraPhotos", r.extraPhotos);
        m.put("dishPhotoPath", r.dishPhotoPath);
        m.put("rating", r.rating);
        m.put("favourite", r.favourite);
        if (!r.checked) m.put("checked", false); // older files have no "checked": they're checked
        if (!r.aiStatus.isEmpty()) m.put("aiStatus", r.aiStatus);
        if (!r.aiResult.isEmpty()) m.put("aiResult", r.aiResult);
        m.put("createdAt", r.createdAt);
        m.put("collections", r.collections);
        m.put("sourceUrl", r.sourceUrl);
        return m;
    }

    static Recipe recipeFrom(Map<String, Object> m) {
        Recipe r = new Recipe();
        r.id = Json.str(m, "id", r.id);
        r.name = Json.str(m, "name", "");
        r.cuisine = Json.str(m, "cuisine", "");
        r.protein = Json.str(m, "protein", "");
        r.prepMinutes = Json.integer(m, "prepMinutes", 0);
        r.cookMinutes = Json.integer(m, "cookMinutes", 0);
        r.serves = Json.integer(m, "serves", 0);
        for (Object o : Json.arr(m.get("ingredients"))) {
            Map<String, Object> im = Json.obj(o);
            Ingredient i = new Ingredient();
            i.text = Json.str(im, "text", "");
            i.quantity = Json.dbl(im, "quantity");
            i.unit = Json.str(im, "unit", "");
            i.name = Json.str(im, "name", "");
            i.note = Json.str(im, "note", "");
            if (i.name.isEmpty() && !i.text.isEmpty()) i = IngredientParser.parse(i.text);
            i.foodType = Json.str(im, "foodType", "");
            r.ingredients.add(i);
        }
        r.method = Json.strings(m, "method");
        r.notes = Json.str(m, "notes", "");
        // Older versions had a syns field; it now lives in the notes
        Double oldSyns = Json.dbl(m, "syns");
        if (oldSyns != null && !r.notes.toLowerCase(java.util.Locale.ROOT).contains("syn")) {
            String v = oldSyns == Math.rint(oldSyns) ? String.valueOf(oldSyns.intValue()) : String.valueOf(oldSyns);
            r.notes = (r.notes.isEmpty() ? "" : r.notes + "\n") + "Syns: " + v;
        }
        r.photoPath = Json.str(m, "photoPath", "");
        r.extraPhotos = Json.strings(m, "extraPhotos");
        r.dishPhotoPath = Json.str(m, "dishPhotoPath", "");
        r.rating = Json.integer(m, "rating", 0);
        r.favourite = Json.bool(m, "favourite", false);
        r.checked = Json.bool(m, "checked", true);
        r.aiStatus = Json.str(m, "aiStatus", "");
        r.aiResult = Json.str(m, "aiResult", "");
        r.createdAt = Json.lng(m, "createdAt", System.currentTimeMillis());
        r.collections = Json.strings(m, "collections");
        r.sourceUrl = Json.str(m, "sourceUrl", "");
        return r;
    }

    // ---------- plan, history, pantry ----------

    static Map<String, Object> plan(WeekPlan p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("createdOn", p.createdOn);
        List<Object> meals = new ArrayList<>();
        for (PlannedMeal pm : p.meals) {
            Map<String, Object> mm = new LinkedHashMap<>();
            mm.put("recipeId", pm.recipeId);
            mm.put("cookedOn", pm.cookedOn);
            mm.put("day", pm.day);
            mm.put("people", pm.people);
            mm.put("doubleBatch", pm.doubleBatch);
            meals.add(mm);
        }
        m.put("meals", meals);
        return m;
    }

    static WeekPlan planFrom(Map<String, Object> m) {
        WeekPlan p = new WeekPlan();
        p.createdOn = Json.str(m, "createdOn", "");
        for (Object o : Json.arr(m.get("meals"))) {
            Map<String, Object> mm = Json.obj(o);
            PlannedMeal pm = new PlannedMeal(Json.str(mm, "recipeId", ""));
            pm.cookedOn = Json.str(mm, "cookedOn", "");
            pm.day = Json.str(mm, "day", "");
            pm.people = Json.integer(mm, "people", 0);
            pm.doubleBatch = Json.bool(mm, "doubleBatch", false);
            p.meals.add(pm);
        }
        return p;
    }

    static Map<String, Object> history(HistoryEntry h) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", h.id);
        m.put("recipeId", h.recipeId);
        m.put("recipeName", h.recipeName);
        m.put("date", h.date);
        m.put("rating", h.rating);
        m.put("note", h.note);
        return m;
    }

    static HistoryEntry historyFrom(Map<String, Object> m) {
        HistoryEntry h = new HistoryEntry();
        h.id = Json.str(m, "id", h.id);
        h.recipeId = Json.str(m, "recipeId", "");
        h.recipeName = Json.str(m, "recipeName", "");
        h.date = Json.str(m, "date", "");
        h.rating = Json.integer(m, "rating", 0);
        h.note = Json.str(m, "note", "");
        return h;
    }

    static Map<String, Object> pantry(PantryItem p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", p.id);
        m.put("name", p.name);
        m.put("location", p.location);
        m.put("amount", p.amount);
        m.put("addedOn", p.addedOn);
        return m;
    }

    static PantryItem pantryFrom(Map<String, Object> m) {
        PantryItem p = new PantryItem();
        p.id = Json.str(m, "id", p.id);
        p.name = Json.str(m, "name", "");
        p.location = Json.str(m, "location", "Fridge");
        p.amount = Json.str(m, "amount", "");
        p.addedOn = Json.str(m, "addedOn", "");
        return p;
    }

    static Map<String, Object> prepared(PreparedMeal p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", p.id);
        m.put("name", p.name);
        m.put("location", p.location);
        m.put("portions", p.portions);
        m.put("madeOn", p.madeOn);
        m.put("recipeId", p.recipeId);
        return m;
    }

    static PreparedMeal preparedFrom(Map<String, Object> m) {
        PreparedMeal p = new PreparedMeal();
        p.id = Json.str(m, "id", p.id);
        p.name = Json.str(m, "name", "");
        p.location = Json.str(m, "location", "Freezer");
        p.portions = Json.integer(m, "portions", 1);
        p.madeOn = Json.str(m, "madeOn", "");
        p.recipeId = Json.str(m, "recipeId", "");
        return p;
    }
}
