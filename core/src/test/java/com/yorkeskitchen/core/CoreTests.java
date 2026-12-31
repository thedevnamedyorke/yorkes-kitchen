package com.yorkeskitchen.core;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Plain-Java tests, run by tools/test.sh with no downloads. */
public final class CoreTests {
    private static int passed, failed;

    public static void main(String[] args) {
        ingredientLines();
        names();
        recipeFromPhotoText();
        recipeWithoutHeadings();
        shoppingList();
        whatCanIMake();
        planner();
        jsonRoundTrip();
        qrTransfer();
        syncParts();
        householdCodes();
        recipeLook();
        oldSynsMoveToNotes();
        foodTypesAndAisles();
        reminders();
        stats();
        timers();
        pricing();
        priceFixes();
        dishArt();
        bothShopping();
        portionsAndAutoPlan();
        webImport();
        batchTwo();
        slimmingCheck();
        pageText();
        recipeBoxCard();
        cardPhotoLayout();
        jumbledTable();
        ingredientBook();
        claudeCard();
        wizardWishes();
        demoKitchen();
        matchGame();
        photoRecipes();
        devices();
        puddingsAreNotMains();
        suggestions();
        quizGame();
        browseRules();
        recipeAsks();
        sharedIngredients();
        tabbedPage();
        System.out.println(passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }

    static void ingredientLines() {
        Ingredient a = IngredientParser.parse("200g chicken breast, diced");
        eq(200.0, a.quantity, "qty"); eq("g", a.unit, "unit"); eq("chicken breast", a.name, "name"); eq("diced", a.note, "note");

        Ingredient b = IngredientParser.parse("2 x 400g tins chopped tomatoes");
        eq(800.0, b.quantity, "2 x 400g"); eq("g", b.unit, "2x unit"); eq("chopped tomatoes", b.name, "2x name");

        Ingredient c = IngredientParser.parse("1½ tsp smoked paprika");
        eq(1.5, c.quantity, "1½"); eq("tsp", c.unit, "tsp"); eq("smoked paprika", c.name, "paprika");

        Ingredient d = IngredientParser.parse("• 1 onion, finely chopped");
        eq(1.0, d.quantity, "onion qty"); eq("", d.unit, "onion unit"); eq("onion", d.name, "onion");

        Ingredient e = IngredientParser.parse("Salt and freshly ground black pepper");
        eq(null, e.quantity, "no qty"); eq("Salt and freshly ground black pepper", e.name, "salt name");

        Ingredient f = IngredientParser.parse("2-3 garlic cloves, crushed");
        eq(3.0, f.quantity, "range takes the top"); eq("garlic cloves", f.name, "garlic");

        Ingredient g = IngredientParser.parse("3 cloves garlic");
        eq("clove", g.unit, "clove unit"); eq("garlic", g.name, "garlic name");

        Ingredient h = IngredientParser.parse("500g extra lean beef mince (5% fat or less)");
        eq("extra lean beef mince", h.name, "mince"); eq("5% fat or less", h.note, "mince note");

        Ingredient i = IngredientParser.parse("1 tomato");
        eq("tomato", i.name, "'to' range must not eat 'tomato'");

        eq("800g", IngredientParser.formatAmount(800.0, "g"), "format g");
        eq("2 tins", IngredientParser.formatAmount(2.0, "tin"), "format tins");
        eq("½ tsp", IngredientParser.formatAmount(0.5, "tsp"), "format ½");
    }

    static void names() {
        eq("tomato", Names.normalise("Chopped Tomatoes"), "normalise");
        yes(Names.sameThing("chicken", "skinless chicken breasts"), "chicken ~ chicken breast");
        no(Names.sameThing("chicken breast", "chicken thighs"), "breast !~ thigh");
        Settings s = new Settings();
        yes(Names.isStaple("salt and pepper", s.staples), "salt and pepper staple");
        yes(Names.isStaple("Low calorie cooking spray", s.staples), "spray staple");
        no(Names.isStaple("red pepper", s.staples), "red pepper not staple");
    }

    static final String PHOTO = String.join("\n",
            "EXTRA EASY",
            "CHICKEN TIKKA MASALA",
            "Serves 4",
            "Ready in 45 minutes",
            "Prep: 15 mins   Cook: 30 mins",
            "Syns per serving: 1.5",
            "Ingredients",
            "Low calorie cooking spray",
            "1 large onion, finely",
            "chopped",
            "3 garlic cloves, crushed",
            "500g skinless chicken breasts,",
            "cut into chunks",
            "2 tbsp tikka curry powder",
            "400g tin chopped tomatoes",
            "4 tbsp fat free natural yogurt",
            "Salt and pepper",
            "Method",
            "1. Spray a large pan with low calorie cooking",
            "spray and fry the onion for 5 mins until soft.",
            "2. Add the garlic and chicken and cook for 10",
            "mins.",
            "3. Stir in the curry powder and tomatoes, then",
            "simmer for 15 mins. Stir through the yogurt",
            "and season to serve.");

    static void recipeFromPhotoText() {
        Recipe r = RecipeTextParser.parse(PHOTO, new Settings());
        eq("Chicken Tikka Masala", r.name, "title");
        eq(4, r.serves, "serves");
        eq(15, r.prepMinutes, "prep");
        eq(30, r.cookMinutes, "cook");
        eq("Syns per serving: 1.5", r.notes, "syns line kept in the notes as written");
        eq(8, r.ingredients.size(), "ingredient count");
        eq("large onion", r.ingredients.get(1).name, "continuation joined");
        eq("finely chopped", r.ingredients.get(1).note, "continuation note");
        eq("skinless chicken breasts", r.ingredients.get(3).name, "chicken");
        eq(400.0, r.ingredients.get(5).quantity, "tin weight");
        eq("chopped tomatoes", r.ingredients.get(5).name, "tin dropped");
        eq(3, r.method.size(), "steps");
        yes(r.method.get(0).startsWith("Spray a large pan") && r.method.get(0).endsWith("until soft."), "step 1 joined");
        eq("Chicken", r.protein, "protein guess");
        eq("Indian", r.cuisine, "cuisine guess");
    }

    static void recipeWithoutHeadings() {
        String text = String.join("\n",
                "Speedy Beef Chilli",
                "500g lean beef mince",
                "1 red pepper, diced",
                "400g tin kidney beans",
                "Brown the mince in a pan with cooking spray. Add the pepper and cook for 5 minutes.",
                "Stir in the beans, simmer for 20 minutes and serve with rice.");
        Recipe r = RecipeTextParser.parse(text, new Settings());
        eq("Speedy Beef Chilli", r.name, "title without headings");
        eq(3, r.ingredients.size(), "ingredients without headings");
        eq(2, r.method.size(), "method without headings");
        eq("Beef", r.protein, "beef guess");
        eq(0, r.cookMinutes, "'cook for 5 minutes' in method isn't the cook time");
    }

    static KitchenData sampleData() {
        KitchenData d = new KitchenData();
        Recipe a = RecipeTextParser.parse(PHOTO, d.settings);
        a.id = "tikka";
        Recipe b = new Recipe();
        b.id = "bolognese"; b.name = "Spag Bol"; b.cuisine = "Italian"; b.protein = "Beef";
        b.prepMinutes = 10; b.cookMinutes = 40; b.favourite = true; b.rating = 5;
        b.ingredients.add(Ingredient.of("1 onion, chopped"));
        b.ingredients.add(Ingredient.of("1kg chopped tomatoes"));
        b.ingredients.add(Ingredient.of("500g beef mince"));
        b.ingredients.add(Ingredient.of("salt and pepper"));
        Recipe c = new Recipe();
        c.id = "salmon"; c.name = "Lemon Salmon"; c.cuisine = "British"; c.protein = "Fish";
        c.prepMinutes = 5; c.cookMinutes = 15;
        c.ingredients.add(Ingredient.of("2 salmon fillets"));
        c.ingredients.add(Ingredient.of("1 lemon"));
        d.recipes.add(a); d.recipes.add(b); d.recipes.add(c);
        return d;
    }

    static void shoppingList() {
        KitchenData d = sampleData();
        d.plan = new WeekPlan();
        d.plan.meals.add(new PlannedMeal("tikka"));
        d.plan.meals.add(new PlannedMeal("bolognese"));
        PantryItem mince = new PantryItem(); mince.name = "beef mince"; mince.location = "Freezer";
        d.pantry.add(mince);
        d.settings.householdSize = 4; // the tikka serves 4, so no scaling here
        List<ShoppingItem> items = ShoppingList.build(d);
        ShoppingItem tomatoes = find(items, "tomato");
        yes(tomatoes != null, "tomatoes listed");
        if (tomatoes != null) eq("1.4kg", tomatoes.amount, "400g + 1kg added up");
        ShoppingItem onion = find(items, "onion");
        if (onion != null) eq("2", onion.amount, "onions counted");
        no(find(items, "salt pepper") != null, "staples left off");
        ShoppingItem m = find(items, "beef mince");
        yes(m != null && m.owned, "mince marked as owned");
        String text = ShoppingList.toText(items, new java.util.HashSet<>(), "List");
        no(text.contains("mince"), "owned items left off the text");
    }

    static void whatCanIMake() {
        KitchenData d = sampleData();
        PantryItem s = new PantryItem(); s.name = "Salmon fillets"; d.pantry.add(s);
        PantryItem l = new PantryItem(); l.name = "lemons"; d.pantry.add(l);
        List<Kitchen.Suggestion> list = Kitchen.whatCanIMake(d);
        yes(!list.isEmpty(), "has suggestions");
        eq("salmon", list.get(0).recipe.id, "salmon first");
        eq(0, list.get(0).missing.size(), "nothing missing");
        eq(100, list.get(0).percent(), "100%");
    }

    static void planner() {
        KitchenData d = sampleData();
        HistoryEntry h = new HistoryEntry(); h.recipeId = "salmon"; h.date = "2026-12-01"; d.history.add(h);
        LocalDate today = LocalDate.parse("2026-12-06");

        WizardChoices c = new WizardChoices();
        eq(2, Planner.matches(d, c, today).size(), "salmon skipped as cooked recently");
        c.allowRecent = true;
        eq(3, Planner.matches(d, c, today).size(), "allow recent");
        c.novelty = WizardChoices.Novelty.NEW_ONLY;
        eq(2, Planner.matches(d, c, today).size(), "new only");
        c.novelty = WizardChoices.Novelty.COOKED_BEFORE;
        eq(1, Planner.matches(d, c, today).size(), "cooked before");
        c.novelty = WizardChoices.Novelty.EITHER;
        c.proteins.add("beef");
        eq(1, Planner.matches(d, c, today).size(), "protein filter, any case");
        c.proteins.clear();
        c.maxMinutes = 30;
        eq(1, Planner.matches(d, c, today).size(), "time filter");

        List<Recipe> picks = Planner.suggest(d.recipes, 5, new Random(1));
        eq(3, picks.size(), "can't pick more than there are");
        eq(null, Planner.swap(d.recipes, picks, new Random(1)), "nothing left to swap");
    }

    static void jsonRoundTrip() {
        KitchenData d = sampleData();
        d.plan = new WeekPlan(); d.plan.createdOn = "2026-12-06";
        d.plan.meals.add(new PlannedMeal("salmon"));
        d.settings.cuisines.add("Caribbean \"jerk\"");
        d.shoppingTicked.add("onion");
        String json = Codec.toJson(d);
        KitchenData back = Codec.fromJson(json);
        eq(json, Codec.toJson(back), "round trip is lossless");
        eq("everything", Codec.kindOf(json), "kind");
        KitchenData s = Codec.fromJson(Codec.settingsToJson(d.settings));
        eq(0, s.recipes.size(), "settings file has no recipes");
        yes(s.settings.cuisines.contains("Caribbean \"jerk\""), "settings survive");

        KitchenData phone = new KitchenData();
        phone.recipes.add(back.recipes.get(0));
        Codec.merge(phone, back);
        eq(3, phone.recipes.size(), "merge adds missing recipes only");

        boolean threw = false;
        try { Codec.fromJson("{\"app\":\"other\"}"); } catch (IllegalArgumentException e) { threw = true; }
        yes(threw, "foreign file rejected");
    }

    static void qrTransfer() {
        Settings s = new Settings();
        String json = Codec.settingsToJson(s);
        String code = Transfer.pack(json);
        yes(code.length() < Transfer.QR_LIMIT, "settings fit in a QR code (" + code.length() + ")");
        eq(json, Transfer.unpack(code), "QR round trip");
    }

    static void syncParts() {
        KitchenData a = sampleData();
        a.plan = new WeekPlan(); a.plan.createdOn = "2026-12-06";
        a.plan.meals.add(new PlannedMeal("salmon"));
        PantryItem p = new PantryItem(); p.name = "eggs"; a.pantry.add(p);

        // a second phone builds the same kitchen from the pieces
        KitchenData b = new KitchenData();
        for (Map.Entry<String, Map<String, String>> c : SyncParts.split(a).entrySet()) {
            for (Map.Entry<String, String> e : c.getValue().entrySet()) {
                SyncParts.apply(b, c.getKey(), e.getKey(), e.getValue());
            }
        }
        eq(SyncParts.split(a), SyncParts.split(b), "pieces rebuild the same kitchen");

        // editing one recipe changes only that piece
        Map<String, Map<String, String>> before = SyncParts.split(a);
        a.recipe("salmon").rating = 4;
        Map<String, Map<String, String>> after = SyncParts.split(a);
        no(before.get("recipes").get("salmon").equals(after.get("recipes").get("salmon")), "edited recipe changed");
        eq(before.get("recipes").get("tikka"), after.get("recipes").get("tikka"), "other recipe unchanged");

        // photos stay on the phone that took them
        b.recipe("tikka").dishPhotoPath = "/b/dish.jpg";
        a.recipe("tikka").dishPhotoPath = "/a/dish.jpg";
        String piece = SyncParts.split(a).get("recipes").get("tikka");
        no(piece.contains("/a/dish.jpg"), "photo path not shared");
        SyncParts.apply(b, SyncParts.RECIPES, "tikka", piece);
        eq("/b/dish.jpg", b.recipe("tikka").dishPhotoPath, "own photo kept after a sync");

        SyncParts.apply(b, SyncParts.RECIPES, "salmon", null);
        eq(2, b.recipes.size(), "delete from the other phone");
    }

    static void householdCodes() {
        String code = HouseholdCode.newCode();
        yes(code.matches("YK-[2-9A-Z]{4}-[2-9A-Z]{4}"), "code format " + code);
        eq(code, HouseholdCode.normalise(code.toLowerCase().replace("-", " ")), "typed code tidied");
        eq(null, HouseholdCode.normalise("YK-123"), "too short rejected");
    }

    static void foodTypesAndAisles() {
        eq(FoodTypes.SPEED, FoodTypes.guess("red peppers"), "peppers are Speed");
        eq(FoodTypes.FREE, FoodTypes.guess("butter beans"), "butter beans aren't butter");
        eq(FoodTypes.FREE, FoodTypes.guess("fat free natural yogurt"), "fat free yogurt is Free");
        eq(FoodTypes.EXTRA, FoodTypes.guess("reduced fat cheddar"), "cheese is a Healthy Extra");
        eq(FoodTypes.NOT_FREE, FoodTypes.guess("olive oil"), "oil isn't free");
        eq(FoodTypes.SPEED, FoodTypes.guess("chopped tomatoes"), "chopped tomatoes are Speed");
        eq("", FoodTypes.guess("xanthan gum"), "unknown stays unset");
        Ingredient chosen = Ingredient.of("1 onion");
        chosen.foodType = FoodTypes.FREE;
        eq(FoodTypes.FREE, FoodTypes.of(chosen), "your choice beats the guess");

        Recipe tikka = RecipeTextParser.parse(PHOTO, new Settings());
        yes(FoodTypes.speedPercent(tikka, new Settings().staples) > 0, "tikka has some Speed");

        eq(Aisles.VEG, Aisles.of("red onion", ""), "onion in veg");
        eq(Aisles.TINS, Aisles.of("chopped tomatoes", "g"), "chopped tomatoes in tins");
        eq(Aisles.SAUCES, Aisles.of("chicken stock", ""), "stock with sauces, not meat");
        eq(Aisles.FROZEN, Aisles.of("frozen peas", ""), "frozen");
        eq(Aisles.TINS, Aisles.of("sweetcorn", "tin"), "unit tin");

        KitchenData d = sampleData();
        d.plan = new WeekPlan();
        d.plan.meals.add(new PlannedMeal("tikka"));
        d.plan.meals.get(0).day = "2026-12-08";
        List<ShoppingItem> items = ShoppingList.build(d);
        eq(Aisles.VEG, items.get(0).aisle, "list starts with fruit & veg");
        yes(ShoppingList.toText(items, new java.util.HashSet<>(), "").contains("Meat & fish"), "shared text has aisle headings");
        eq("2026-12-08", Codec.fromJson(Codec.toJson(d)).plan.meals.get(0).day, "meal day saved");
    }

    static void reminders() {
        KitchenData d = sampleData();
        d.plan = new WeekPlan();
        PlannedMeal tikka = new PlannedMeal("tikka"); tikka.day = "2026-12-09"; d.plan.meals.add(tikka);
        PlannedMeal bol = new PlannedMeal("bolognese"); bol.day = "2026-12-08"; d.plan.meals.add(bol);
        PantryItem mince = new PantryItem(); mince.name = "beef mince"; mince.location = "Freezer"; d.pantry.add(mince);
        java.time.LocalDateTime now = java.time.LocalDateTime.parse("2026-12-07T12:00");

        Reminders.Due due = Reminders.next(d, Reminders.NIGHT_BEFORE, 20 * 60, now);
        eq("2026-12-07T20:00", due.when.toString(), "night before at 8pm");
        eq("Tomorrow: Spag Bol", due.title, "earliest meal first");
        eq("Take out of the freezer: beef mince.", due.text, "freezer reminder");

        due = Reminders.next(d, Reminders.MORNING, 8 * 60, now);
        eq("2026-12-08T08:00", due.when.toString(), "morning of");
        eq("Tonight: Spag Bol", due.title, "tonight wording");

        bol.cookedOn = "2026-12-07";
        eq("Tomorrow: Chicken Tikka Masala", Reminders.next(d, Reminders.NIGHT_BEFORE, 20 * 60, now).title, "cooked meals skipped");
        eq(null, Reminders.next(d, Reminders.OFF, 20 * 60, now), "off");
    }

    static void stats() {
        KitchenData d = sampleData();
        String[][] cooked = {{"salmon", "2026-12-01", "4"}, {"salmon", "2026-11-24", "5"}, {"bolognese", "2026-11-17", "0"},
                {"bolognese", "2026-10-01", "3"}};
        for (String[] c : cooked) {
            HistoryEntry h = new HistoryEntry();
            h.recipeId = c[0]; h.recipeName = d.recipe(c[0]).name; h.date = c[1]; h.rating = Integer.parseInt(c[2]);
            d.history.add(h);
        }
        Stats s = Stats.of(d, LocalDate.parse("2026-12-07"));
        eq(4, s.totalCooked, "total cooked");
        eq(1, s.cookedThisMonth, "this month");
        eq(2, s.differentRecipes, "different recipes");
        eq(1, s.neverTried, "never tried");
        eq(4.0, s.averageRating, "average of rated only");
        eq("Lemon Salmon", s.topMeals.keySet().iterator().next(), "top meal");
        eq(3, s.weekStreak, "three weeks in a row");
        eq(3, s.bestWeekStreak, "best streak");
    }

    static void timers() {
        eq(20, StepTimers.minutes("Simmer for 15-20 mins until thick."), "range takes the top");
        eq(90, StepTimers.minutes("Cook on low for 1 hour 30, then 90 minutes more"), "longest time");
        eq(0, StepTimers.minutes("Season to taste."), "no time");
    }

    static void pricing() {
        eq(1600.0, Pricing.packAmount("Tesco Chopped Tomatoes 4 x 400G"), "multipack size");
        eq(1000.0, Pricing.packAmount("Brown Onions 1KG"), "kg");
        eq(6, Pricing.packCount("Free Range Eggs 6 Pack"), "pack count");
        eq("£3.40", Pricing.money(340), "pounds");
        eq("85p", Pricing.money(85), "pence");

        java.util.List<Pricing.Price> prices = new java.util.ArrayList<>();
        prices.add(new Pricing.Price("Tesco Chopped Tomatoes 400G", 55, 12));
        prices.add(new Pricing.Price("Heinz Tomato Ketchup 460G", 250, 2));
        prices.add(new Pricing.Price("Tesco British Chicken Breast Fillets 650G", 520, 8));
        prices.add(new Pricing.Price("Brown Onions 1KG", 100, 5));
        prices.add(new Pricing.Price("Free Range Eggs 6 Pack", 210, 4));
        prices.add(new Pricing.Price("Loose Lemon", 30, 2));

        eq("Tesco Chopped Tomatoes 400G", Pricing.match("chopped tomatoes", prices).product, "closest product");
        eq("Tesco British Chicken Breast Fillets 650G", Pricing.match("skinless chicken breasts", prices).product, "chicken");
        eq(null, Pricing.match("basmati rice", prices), "no match");

        Recipe r = new Recipe();
        r.serves = 4;
        r.ingredients.add(Ingredient.of("400g tin chopped tomatoes")); // 55p
        r.ingredients.add(Ingredient.of("325g chicken breast"));      // half a pack: 260p
        r.ingredients.add(Ingredient.of("2 onions"));                 // 300g of 1kg: 30p
        r.ingredients.add(Ingredient.of("3 eggs"));                   // half a pack: 105p
        r.ingredients.add(Ingredient.of("1 lemon"));                  // 30p
        r.ingredients.add(Ingredient.of("200g basmati rice"));        // not priced
        r.ingredients.add(Ingredient.of("salt and pepper"));          // staple, ignored
        Pricing.Cost c = Pricing.cost(r, prices, new Settings().staples);
        eq(480, c.pence, "recipe cost");
        eq(5, c.priced, "priced");
        eq(6, c.total, "staples not counted");
        eq("About £4.80 · £1.20 a portion (5 of 6 priced)", c.describe(), "description");
        eq("", Pricing.cost(r, new java.util.ArrayList<>(), new Settings().staples).describe(), "no prices, nothing shown");

        java.util.List<Pricing.Line> lines = Pricing.breakdown(r, prices, new Settings().staples);
        eq(55, lines.get(0).pence, "tomatoes line");
        eq(260, lines.get(1).pence, "chicken line");
        no(lines.get(5).priced(), "rice not priced");
        yes(lines.get(6).staple, "salt and pepper is a staple");
    }

    static void priceFixes() {
        java.util.List<Pricing.Price> prices = new java.util.ArrayList<>();
        prices.add(new Pricing.Price("Tesco Garlic 4 Pack", 80, 6));
        prices.add(new Pricing.Price("Sainsbury's Basmati Rice 1KG", 200, 3));
        prices.add(new Pricing.Price("Lemons 4 Pack", 120, 2));
        java.util.List<String> staples = new Settings().staples;

        eq("Tesco Garlic 4 Pack", Pricing.match("garlic cloves", prices).product, "garlic cloves -> garlic");
        eq("Lemons 4 Pack", Pricing.candidates("lemon zest", prices).get(0).product, "best candidate first");

        Recipe r = new Recipe();
        r.ingredients.add(Ingredient.of("200g long grain rice")); // no automatic match
        r.ingredients.add(Ingredient.of("1 courgette"));           // never bought
        r.ingredients.add(Ingredient.of("1 lemon"));               // will be skipped
        eq(1, Pricing.cost(r, prices, staples).priced, "only the lemon matches automatically");

        java.util.Map<String, PriceOverride> fixes = new java.util.LinkedHashMap<>();
        PriceOverride rice = new PriceOverride();
        rice.ingredient = Names.normalise("long grain rice"); rice.product = "Sainsbury's Basmati Rice 1KG";
        fixes.put(rice.ingredient, rice);
        PriceOverride courgette = new PriceOverride();
        courgette.ingredient = Names.normalise("courgette"); courgette.pence = 150; courgette.pack = "3";
        fixes.put(courgette.ingredient, courgette);
        PriceOverride lemon = new PriceOverride();
        lemon.ingredient = Names.normalise("lemon"); lemon.ignore = true;
        fixes.put(lemon.ingredient, lemon);

        java.util.List<Pricing.Line> lines = Pricing.breakdown(r, prices, staples, fixes);
        eq(40, lines.get(0).pence, "linked product: 200g of a 1kg bag");
        eq(50, lines.get(1).pence, "own price: 1 of 3 for £1.50");
        yes(lines.get(2).skipped, "skipped on purpose");
        Pricing.Cost c = Pricing.cost(r, prices, staples, fixes);
        eq(90, c.pence, "total with fixes");
        eq(2, c.total, "skipped ones don't count against you");
        eq(50, Pricing.cost(r, new java.util.ArrayList<>(), staples, fixes).pence, "own prices work without Trolley Trends");

        KitchenData d = new KitchenData();
        d.priceOverrides.putAll(fixes);
        eq(3, Codec.fromJson(Codec.toJson(d)).priceOverrides.size(), "fixes saved");
        KitchenData other = new KitchenData();
        SyncParts.apply(other, SyncParts.STATE, SyncParts.STATE_ID, SyncParts.split(d).get(SyncParts.STATE).get(SyncParts.STATE_ID));
        eq(true, other.priceOverrides.get(lemon.ingredient).ignore, "fixes sync to the other phone");
    }

    static void tabbedPage() {
        // invented page with Ingredients / Method as tabs side by side, then both lists
        String page = String.join("\n",
                "Sign in", "Speedy veg pasta", "Serves 4", "This recipe will take you 35 minutes",
                "Ingredients", "Method",
                "300g dried pasta",
                "1 onion, chopped",
                "400g can chopped tomatoes",
                "1 level tsp dried oregano",
                "Cook the pasta in a large pan of boiling water following the pack instructions.",
                "Meanwhile fry the onion in a pan sprayed with low-calorie cooking spray for 5 minutes.",
                "Add the tomatoes and oregano, simmer, then stir in the pasta.",
                "You might also like");
        Recipe r = RecipeTextParser.fromPageText(page, "Speedy veg pasta | Example", new Settings());
        yes(r != null, "tabbed page read");
        eq(4, r.ingredients.size(), "ingredients from the first list");
        eq(3, r.method.size(), "method from the sentences");
        eq(35, r.cookMinutes, "'take you 35 minutes'");
        eq(4, r.serves, "serves");

        // the same page with the Method tab closed: only the ingredients show
        String closed = String.join("\n",
                "45 minutes", "Serves 4", "Ingredients", "Method",
                "300g dried pasta", "1 onion, chopped", "400g can chopped tomatoes",
                "You might also like", "Speedy veg soup");
        Recipe c = RecipeTextParser.fromPageText(closed, "Speedy veg pasta", new Settings());
        yes(c != null, "ingredients alone are enough");
        eq(3, c.ingredients.size(), "stops at 'you might also like'");
        eq(0, c.method.size(), "no method yet");
        // and with the Method tab open: the steps, no ingredients
        String open = String.join("\n", "Ingredients", "Method",
                "Cook the pasta in a large pan of boiling water following the pack instructions.",
                "Add the tomatoes and oregano, simmer, then stir in the pasta.");
        eq(2, RecipeTextParser.parse(open, new Settings()).method.size(), "steps from the open tab");
        eq(2, RecipeTextParser.methodFromPageText("Serves 4\n" + open + "\nYou might also like\nSoup", new Settings()).size(),
                "steps read from the page once the Method tab is open");
    }

    /** A piece of a tilted photo: higher up the further right it is, like a card held at a slight angle. */
    static PageLayout.Piece at(String text, int x, int y, int w) {
        int tilt = x * 3 / 100;
        return new PageLayout.Piece(text, x, y - tilt, x + w, y - tilt + 25);
    }

    static void matchGame() {
        KitchenData d = DemoKitchen.make(java.time.LocalDate.of(2026, 12, 8));
        MatchGame g = MatchGame.start(d.recipes, 2, new java.util.Random(4), "lewis-phone", "Lewis", 1000);
        eq(8, g.deck.size(), "every recipe in the deck");
        MatchGame.Player lewis = new MatchGame.Player(); lewis.id = "lewis-phone"; lewis.name = "Lewis";
        MatchGame.Player emily = new MatchGame.Player(); emily.id = "emily-phone"; emily.name = "Emily";
        java.util.List<MatchGame.Player> both = java.util.List.of(lewis, emily);
        String a = g.deck.get(0), b = g.deck.get(1), c = g.deck.get(2);

        yes(!g.orderFor("lewis-phone").equals(g.orderFor("emily-phone")), "each phone has its own order");
        eq(g.orderFor("lewis-phone"), g.orderFor("lewis-phone"), "the same order every time");
        eq(new java.util.HashSet<>(g.deck), new java.util.HashSet<>(g.orderFor("emily-phone")), "but the same cards");
        String first = g.next(lewis);
        eq(g.orderFor("lewis-phone").get(0), first, "first card in my order");
        yes(g.swipe(lewis, a, true), "swiped");
        yes(!g.swipe(lewis, a, false), "only once per card");
        eq(0, g.matches(both).size(), "no match until both say yes");
        yes(!g.over(both), "not over: Emily hasn't joined");
        g.swipe(emily, a, true);
        eq(java.util.List.of(a), g.matches(both), "a match");
        g.swipe(lewis, b, false); g.swipe(emily, b, true);
        eq(1, g.matches(both).size(), "one no means no match");
        g.swipe(lewis, c, true); g.swipe(emily, c, true);
        eq(2, g.matches(both).size(), "two matches");
        yes(!g.over(both), "not over at the target: everyone plays to the end");
        for (String r : g.deck) { g.swipe(lewis, r, true); }
        yes(!g.over(both), "one finished, the other still going");
        for (String r : g.deck) { g.swipe(emily, r, true); }
        yes(g.over(both), "both through the deck");
        eq(g.deck.size() - 1, g.matches(both).size(), "every card a match but the one Lewis said no to");

        // the shared picks: never more than the target
        java.util.List<String> picks = g.defaultPicks(both);
        eq(2, picks.size(), "the first 'target' start ticked");
        String spare = g.matches(both).get(2);
        yes(!g.pick(picks, spare, true), "can't go over the target");
        eq(2, picks.size(), "still two");
        yes(g.pick(picks, picks.get(0), false), "untick one");
        yes(g.pick(picks, spare, true), "then swap a spare in");
        yes(picks.contains(spare) && picks.size() == 2, "swapped");
        eq(picks, g.picksFromJson(MatchGame.picksJson(g.id, picks)), "picks saved");
        eq(null, g.picksFromJson(MatchGame.picksJson("another-game", picks)), "picks from another game ignored");
        g.addedBy = "Emily";
        eq("Emily", MatchGame.fromJson(g.toJson()).addedBy, "who added them");

        Recipe pud = new Recipe(); pud.name = "Eton mess"; pud.cuisine = "Desserts";
        Recipe pud2 = new Recipe(); pud2.name = "Crumble"; pud2.collections.add("Deserts");
        Recipe tea = new Recipe(); tea.name = "Chilli"; tea.cuisine = "Mexican";
        MatchGame noPuds = MatchGame.start(java.util.List.of(pud, pud2, tea), 2, new java.util.Random(1), "x", "X", 0);
        eq(java.util.List.of(tea.id), noPuds.deck, "desserts left out");

        // an old swipe sheet doesn't count in a new game
        MatchGame next = MatchGame.start(d.recipes, 3, new java.util.Random(5), "emily-phone", "Emily", 2000);
        eq(0, next.players(both).size(), "nobody in the new game yet");
        eq(0, next.matches(both).size(), "no old matches");

        // saving
        MatchGame back = MatchGame.fromJson(g.toJson());
        eq(g.id, back.id, "id"); eq(g.deck, back.deck, "deck"); eq(2, back.target, "target"); eq(1000L, back.startedAt, "when");
        MatchGame.Player lb = MatchGame.playerFromJson(MatchGame.playerJson(lewis));
        eq(lewis.likes, lb.likes, "likes"); eq(lewis.nopes, lb.nopes, "nopes"); eq(g.id, lb.game, "which game");

        // everyone through the deck with not enough matches: over too
        MatchGame small = MatchGame.start(d.recipes.subList(0, 2), 5, new java.util.Random(1), "x", "X", 0);
        MatchGame.Player p1 = new MatchGame.Player(), p2 = new MatchGame.Player();
        for (String r : small.deck) { small.swipe(p1, r, false); small.swipe(p2, r, true); }
        yes(small.over(java.util.List.of(p1, p2)), "deck finished");
        eq(null, small.next(p1), "no more cards");
    }

    static void demoKitchen() {
        java.time.LocalDate today = java.time.LocalDate.of(2026, 12, 8);
        KitchenData d = DemoKitchen.make(today);
        eq(8, d.recipes.size(), "demo recipes");
        eq(4, d.plan.meals.size(), "a week planned");
        yes(!d.history.isEmpty() && !d.pantry.isEmpty() && !d.prepared.isEmpty(), "history, kitchen, ready meals");
        for (Recipe r : d.recipes) yes(!r.ingredients.isEmpty() && !r.method.isEmpty(), "complete: " + r.name);
        for (PlannedMeal m : d.plan.meals) yes(d.recipe(m.recipeId) != null, "planned recipe exists");
        eq("onion", d.recipes.get(0).ingredients.get(1).name, "ingredients read as usual");
        // it saves and loads like any kitchen
        KitchenData back = Codec.fromJson(Codec.toJson(d));
        eq(8, back.recipes.size(), "saves");
    }

    static void wizardWishes() {
        Wishes w = Wishes.parse("No mushrooms, something quick on Tuesday and chicken");
        eq(java.util.List.of("mushrooms"), w.avoid, "avoid");
        eq(java.util.List.of("chicken"), w.want, "want");
        yes(w.quick, "quick");
        eq("Leaving out mushrooms · Looking for quick, chicken", w.summary(), "summary");

        KitchenData d = new KitchenData();
        Recipe a = new Recipe(); a.name = "Creamy mushroom pasta"; a.cookMinutes = 20;
        a.ingredients.add(Ingredient.of("250g mushroom"));
        Recipe b = new Recipe(); b.name = "Chicken traybake"; b.protein = "Chicken"; b.cookMinutes = 25;
        Recipe c = new Recipe(); c.name = "Beef stew"; c.protein = "Beef"; c.cookMinutes = 120;
        d.recipes.addAll(java.util.List.of(a, b, c));
        WizardChoices ch = new WizardChoices();
        ch.allowRecent = true;
        ch.wishes = "no mushrooms";
        java.util.List<Recipe> pool = Planner.matches(d, ch, java.time.LocalDate.of(2026, 12, 8));
        yes(!pool.contains(a), "mushroom recipe left out");
        eq(2, pool.size(), "the others stay");
        java.util.List<Recipe> picked = Planner.suggest(pool, 1, new java.util.Random(1), "something with chicken");
        eq(b, picked.get(0), "chicken first");
        eq(2, Planner.suggest(pool, 2, new java.util.Random(1), "chicken").size(), "then the rest");
        yes(Wishes.parse("").isEmpty(), "nothing typed");
    }

    static void photoRecipes() {
        Recipe photo = new Recipe();
        photo.name = "Recipe photo";
        photo.checked = false;
        photo.aiStatus = Recipe.AI_WAITING;
        yes(photo.awaitingPhoto(), "waiting is only a photo");
        eq("Awaiting processing", photo.photoLabel(), "label while waiting");
        photo.aiStatus = Recipe.AI_READ;
        eq("Awaiting processing", photo.photoLabel(), "read but not filled in yet");
        photo.aiStatus = "failed: too blurry";
        yes(photo.awaitingPhoto(), "failed and empty");
        eq("Couldn't be read", photo.photoLabel(), "failed label");
        eq("too blurry", photo.failReason(), "reason");
        photo.ingredients.add(Ingredient.of("1 onion"));
        yes(!photo.awaitingPhoto(), "typed in by hand after failing");
        photo.aiStatus = Recipe.AI_DONE;
        eq("Ready to check", photo.photoLabel(), "ready");
        photo.checked = true;
        eq("", photo.photoLabel(), "checked: no label");

        KitchenData d = new KitchenData();
        Recipe real = new Recipe(); real.name = "Chilli"; real.ingredients.add(Ingredient.of("500g mince"));
        Recipe waiting = new Recipe(); waiting.name = "Recipe photo"; waiting.aiStatus = Recipe.AI_WAITING;
        d.recipes.add(real);
        d.recipes.add(waiting);
        eq(1, Planner.matches(d, new WizardChoices(), java.time.LocalDate.of(2026, 12, 8)).size(), "planner skips photos");
        MatchGame g = MatchGame.start(d.recipes, 3, new java.util.Random(1), "a", "A", 0);
        eq(1, g.deck.size(), "game skips photos");
    }

    static void puddingsAreNotMains() {
        Recipe crumble = new Recipe(); crumble.name = "Apple Crumble"; crumble.protein = "Vegetarian"; crumble.collections.add("Desserts");
        Recipe dhal = new Recipe(); dhal.name = "Lentil Dhal"; dhal.protein = "Vegetarian"; dhal.ingredients.add(Ingredient.of("200g red lentils"));
        Recipe cake = new Recipe(); cake.name = "Lemon Cake"; cake.protein = "Dessert";
        yes(crumble.isPudding(), "a dessert by its collection");
        yes(!crumble.hasMain("Vegetarian"), "a dessert isn't a vegetarian main");
        yes(dhal.hasMain("vegetarian"), "dhal is");
        yes(cake.hasMain("Dessert"), "filtering for desserts still finds them");
        KitchenData d = new KitchenData();
        d.recipes.add(crumble); d.recipes.add(dhal);
        WizardChoices c = new WizardChoices();
        c.proteins.add("Vegetarian");
        eq(1, Planner.matches(d, c, java.time.LocalDate.of(2026, 12, 8)).size(), "wizard: vegetarian leaves out desserts");
    }

    static void sharedIngredients() {
        // invented recipes
        Recipe a = new Recipe(); a.id = "a"; a.name = "Test chilli";
        for (String l : List.of("500g beef mince", "2 onions, chopped", "1 red pepper", "1 tbsp olive oil", "1 tin chopped tomatoes"))
            a.ingredients.add(Ingredient.of(l));
        Recipe b = new Recipe(); b.id = "b"; b.name = "Test fajitas";
        for (String l : List.of("2 chicken breasts", "1 onion", "2 red peppers", "olive oil", "4 wraps"))
            b.ingredients.add(Ingredient.of(l));
        Recipe c = new Recipe(); c.id = "c"; c.name = "Test curry";
        for (String l : List.of("4 chicken thighs", "1 onion", "1 tin chopped tomatoes", "200g basmati rice"))
            c.ingredients.add(Ingredient.of(l));
        List<SharedIngredients.Shared> sh = SharedIngredients.between(List.of(a, b, c), List.of("olive oil", "salt", "pepper"));
        List<String> names = new java.util.ArrayList<>();
        for (SharedIngredients.Shared s : sh) names.add(s.name + "=" + s.recipeIds.size());
        eq(names.get(0), "onion=3", "onion in all three, first");
        yes(names.contains("red pepper=2"), "peppers in two: " + names);
        yes(names.contains("chopped tomatoes=2"), "tomatoes in two: " + names);
        yes(names.stream().noneMatch(n -> n.startsWith("chicken")), "meat left out");
        yes(names.stream().noneMatch(n -> n.contains("oil")), "staples left out");
        yes(names.stream().noneMatch(n -> n.startsWith("wrap") || n.startsWith("basmati")), "only-once left out");
        eq(SharedIngredients.namesFor("b", sh).toString(), "[onion, red pepper]", "fajitas line");
    }

    static void recipeAsks() {
        RecipeAsk a = new RecipeAsk();
        a.meal = "Dinner"; a.kind = "Meat"; a.main = "Chicken"; a.cuisine = "Italian"; a.maxMinutes = 30; a.serves = 2; a.slimming = "Syn-free";
        a.useUp.add("peppers");
        a.notLike.add("Chicken Cacciatore");
        eq("Dinner · Chicken · Italian · under 30 min · Syn-free", a.summary(), "summary");
        String p = a.prompt();
        yes(p.contains("Main ingredient: Chicken") && p.contains("30 minutes") && p.contains("Serves 2"), "the answers are in the instructions");
        yes(p.contains("Chicken Cacciatore"), "existing recipes are named to avoid");
        yes(p.contains("original") && p.contains("Syn-free"), "original, syn-free (an older request)");
        RecipeAsk plain = new RecipeAsk();
        yes(!plain.prompt().contains("Syn") && !plain.prompt().contains("Slimming"), "new requests don't mention Syns");
        RecipeAsk veg = new RecipeAsk(); veg.kind = "Veggie";
        yes(veg.prompt().contains("Vegetarian (no meat or fish)"), "veggie");
        yes(veg.prompt().contains("no more than 8 ingredients"), "asks for simple recipes");

        a.answer = "{\"recipes\": [" +
                "{\"name\": \"lemon chicken traybake\", \"cuisine\": \"Italian\", \"protein\": \"Chicken\", \"serves\": 2, \"prepMinutes\": 10, \"cookMinutes\": 20," +
                " \"ingredients\": [{\"amount\": \"2\", \"name\": \"chicken breast\", \"prep\": \"sliced\"}, {\"amount\": \"1\", \"name\": \"red pepper\", \"prep\": \"\"}]," +
                " \"method\": [\"Heat the oven.\", \"Roast everything.\"], \"notes\": \"Serve with salad.\"}," +
                "{\"name\": \"broken\"}," +
                "{\"name\": \"Pepper Pasta\", \"ingredients\": [{\"amount\": \"150g\", \"name\": \"pasta\"}], \"method\": [\"Boil.\"]}]}";
        a.status = RecipeAsk.DONE;
        java.util.List<Recipe> rs = a.recipes(java.util.List.of());
        eq(2, rs.size(), "two good recipes, the broken one skipped");
        eq("Lemon Chicken Traybake", rs.get(0).name, "title case");
        eq("Italian", rs.get(0).cuisine, "cuisine");
        eq("Chicken", rs.get(0).protein, "protein");
        eq(2, rs.get(0).ingredients.size(), "ingredients");
        eq(2, rs.get(0).method.size(), "method");
        eq(a.id + "-0", rs.get(0).id, "steady ids");
        eq(rs.get(0).id, a.recipes(java.util.List.of()).get(0).id, "same id when read again");
        a.added.add("Lemon Chicken Traybake");
        yes(!a.open(rs.get(0)) && a.open(rs.get(1)), "added ones are no longer open");

        RecipeAsk back = RecipeAsk.fromJson(a.toJson());
        eq("Chicken", back.main, "answers kept");
        eq(java.util.List.of("peppers"), back.useUp, "use-up kept");
        eq(2, back.recipes(java.util.List.of()).size(), "answer kept");
        eq(java.util.List.of("Lemon Chicken Traybake"), back.added, "added kept");
        yes(a.toJson().contains("\"prompt\""), "the instructions are written out for the laptop");

        Recipe mine = new Recipe(); mine.name = "Bean Chilli";
        java.util.List<String> avoid = RecipeAsk.namesToAvoid(java.util.List.of(mine), java.util.List.of(a), java.util.List.of());
        yes(avoid.contains("Bean Chilli") && avoid.contains("Pepper Pasta"), "avoid ours and earlier ideas");
        yes(!RecipeAsk.mains("Fish").isEmpty() && RecipeAsk.mains("Surprise me").isEmpty(), "main choices");
        RecipeAsk junk = new RecipeAsk(); junk.answer = "not json";
        eq(0, junk.recipes(java.util.List.of()).size(), "a bad answer gives no recipes");
    }

    static void browseRules() {
        yes(BrowseRules.worthReading("https://www.slimmingworld.co.uk/recipes/slow-cooker-chicken-curry"), "a recipe");
        yes(BrowseRules.worthReading("https://slimmingworld.co.uk/recipes/chicken-saag/"), "with a slash");
        yes(BrowseRules.worthReading("https://www.slimmingworld.co.uk/recipes/chicken-saag?tab=method"), "with a query");
        yes(!BrowseRules.worthReading("https://www.slimmingworld.co.uk/recipes"), "the list");
        yes(!BrowseRules.worthReading("https://www.slimmingworld.co.uk/recipes?page=3"), "load more");
        yes(!BrowseRules.worthReading("https://www.slimmingworld.co.uk/recipes/search?q=curry"), "search");
        yes(!BrowseRules.worthReading("https://www.slimmingworld.co.uk/"), "home page");
        yes(!BrowseRules.worthReading("https://www.slimmingworld.co.uk/blog/eat-curry-recipes"), "a blog post");
        yes(BrowseRules.worthReading("https://www.bbcgoodfood.com/recipes/anything"), "other sites as before");
    }

    static void quizGame() {
        java.util.Set<String> ids = new java.util.HashSet<>();
        for (QuizGame.Question q : QuizGame.BANK) {
            yes(ids.add(q.id), "question ids are unique: " + q.id);
            yes(q.options.size() >= 2, "a question has a choice: " + q.id);
        }
        QuizGame g = QuizGame.start(new java.util.Random(7), 5, "a", "Alex", 100);
        eq(5, g.questions.size(), "five questions");
        eq(5, new java.util.HashSet<>(g.questions).size(), "no repeats");
        yes(g.canJoin("b"), "room for a second player");
        g.joined = "b"; g.joinedName = "Sam";
        yes(!g.canJoin("c"), "only two");
        eq("b", g.otherOf("a"), "other player");
        eq("Alex", g.nameOf("a"), "names");

        QuizGame.Player a = new QuizGame.Player(); a.id = "a"; a.name = "Alex"; a.game = g.id;
        QuizGame.Player b = new QuizGame.Player(); b.id = "b"; b.name = "Sam"; b.game = g.id;
        String q0 = g.questions.get(0);
        yes(!g.answer(a, q0, 99, 0), "no such option");
        yes(!g.answer(a, "nope", 0, 0), "not in this game");
        yes(g.answer(a, q0, 0, 1), "answered");
        yes(!QuizGame.revealed(a, b, q0), "hidden until both answer");
        yes(g.answer(b, q0, 1, 0), "b answers");
        yes(QuizGame.revealed(a, b, q0), "revealed");
        eq(1, g.score(a, b), "a guessed b's answer");
        eq(1, g.score(b, a), "b guessed a's answer");
        eq(0, g.agreed(a, b), "different answers");
        eq(1, g.next(a), "on to question 2");
        for (int i = 1; i < 5; i++) {
            String q = g.questions.get(i);
            g.answer(a, q, 0, 0);
            g.answer(b, q, 0, 1);
        }
        yes(g.over(a, b), "both finished");
        eq(-1, g.next(a), "nothing left");
        eq(5, g.score(a, b), "a: all right");
        eq(1, g.score(b, a), "b: only the first");
        eq(4, g.agreed(a, b), "agreed on 4");
        eq("Soulmates. Spooky.", QuizGame.verdict(5, 5), "verdict");

        QuizGame back = QuizGame.fromJson(g.toJson());
        eq(g.questions, back.questions, "questions kept");
        eq("Sam", back.joinedName, "joiner kept");
        QuizGame.Player pb = QuizGame.playerFromJson(QuizGame.playerJson(a));
        eq(a.mine, pb.mine, "answers kept");
        eq(a.guess, pb.guess, "guesses kept");

        QuizGame.Result r = g.result(a, b, 500);
        eq(5, r.scoreA, "result a"); eq(1, r.scoreB, "result b");
        java.util.List<QuizGame.Result> hist = QuizGame.historyFromJson(QuizGame.historyJson(java.util.List.of(r, r)));
        eq(2, hist.size(), "history kept");
        eq(2, (int) QuizGame.wins(hist).get("Alex"), "wins");
        eq(0, (int) QuizGame.wins(hist).get("Sam"), "no wins");
        g.done = true;
        yes(!g.answer(a, q0, 0, 0), "no answers after it's over");

        yes(QuizGame.BANK.size() >= 200, "lots of questions");
        java.util.Set<String> asked = new java.util.HashSet<>();
        for (int round = 0; round < QuizGame.BANK.size() / 15; round++) {
            QuizGame next = QuizGame.start(new java.util.Random(round), 15, "a", "Alex", 0, asked);
            for (String q : next.questions) yes(asked.add(q), "no repeats until they've all been asked: " + q);
        }
        java.util.Set<String> kept = QuizGame.stillAsked(asked, 15);
        long writtenKept = kept.stream().filter(q -> QuizGame.question(q) != null).count();
        yes(kept.isEmpty() || QuizGame.BANK.size() - writtenKept >= 15, "starts again when they run out");
        eq(asked, QuizGame.askedFromJson(QuizGame.historyJson(java.util.List.of(), asked)), "asked questions kept");

        QuizGame.Question rate = QuizGame.made("rate:Olives");
        eq("Olives: love it or hate it?", rate.text, "made: love or hate");
        QuizGame.Question wyr = QuizGame.made("wyr:pizza|a curry");
        eq(java.util.List.of("Pizza", "A curry"), wyr.options, "made: would you rather");
        QuizGame.Question pick = QuizGame.made("pick:Bean Chilli|Fish Pie");
        eq(java.util.List.of("Bean Chilli", "Fish Pie"), pick.options, "made: your recipes");
        yes(QuizGame.made("nonsense") == null && QuizGame.made("wyr:only one") == null, "bad ids aren't questions");
        java.util.List<String> mine = java.util.List.of("Bean Chilli", "Fish Pie", "Lentil Dhal", "Pad Thai");
        QuizGame big = QuizGame.start(new java.util.Random(3), 15, "a", "Alex", 0, new java.util.HashSet<>(), mine);
        eq(15, big.questions.size(), "fifteen");
        eq(15, new java.util.HashSet<>(big.questions).size(), "all different");
        boolean anyMade = false, anyRecipe = false;
        for (String q : big.questions) {
            yes(big.q(q) != null, "every question can be shown: " + q);
            anyMade |= QuizGame.question(q) == null;
            anyRecipe |= q.startsWith("pick:") || q.startsWith("rrate:");
        }
        yes(anyMade, "some made-up questions");
        yes(anyRecipe, "some about your recipes");
        QuizGame.Player pa = new QuizGame.Player(); pa.game = big.id;
        String madeQ = big.questions.stream().filter(q -> QuizGame.question(q) == null).findFirst().get();
        yes(big.answer(pa, madeQ, 0, 1), "made-up questions can be answered");
    }

    static void suggestions() {
        Suggestion s = Suggestion.of("  A button to print the shopping list  ", "Test phone", "dev1", 1000);
        eq("A button to print the shopping list", s.text, "trimmed");
        eq(Suggestion.NEW, s.status, "starts new");
        yes(!s.isNewsSince(null, null), "sending it isn't news");
        Suggestion back = Suggestion.fromJson(Json.write(Suggestion.toJson(s)));
        eq("dev1", back.deviceId, "device kept");
        eq(1000L, back.createdAt, "time kept");
        back.status = Suggestion.APPROVED;
        yes(back.isNewsSince(Suggestion.NEW, ""), "approved is news");
        yes(!back.isNewsSince(Suggestion.APPROVED, ""), "only once");
        eq("Your idea was approved!", back.headline(), "headline");
        back.reply = "Coming next week";
        yes(back.isNewsSince(Suggestion.APPROVED, ""), "a new reply is news");
        back.status = Suggestion.DONE;
        back.version = "1.5.0";
        eq("Your idea is in version 1.5.0!", back.headline(), "done headline");
        eq("Done in 1.5.0", back.label(), "done label");
        Suggestion longOne = Suggestion.of("x".repeat(5000), "", "", 0);
        eq(Suggestion.MAX_TEXT, longOne.text.length(), "capped");
    }

    static void devices() {
        Devices.Report r = new Devices.Report();
        r.id = "abc";
        r.name = "Test phone";
        r.model = "Pixel 8";
        r.appVersion = "1.3.0";
        r.lastSeen = 1765000000000L;
        r.notifications = true;
        r.photoBytes = 12345678L;
        r.settings.put("theme", "ocean");
        for (int i = 0; i < Devices.MAX_ERRORS + 5; i++) r.add(Devices.Problem.of(i, "Sync", "fail " + i, "x"));
        eq(Devices.MAX_ERRORS, r.problems.size(), "errors capped");
        eq("fail 5", r.problems.get(0).message, "oldest dropped");
        Devices.Report back = Devices.reportFromJson(Json.write(Devices.toJson(r)));
        eq("Pixel 8", back.model, "model");
        eq(1765000000000L, back.lastSeen, "last seen");
        eq(12345678L, back.photoBytes, "storage");
        yes(back.notifications, "notifications");
        eq("ocean", back.settings.get("theme"), "settings");
        eq(Devices.MAX_ERRORS, back.problems.size(), "errors back");
        r.memoryUsed = 50_000_000L; r.memoryMax = 256_000_000L; r.slowFrames.put("Who said it?", 12);
        Devices.Report again = Devices.reportFromJson(Json.write(Devices.toJson(r)));
        eq(50_000_000L, again.memoryUsed, "memory");
        eq(12L, ((Number) again.slowFrames.get("Who said it?")).longValue(), "slow frames");

        Devices.Wanted w = new Devices.Wanted();
        w.seq = 3;
        w.settings.put("handsFree", true);
        Devices.Wanted wb = Devices.wantedFromJson(Json.write(Devices.toJson(w)));
        yes(Devices.shouldApply(wb, 2), "newer settings applied");
        yes(!Devices.shouldApply(wb, 3), "applied once");
        eq(true, wb.settings.get("handsFree"), "wanted setting");

        yes(Devices.isBehind("1.2.2", "1.3.0"), "older version");
        yes(!Devices.isBehind("1.3.0", "1.3.0"), "same");
        yes(Devices.isBehind("1.3.0-preview", "1.3.0"), "preview older than release");
        yes(!Devices.isBehind("1.10.0", "1.9.3"), "numbers, not text");
        yes(Devices.cut("abcdef", 3).startsWith("abc\n… (3 more"), "long detail cut");
    }

    static void claudeCard() {
        // an invented answer, as Claude Code would print it
        String answer = "Here it is:\n```json\n{\"name\": \"lemony chicken traybake\", \"serves\": 2, \"prepMinutes\": 10,"
                + " \"cookMinutes\": 40, \"ingredients\": [{\"amount\": \"2\", \"name\": \"Onions\", \"prep\": \"cut into wedges\"},"
                + " {\"amount\": \"400g\", \"name\": \"chicken thighs\", \"prep\": \"\"}],"
                + " \"method\": [\"Heat the oven to 200C.\", \"Roast for 40 mins.\"], \"notes\": \"Serve with salad.\"}\n```";
        Recipe read = ClaudeCard.fromAnswer(answer, java.util.List.of("onion"));
        eq("Lemony Chicken Traybake", read.name, "name");
        eq("2 onions, cut into wedges", read.ingredients.get(0).text, "amount, name and prep");
        eq("onion", read.ingredients.get(0).name, "household spelling");
        eq(2, read.method.size(), "steps");

        Recipe waiting = new Recipe();
        waiting.name = "Recipe 18";
        waiting.checked = false;
        waiting.aiStatus = Recipe.AI_WAITING;
        waiting.rating = 4;
        waiting.photoPath = "/photos/a.jpg";
        waiting.ingredients.add(Ingredient.of("onions 1 2"));
        yes(ClaudeCard.merge(waiting, read), "merged");
        eq("Lemony Chicken Traybake", waiting.name, "name replaced");
        eq(2, waiting.ingredients.size(), "phone's quick read replaced");
        eq(Recipe.AI_DONE, waiting.aiStatus, "done");
        eq(false, waiting.checked, "still to check");
        eq(4, waiting.rating, "rating kept");
        eq("/photos/a.jpg", waiting.photoPath, "photo kept");

        Recipe checkedMeanwhile = new Recipe();
        checkedMeanwhile.name = "Fixed by hand";
        checkedMeanwhile.aiStatus = Recipe.AI_WAITING;
        yes(!ClaudeCard.merge(checkedMeanwhile, read), "someone already checked it");
        eq("Fixed by hand", checkedMeanwhile.name, "their changes kept");

        boolean threw = false;
        try { ClaudeCard.fromAnswer("{\"error\": \"blurry\"}", java.util.List.of()); }
        catch (IllegalArgumentException e) { threw = e.getMessage().equals("blurry"); }
        yes(threw, "Claude says it can't read it");
        // the laptop's answer comes back on the recipe; a phone fills it in
        Recipe fromLaptop = new Recipe();
        fromLaptop.name = "Recipe photo 3";
        fromLaptop.checked = false;
        fromLaptop.aiStatus = Recipe.AI_READ;
        fromLaptop.aiResult = answer;
        yes(ClaudeCard.apply(fromLaptop, java.util.List.of("onion")), "applied");
        eq("Lemony Chicken Traybake", fromLaptop.name, "filled in");
        eq(Recipe.AI_DONE, fromLaptop.aiStatus, "done");
        eq("", fromLaptop.aiResult, "answer cleared");
        yes(!ClaudeCard.apply(fromLaptop, java.util.List.of()), "only once");
        Recipe unreadable = new Recipe();
        unreadable.checked = false;
        unreadable.aiStatus = Recipe.AI_READ;
        unreadable.aiResult = "{\"error\": \"too blurry\"}";
        ClaudeCard.apply(unreadable, java.util.List.of());
        eq("failed: too blurry", unreadable.aiStatus, "says why");

        Recipe status = new Recipe(); status.name = "S"; status.aiStatus = Recipe.AI_WAITING;
        eq(Recipe.AI_WAITING, Codec.recipeFromJson(Json.write(Codec.recipeJson(status))).aiStatus, "status saved");
        yes(Json.write(Codec.recipeJson(status)).contains("\"aiStatus\":\"waiting\""), "the text pc-reader.ps1 looks for");
        String edited = Json.write(Codec.recipeJson(status)).replace("\"aiStatus\":\"waiting\"",
                "\"aiStatus\":\"read\",\"aiResult\":" + Json.write(answer));
        Recipe back = Codec.recipeFromJson(edited);
        eq(Recipe.AI_READ, back.aiStatus, "laptop's edit read back");
        eq(answer, back.aiResult, "answer read back");

        // a newer piece in "state" must not be taken for the settings
        KitchenData d = new KitchenData();
        d.settings.householdSize = 3;
        SyncParts.apply(d, SyncParts.STATE, "something-new", "{\"x\":1}");
        eq(3, d.settings.householdSize, "unknown state piece ignored");
    }

    static void ingredientBook() {
        eq("onions|chopped", String.join("|", IngredientBook.splitPrep("onions chopped", "")), "prep at the end");
        eq("red onion|finely sliced", String.join("|", IngredientBook.splitPrep("finely sliced red onion", "")), "prep at the start");
        eq("chopped tomatoes|", String.join("|", IngredientBook.splitPrep("chopped tomatoes", "")), "a tin, not prep");
        eq("peppers|deseeded and sliced", String.join("|", IngredientBook.splitPrep("peppers deseeded and sliced", "")), "two prep words");
        eq("salt and pepper|", String.join("|", IngredientBook.splitPrep("salt and pepper", "")), "'and' in a name");

        KitchenData d = new KitchenData();
        Recipe a = new Recipe(); a.name = "A";
        a.ingredients.add(Ingredient.of("1 onion, chopped"));
        a.ingredients.add(Ingredient.of("1 tsp turmeric"));
        a.ingredients.add(Ingredient.of("2 onions"));
        Recipe b = new Recipe(); b.name = "B";
        b.ingredients.add(Ingredient.of("1 onion"));
        b.ingredients.add(Ingredient.of("400g chopped tomatoes"));
        d.recipes.add(a); d.recipes.add(b);
        java.util.List<String> known = IngredientBook.known(d);
        eq("onion", known.get(0), "most used, written the usual way " + known);
        yes(!known.contains("onions"), "one onion, not two spellings " + known);

        eq("onion", IngredientBook.tidy("Onions", known), "plural and capitals");
        eq("turmeric", IngredientBook.tidy("tumeric", known), "typo");
        eq("potato", IngredientBook.tidy("potato", java.util.List.of("tomato")), "not a typo of tomato");
        eq("courgette", IngredientBook.tidy("Courgette ", known), "new one, tidied");

        Recipe scanned = new Recipe();
        scanned.ingredients.add(Ingredient.of("2 Onions chopped"));
        scanned.ingredients.add(Ingredient.of("1 tsp Tumeric"));
        IngredientBook.tidy(scanned, known);
        eq("2 onions, chopped", scanned.ingredients.get(0).text, "scan tidied, shown as a plural");
        eq("onion", scanned.ingredients.get(0).name, "but still the one ingredient");
        eq("chopped", scanned.ingredients.get(0).note, "prep kept");
        eq("1 tsp turmeric", scanned.ingredients.get(1).text, "spelling fixed");

        Ingredient typed = IngredientBook.of("140g", "Basmati Rice", "", known);
        eq("140g basmati rice", typed.text, "typed in boxes");
        eq(140.0, typed.quantity, "amount read");
        Ingredient handful = IngredientBook.of("a handful", "coriander", "", known);
        eq("coriander, a handful", handful.text, "words in the amount box kept");
        eq("140g", IngredientBook.amountText(typed), "amount box");

        java.util.List<java.util.List<String>> groups = IngredientBook.lookAlikes(d);
        eq(1, groups.size(), "onion and onions " + groups);
        eq(1, IngredientBook.rename(d, groups.get(0), "onion"), "the one \"onions\" renamed");
        eq(0, IngredientBook.lookAlikes(d).size(), "tidy now");

        Recipe unchecked = new Recipe(); unchecked.name = "New"; unchecked.checked = false;
        eq(false, Codec.recipeFromJson(Json.write(Codec.recipeJson(unchecked))).checked, "not checked survives saving");
        eq(true, Codec.recipeFromJson(Json.write(Codec.recipeJson(a))).checked, "checked by default");
    }

    static void jumbledTable() {
        // invented: how the photo reader really hands back a card table, cells run together
        String text = String.join("\n",
                "Ingredients",
                "(allergens 2 4",
                "in bold) portions portions",
                "beef strips 250g 500g",
                "soy sauce (soya) 1 tbsp 2 tbsp",
                "garlic & chilli 2 tsp 4 tsp paste",
                "red peppers 1 2",
                "fresh basil 1 handful 1 handful",
                "beef stock 8g 8g powder",
                "Method",
                "• Fry the beef for 3 mins.");
        Recipe r = RecipeTextParser.parse(text, new Settings());
        java.util.List<String> got = new java.util.ArrayList<>();
        for (Ingredient i : r.ingredients) got.add(i.text);
        eq(2, r.serves, "header read in pieces " + got);
        eq(6, r.ingredients.size(), "one ingredient per row " + got);
        eq("250g beef strips", r.ingredients.get(0).text, "2-portion amount");
        yes(got.contains("2 tsp garlic & chilli paste"), "wrapped name after the amounts " + got);
        yes(got.contains("8g beef stock powder"), "stock powder " + got);
        eq(java.util.List.of(), RecipeTextParser.jumbledHeader("serves 4 portions of 2 portions"), "not a header");

        // the header not read at all: two columns of amounts still mean 2 portions, then 4
        String noHeader = String.join("\n", "Ingredients",
                "onions 1 2", "carrots 2 4", "brown rice 140g 280g", "ground cumin 2 tsp 1 tbsp", "Method", "• Cook.");
        Recipe n = RecipeTextParser.parse(noHeader, new Settings());
        eq(2, n.serves, "first column is 2 portions");
        eq("1 onions", n.ingredients.get(0).text, "first column only");
        eq("140g brown rice", n.ingredients.get(2).text, "first column only");
        eq("2 tsp ground cumin", n.ingredients.get(3).text, "first column only");
        eq("Smokin' Spanish Chicken", RecipeTextParser.tidyTitle("SMokin' spanish chicken"), "misread capitals");
        eq("Bombay Potatoes", RecipeTextParser.tidyTitle("Bombay Potatoes"), "a proper title is left alone");
        eq("1 onions", RecipeTextParser.amountFirst("onions 1 2"), "first column, amount first");
        eq("140g basmati rice", RecipeTextParser.amountFirst("basmati rice 140g 280g"), "first column, amount first");
        eq("2 tsp ground cumin", RecipeTextParser.amountFirst("ground cumin 2 tsp 1 tbsp"), "different units");
        eq("150g peas", RecipeTextParser.amountFirst("peas 150g"), "one column");
        eq("400g chopped tomatoes", RecipeTextParser.amountFirst("400g chopped tomatoes"), "already right");
        // only two lines of table, so it doesn't look like a table: still the first column
        Recipe few = RecipeTextParser.parse("Ingredients\nleeks 1 2\npeas 150g 300g\nMethod\n• Cook.", new Settings());
        eq("1 leeks", few.ingredients.get(0).text, "first column always");
        eq("150g peas", few.ingredients.get(1).text, "first column always");
        java.util.List<PageLayout.Piece> two = java.util.List.of(
                new PageLayout.Piece("SMokin' spanish", 700, 40, 1250, 110),
                new PageLayout.Piece("chicken", 900, 115, 1150, 180),
                new PageLayout.Piece("ready in 35 mins", 1000, 300, 1250, 330),
                new PageLayout.Piece("ingredients", 140, 500, 320, 530),
                new PageLayout.Piece("onions", 140, 560, 220, 585));
        eq("SMokin' spanish chicken", PageLayout.biggest(two), "title over two lines");
    }

    static void cardPhotoLayout() {
        // Invented two-column card: an ingredients table on the left, the method on the right,
        // photographed a little tilted so "let's cook" sits higher than "ingredients".
        java.util.List<PageLayout.Piece> ps = new java.util.ArrayList<>(java.util.List.of(
                at("recipe 3", 200, 50, 120),
                new PageLayout.Piece("lemony chicken traybake", 780, 40, 1300, 110),
                at("ready in 40 mins", 1100, 290, 200),
                at("you'll also need: low-calorie cooking spray,", 980, 340, 350),
                at("and salt and black pepper (optional)", 990, 370, 340),
                at("ingredients", 140, 500, 180),
                at("let's cook", 520, 500, 150),
                at("(allergens", 140, 560, 100), at("2", 345, 555, 15), at("4", 440, 555, 15),
                at("in bold)", 140, 585, 80), at("portions", 305, 582, 80), at("portions", 405, 582, 80),
                at("Get it going", 525, 545, 300),
                at("chicken thighs", 140, 640, 140), at("400g", 325, 640, 50), at("800g", 420, 640, 50),
                at("• Heat the oven to 200C and spray a tray with cooking spray.", 525, 580, 780),
                at("soy sauce", 140, 680, 90), at("(soya)", 235, 680, 60), at("1 tbsp", 320, 680, 60), at("2 tbsp", 415, 680, 60),
                at("• Toss the chicken in the soy sauce and roast for 20 mins.", 525, 620, 780),
                at("red onions", 140, 720, 100), at("1", 345, 720, 15), at("2", 445, 720, 15),
                at("sweet potatoes,", 140, 760, 140), at("1", 345, 770, 15), at("2", 445, 770, 15),
                at("peeled", 140, 785, 60),
                at("fresh parsley", 140, 840, 120), at("1", 345, 822, 15), at("1", 445, 822, 15),
                at("handful", 312, 847, 75), at("handful", 412, 847, 75),
                at("Veg time!", 530, 700, 200),
                at("• Add the onions and sweet potatoes to the tray and roast", 530, 740, 760),
                at("for 20 mins more, then scatter over the parsley.", 550, 775, 700),
                at("Free", 100, 1000, 70), at("High protein", 240, 1000, 140), at("6 plant varieties", 670, 990, 200),
                at("Medium", 930, 985, 90)));
        java.util.Collections.shuffle(ps, new java.util.Random(7)); // the photo reader's order is no help
        String text = PageLayout.order(ps);
        Recipe r = RecipeTextParser.parse(text, new Settings(), PageLayout.biggest(ps));
        eq("Lemony Chicken Traybake", r.name, "card name\n" + text);
        eq(2, r.serves, "2 portions\n" + text);
        java.util.List<String> got = new java.util.ArrayList<>();
        for (Ingredient i : r.ingredients) got.add(i.quantity + "|" + i.unit + "|" + i.name);
        eq(7, r.ingredients.size(), "five table rows plus the two 'also need' items " + got);
        java.util.Map<String, Ingredient> by = new java.util.HashMap<>();
        for (Ingredient i : r.ingredients) by.put(i.name, i);
        yes(by.containsKey("chicken thighs") && by.get("chicken thighs").quantity == 400.0, "2-portion amount " + got);
        yes(by.containsKey("soy sauce") || by.containsKey("soy sauce (soya)"), "name in two pieces " + got);
        yes(got.toString().contains("sweet potatoes"), "wrapped name " + got);
        yes(got.toString().contains("fresh parsley") && got.toString().contains("handful"), "two-line amount " + got);
        eq(3, r.method.size(), "three bullets, sub-headings left out\n" + text);
        yes(r.method.get(2).endsWith("parsley."), "wrapped step joined: " + r.method.get(2));
        eq(40, r.cookMinutes, "ready in 40 mins");
    }

    static void recipeBoxCard() {
        // Invented card laid out like a recipe box card: a badge, a handwritten title, a
        // 2 / 4 portion table, "you'll also need" and a bulleted method with sub-headings.
        String card = String.join("\n",
                "recipe 7",
                "speedy chicken stir fry",
                "a wok-ing good dinner...",
                "ready in 25 mins",
                "you'll also need: low-calorie cooking spray, and salt and black pepper (optional)",
                "ingredients",
                "(allergens in bold)",
                "2 portions",
                "4 portions",
                "chicken strips 250g 500g",
                "soy sauce 1 tbsp 2 tbsp",
                "carrots",
                "spring onions",
                "2",
                "4",
                "4",
                "8",
                "let's cook",
                "Get it going",
                "• Spray a wok and fry the chicken for 4 mins.",
                "• Add the soy sauce and stir.",
                "Veg time!",
                "• Slice the carrots and spring onions, add them",
                "and cook for 3 mins.",
                "Free P High protein F Source of fibre");
        Settings s = new Settings(); // household of 2
        Recipe r = RecipeTextParser.parse(card, s, "speedy chicken stir fry");
        eq("Speedy Chicken Stir Fry", r.name, "title from the biggest text, not the badge");
        eq(2, r.serves, "2 portions chosen");
        yes(r.notes.contains("Amounts are for 2 portions"), "and said so");
        eq(250.0, r.ingredients.get(0).quantity, "2-portion amount from a row");
        eq("chicken strips", r.ingredients.get(0).name, "name");
        eq(2.0, r.ingredients.get(2).quantity, "names and columns read separately, paired up");
        eq("carrots", r.ingredients.get(2).name, "carrots");
        eq(4.0, r.ingredients.get(3).quantity, "spring onions for 2");
        yes(r.ingredients.size() == 6, "plus the two 'also need' items (" + r.ingredients.size() + ")");
        eq(3, r.method.size(), "one step per bullet, sub-headings left out");
        eq("Slice the carrots and spring onions, add them and cook for 3 mins.", r.method.get(2), "wrapped bullet joined");
        eq(25, r.cookMinutes, "ready in");

        s.householdSize = 4;
        eq(500.0, RecipeTextParser.parse(card, s, "").ingredients.get(0).quantity, "household of 4 takes the 4 column");
        eq("Speedy Chicken Stir Fry", RecipeTextParser.parse(card, s, "").name, "badge skipped even without a hint");
    }

    static void pageText() {
        // an invented page's visible text, as a browser would give it
        String page = String.join("\n",
                "Home", "Recipes", "Members area", "Search",
                "Speedy sausage casserole",
                "Serves 4", "Ready in 40 minutes",
                "Ingredients",
                "8 reduced-fat sausages",
                "1 onion, sliced",
                "400g can chopped tomatoes",
                "Method",
                "1. Brown the sausages in a pan sprayed with low-calorie cooking spray.",
                "2. Add the onion and tomatoes and simmer for 25 minutes.",
                "Share this recipe",
                "You might also like",
                "Chicken traybake");
        Recipe r = RecipeTextParser.fromPageText(page, "Speedy sausage casserole | Example Site", new Settings());
        yes(r != null, "recipe found in page text");
        eq("Speedy sausage casserole", r.name, "name from the page title");
        eq(3, r.ingredients.size(), "ingredients only, no menu");
        eq(2, r.method.size(), "steps stop before 'Share'");
        eq(4, r.serves, "serves from above the ingredients");
        eq(null, RecipeTextParser.fromPageText("Home\nAbout us\nContact", "Example", new Settings()), "not a recipe page");
    }

    static void slimmingCheck() {
        java.util.List<String> staples = new Settings().staples;
        Recipe good = new Recipe();
        for (String l : new String[]{"500g chicken breast", "1 red pepper", "200g rice", "Low calorie cooking spray"})
            good.ingredients.add(Ingredient.of(l));
        eq(SlimmingCheck.GREAT, SlimmingCheck.of(good, staples).level, "free and speed only");
        yes(SlimmingCheck.of(good, staples).headline().startsWith("✓"), "tick");

        Recipe nearly = new Recipe();
        for (String l : new String[]{"500g chicken breast", "2 tbsp olive oil", "1 onion"}) nearly.ingredients.add(Ingredient.of(l));
        SlimmingCheck n = SlimmingCheck.of(nearly, new java.util.ArrayList<>());
        eq(SlimmingCheck.NEARLY, n.level, "one easy swap");
        eq("olive oil → low-calorie cooking spray", n.swaps.get(0), "swap suggested");

        Recipe heavy = new Recipe();
        for (String l : new String[]{"300ml double cream", "100g butter", "50g sugar", "1 pack puff pastry"})
            heavy.ingredients.add(Ingredient.of(l));
        eq(SlimmingCheck.SWAPS, SlimmingCheck.of(heavy, staples).level, "needs swaps");
    }

    static void batchTwo() {
        Recipe r = RecipeTextParser.parse(PHOTO, new Settings());
        r.dishPhotoPath = "/mine.jpg"; r.rating = 5;
        String file = Codec.recipeFile(r);
        eq("recipe", Codec.kindOf(file), "recipe file kind");
        Recipe back = Codec.recipeFromFile(file);
        eq(r.name, back.name, "recipe travels");
        eq("", back.dishPhotoPath, "photos stay home");
        eq(0, back.rating, "your stars stay home");
        boolean threw = false;
        try { Codec.recipeFromFile(Codec.settingsToJson(new Settings())); } catch (IllegalArgumentException e) { threw = true; }
        yes(threw, "settings file isn't a recipe");

        String off = "{\"code\":\"5000000000000\",\"status\":1,\"product\":{\"product_name\":\"Chopped  Tomatoes\",\"quantity\":\"400 g\"}}";
        eq("Chopped Tomatoes", Barcodes.nameFrom(off), "barcode name");
        eq("400 g", Barcodes.quantityFrom(off), "barcode quantity");
        eq("", Barcodes.nameFrom("{\"status\":0}"), "unknown barcode");
        yes(Barcodes.lookupUrl("50-00 1").contains("/product/50001.json"), "digits only");

        KitchenData d = sampleData();
        LocalDate today = LocalDate.parse("2026-12-07");
        eq(null, Tonight.pick(d, today), "nothing planned");
        d.plan = new WeekPlan();
        PlannedMeal a = new PlannedMeal("salmon"); a.day = "2026-12-09"; d.plan.meals.add(a);
        PlannedMeal b = new PlannedMeal("tikka"); d.plan.meals.add(b);
        PlannedMeal c = new PlannedMeal("bolognese"); c.day = "2026-12-06"; d.plan.meals.add(c); // missed
        eq("salmon", Tonight.pick(d, today).recipe.id, "next dated meal");
        eq("Wed 9 Dec", Tonight.pick(d, today).when, "its day");
        a.day = "2026-12-07";
        eq("Tonight", Tonight.pick(d, today).when, "tonight");
        a.cookedOn = "2026-12-07";
        eq("Next up", Tonight.pick(d, today).when, "then the undated one");
    }

    static void webImport() {
        // An invented page laid out the way recipe sites describe recipes for search engines
        String html = "<html><head><title>x</title>"
                + "<script type=\"application/ld+json\">{\"@context\":\"https://schema.org\",\"@graph\":["
                + "{\"@type\":\"WebSite\",\"name\":\"Example\"},"
                + "{\"@type\":[\"Recipe\"],\"name\":\"Speedy Prawn &amp; Pea Risotto\","
                + "\"image\":[{\"@type\":\"ImageObject\",\"url\":\"https://example.com/risotto.jpg\"}],"
                + "\"prepTime\":\"PT10M\",\"cookTime\":\"PT1H5M\",\"recipeYield\":\"Serves 4\","
                + "\"recipeCuisine\":\"italian\","
                + "\"recipeIngredient\":[\"300g risotto rice\",\"200g frozen peas\",\"&frac12; lemon, juiced\"],"
                + "\"recipeInstructions\":[{\"@type\":\"HowToSection\",\"name\":\"Method\",\"itemListElement\":["
                + "{\"@type\":\"HowToStep\",\"text\":\"Soften the onion.\"},"
                + "{\"@type\":\"HowToStep\",\"text\":\"Add the rice &amp; stock, <b>stirring</b>.\"}]}]}"
                + "]}</script></head><body></body></html>";
        RecipeWebParser.Imported im = RecipeWebParser.fromHtml(html, "https://example.com/risotto", new Settings());
        yes(im != null, "found the recipe");
        eq("Speedy Prawn & Pea Risotto", im.recipe.name, "name with & decoded");
        eq(3, im.recipe.ingredients.size(), "ingredients");
        eq(0.5, im.recipe.ingredients.get(2).quantity, "½ read");
        eq(2, im.recipe.method.size(), "steps inside a section");
        eq("Add the rice & stock, stirring.", im.recipe.method.get(1), "tags removed");
        eq(10, im.recipe.prepMinutes, "prep");
        eq(65, im.recipe.cookMinutes, "cook");
        eq(4, im.recipe.serves, "serves");
        eq("Italian", im.recipe.cuisine, "cuisine matched to your list");
        eq("Seafood", im.recipe.protein, "protein guessed");
        eq("https://example.com/risotto.jpg", im.imageUrl, "picture");
        eq(null, RecipeWebParser.fromHtml("<html>no recipe here</html>", "u", new Settings()), "no recipe, null");
        String plain = "<script type='application/ld+json'>[{\"@type\":\"Recipe\",\"name\":\"Soup\","
                + "\"recipeInstructions\":\"1. Chop.\\n2. Boil.\"}]</script>";
        eq(2, RecipeWebParser.fromHtml(plain, "u", new Settings()).recipe.method.size(), "steps from plain text");
    }

    static void portionsAndAutoPlan() {
        Recipe tikka = RecipeTextParser.parse(PHOTO, new Settings()); // serves 4
        Recipe forTwo = Portions.scaled(tikka, Portions.factor(tikka, 2, false));
        eq(2, forTwo.serves, "serves 2");
        eq(250.0, forTwo.ingredients.get(3).quantity, "500g chicken halved");
        eq("250g skinless chicken breasts, cut into chunks", forTwo.ingredients.get(3).text, "line rewritten");
        eq("Salt and pepper", forTwo.ingredients.get(7).text, "no amount, unchanged");
        eq(1.0, Portions.factor(tikka, 2, true), "double batch for 2 = the whole recipe (4 portions)");
        Recipe unknown = new Recipe();
        eq(1.0, Portions.factor(unknown, 6, false), "no 'serves', left as written");

        PlannedMeal m = new PlannedMeal("x");
        Settings s = new Settings();
        eq(2, Portions.people(m, s), "household size by default");
        m.people = 5;
        eq(5, Portions.people(m, s), "meal's own number");

        KitchenData d = sampleData();
        d.settings.householdSize = 2;
        d.plan = new WeekPlan();
        PlannedMeal t = new PlannedMeal("tikka");
        d.plan.meals.add(t);
        eq("250g", find(ShoppingList.build(d), "chicken breast").amount, "shopping scaled to 2 people");
        t.doubleBatch = true;
        eq("500g", find(ShoppingList.build(d), "chicken breast").amount, "double batch buys twice as much");

        KitchenData k = sampleData();
        PantryItem salmon = new PantryItem(); salmon.name = "salmon"; k.pantry.add(salmon);
        List<PlannedMeal> week = Planner.autoWeek(k, 3, LocalDate.parse("2026-12-08"), new Random(4));
        eq(3, week.size(), "three meals");
        eq("2026-12-08", week.get(0).day, "starts on the first day");
        eq("2026-12-10", week.get(2).day, "one a day");
        eq("salmon", week.get(0).recipeId, "uses what's in the kitchen first");
        eq(2, Planner.autoWeek(k, 2, LocalDate.parse("2026-12-08"), new Random(1)).size(), "asks for 2, gets 2");

        Recipe withExtras = new Recipe();
        withExtras.collections.add("Fakeaways"); withExtras.sourceUrl = "https://example.com/r";
        Recipe back = Codec.recipeFrom(Json.obj(Json.parse(Json.write(Codec.recipe(withExtras)))));
        eq("Fakeaways", back.collections.get(0), "collections saved");
        eq("https://example.com/r", back.sourceUrl, "source saved");
    }

    static void bothShopping() {
        // Lewis ticks onions while Emily ticks mince: both ticks survive
        KitchenData lewis = new KitchenData(), emily = new KitchenData();
        lewis.shoppingTicked.add("onion");
        emily.shoppingTicked.add("beef mince");
        for (Map.Entry<String, String> e : SyncParts.split(lewis).get(SyncParts.STATE).entrySet()) {
            if (e.getKey().startsWith(SyncParts.TICK)) SyncParts.apply(emily, SyncParts.STATE, e.getKey(), e.getValue());
        }
        yes(emily.shoppingTicked.contains("onion") && emily.shoppingTicked.contains("beef mince"), "both ticks kept");
        SyncParts.apply(emily, SyncParts.STATE, SyncParts.TICK + "onion", null);
        no(emily.shoppingTicked.contains("onion"), "untick syncs");

        KitchenData old = new KitchenData();
        SyncParts.apply(old, SyncParts.STATE, SyncParts.STATE_ID,
                "{\"settings\":{},\"plan\":{\"createdOn\":\"2026-12-01\",\"meals\":[]},\"shoppingTicked\":[\"milk\"]}");
        yes(old.plan != null && old.shoppingTicked.contains("milk"), "older phones' state still understood");
    }

    static void dishArt() {
        String[] names = {"Chicken Tikka Masala", "Spaghetti Bolognese", "Tomato Soup", "Greek Salad",
                "Chicken Chow Mein", "Beef Chilli", "Cottage Pie", "Lemon Salmon", "Pizza", "Fajitas",
                "Full English Breakfast", "Roast Chicken", "Cheesecake", "Burger", "Paella"};
        for (String n : names) {
            Recipe r = new Recipe();
            r.name = n;
            DishArt.Art a = DishArt.compose(r);
            yes(a.dish.size() > 5, "picture for " + n);
            String svg = DishArt.toSvg(a, 300, 200);
            yes(svg.startsWith("<svg") && svg.endsWith("</svg>"), "svg for " + n);
        }
        eq("curry", DishArt.kind(withName("Chicken Tikka Masala")), "curry kind");
        eq("pasta", DishArt.kind(withName("Spag Bol with spaghetti")), "pasta kind");
        eq("plate", DishArt.kind(withName("Mum's Sunday Special")), "plate by default");
        Recipe r = withName("Chilli");
        eq(DishArt.toSvg(DishArt.compose(r), 100, 100), DishArt.toSvg(DishArt.compose(r), 100, 100), "same recipe, same picture");
    }

    static Recipe withName(String n) {
        Recipe r = new Recipe();
        r.name = n;
        return r;
    }

    static void oldSynsMoveToNotes() {
        Recipe r = Codec.recipeFrom(Json.obj(Json.parse("{\"id\":\"x\",\"name\":\"Old\",\"syns\":2.5}")));
        eq("Syns: 2.5", r.notes, "old syns field moved to notes");
    }

    static void recipeLook() {
        Recipe r = new Recipe();
        r.name = "Chicken Tikka Masala";
        eq("🍛", RecipeLook.emoji(r), "curry emoji wins over chicken");
        r.name = "Lemon Salmon";
        eq("🐟", RecipeLook.emoji(r), "salmon emoji");
        r.name = "Mum's Special"; r.protein = "Beef";
        eq("🥩", RecipeLook.emoji(r), "falls back to protein");
        r.name = "Pierogi"; r.protein = "";
        eq("🍽️", RecipeLook.emoji(r), "plate when nothing fits");
        r.name = "Eggplant parm";
        no("🍳".equals(RecipeLook.emoji(r)), "'egg' must be a whole word");
        Recipe a = new Recipe(); a.cuisine = "Indian"; a.name = "x";
        Recipe b = new Recipe(); b.cuisine = "indian"; b.name = "y";
        eq(RecipeLook.palette(a), RecipeLook.palette(b), "same cuisine, same colours");

        Recipe withPhotos = new Recipe();
        withPhotos.photoPath = "/p/1.jpg"; withPhotos.extraPhotos.add("/p/2.jpg"); withPhotos.dishPhotoPath = "/p/d.jpg";
        Recipe back = Codec.recipeFrom(Json.obj(Json.parse(Json.write(Codec.recipe(withPhotos)))));
        eq(2, back.pagePhotos().size(), "pages survive saving");
        eq("/p/d.jpg", back.dishPhotoPath, "dish photo survives saving");
    }

    // ---------- tiny assert helpers ----------

    static ShoppingItem find(List<ShoppingItem> items, String key) {
        for (ShoppingItem i : items) if (i.key.equals(key)) return i;
        return null;
    }

    static void eq(Object expected, Object actual, String what) {
        boolean ok = expected == null ? actual == null : expected.equals(actual);
        if (ok) passed++; else { failed++; System.out.println("FAIL " + what + ": expected <" + expected + "> got <" + actual + ">"); }
    }

    static void yes(boolean b, String what) { eq(true, b, what); }

    static void no(boolean b, String what) { eq(false, b, what); }
}
