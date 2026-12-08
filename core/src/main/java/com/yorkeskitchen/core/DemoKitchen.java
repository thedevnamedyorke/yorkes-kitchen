package com.yorkeskitchen.core;

import java.time.LocalDate;

/**
 * A made-up kitchen for demo mode: recipes, a week's plan, a stocked fridge and some
 * history, so the app can be shown off (or recorded) without anyone's own data.
 * Everything here is invented for the demo.
 */
public final class DemoKitchen {
    private DemoKitchen() {}

    public static KitchenData make(LocalDate today) {
        KitchenData d = new KitchenData();
        Recipe chilli = recipe(d, "Smoky Bean And Beef Chilli", "Mexican", "Beef", 10, 35, 5, true,
                new String[]{"500g lean beef mince (5% fat or less)", "1 onion, chopped", "2 peppers, deseeded and sliced",
                        "400g can chopped tomatoes", "400g can kidney beans, drained", "2 tsp smoked paprika",
                        "1 tsp ground cumin", "1 beef stock cube", "low-calorie cooking spray"},
                new String[]{"Spray a large pan with low-calorie cooking spray and brown the mince over a high heat.",
                        "Add the onion and peppers and cook for 5 minutes until softened.",
                        "Stir in the spices, then the tomatoes, beans and crumbled stock cube with 150ml water.",
                        "Simmer for 25 minutes until thick. Serve with rice or a jacket potato."});
        Recipe curry = recipe(d, "Speedy Chicken Tikka Traybake", "Indian", "Chicken", 15, 30, 4, true,
                new String[]{"4 skinless chicken breasts, diced", "150g fat-free natural yogurt", "2 tbsp tikka spice blend",
                        "1 red onion, cut into wedges", "1 courgette, chopped", "200g cherry tomatoes", "fresh coriander, to serve"},
                new String[]{"Mix the yogurt and spices, then stir in the chicken and leave for 10 minutes.",
                        "Heat the oven to 200C. Spread the chicken and veg over a lined tray.",
                        "Roast for 25-30 minutes until the chicken is cooked through and charred at the edges.",
                        "Scatter over the coriander and serve."});
        Recipe pasta = recipe(d, "Roasted Tomato And Basil Pasta", "Italian", "Veggie", 5, 25, 4, false,
                new String[]{"300g dried pasta", "400g cherry tomatoes", "2 garlic cloves, crushed", "1 tsp dried oregano",
                        "a handful of fresh basil", "40g reduced-fat mozzarella, torn"},
                new String[]{"Roast the tomatoes, garlic and oregano at 200C for 20 minutes until bursting.",
                        "Meanwhile cook the pasta following the pack instructions.",
                        "Toss the pasta with the tomatoes and basil, then top with the mozzarella."});
        Recipe salmon = recipe(d, "Lemon And Herb Salmon Parcels", "British", "Fish", 10, 20, 5, false,
                new String[]{"2 salmon fillets", "1 lemon, sliced", "200g green beans, trimmed", "150g new potatoes, halved",
                        "1 tbsp fresh dill, chopped"},
                new String[]{"Boil the potatoes for 12 minutes, then drain.",
                        "Lay each salmon fillet on foil with the beans, lemon and dill, and fold into a parcel.",
                        "Bake at 200C for 15-18 minutes. Serve with the potatoes."});
        Recipe stirfry = recipe(d, "Sticky Pork Stir-Fry", "Chinese", "Pork", 10, 15, 4, false,
                new String[]{"300g pork loin steaks, fat removed, cut into strips", "1 tbsp soy sauce", "1 tbsp honey",
                        "1 tsp ginger paste", "300g stir-fry vegetables", "150g dried rice noodles"},
                new String[]{"Cook the noodles following the pack instructions.",
                        "Fry the pork in a hot pan with cooking spray for 4 minutes.",
                        "Add the veg, then the soy sauce, honey and ginger, and toss for 3 minutes. Stir through the noodles."});
        Recipe soup = recipe(d, "Hearty Lentil And Carrot Soup", "British", "Veggie", 10, 30, 3, false,
                new String[]{"150g red lentils", "3 carrots, chopped", "1 onion, chopped", "1 tsp ground cumin",
                        "1.2 litres vegetable stock"},
                new String[]{"Soften the onion and carrots in a pan sprayed with cooking spray.",
                        "Add the cumin, lentils and stock, and simmer for 25 minutes.",
                        "Blend until smooth and season to taste."});
        Recipe fakeaway = recipe(d, "Crispy Chicken Fakeaway Burgers", "American", "Chicken", 15, 25, 4, true,
                new String[]{"2 skinless chicken breasts", "1 egg, beaten", "60g wholemeal breadcrumbs", "1 tsp garlic granules",
                        "2 wholemeal rolls", "lettuce and sliced tomato"},
                new String[]{"Flatten the chicken, dip in egg, then coat in the breadcrumbs mixed with garlic.",
                        "Bake at 200C for 20-25 minutes, turning once.",
                        "Serve in the rolls with lettuce and tomato."});
        Recipe risotto = recipe(d, "Mushroom And Pea Risotto", "Italian", "Veggie", 10, 30, 0, false,
                new String[]{"200g risotto rice", "250g chestnut mushrooms, sliced", "150g frozen peas", "1 onion, chopped",
                        "1 litre vegetable stock", "20g parmesan, grated"},
                new String[]{"Fry the onion and mushrooms in cooking spray for 5 minutes.",
                        "Stir in the rice, then add the stock a ladle at a time over 20 minutes.",
                        "Stir in the peas for the last 3 minutes, then the parmesan."});
        salmon.collections.add("Fish Friday");
        chilli.collections.add("Batch cook");
        soup.collections.add("Batch cook");
        risotto.checked = false; // shows how a recipe read from a photo looks

        d.plan = new WeekPlan();
        d.plan.createdOn = today.toString();
        plan(d, chilli, today);
        plan(d, salmon, today.plusDays(1));
        plan(d, curry, today.plusDays(3));
        plan(d, pasta, today.plusDays(5));

        cooked(d, curry, today.minusDays(3), 5, "Extra chilli next time");
        cooked(d, stirfry, today.minusDays(5), 4, "");
        cooked(d, fakeaway, today.minusDays(8), 5, "Kids loved it");
        cooked(d, chilli, today.minusDays(12), 5, "");
        cooked(d, soup, today.minusDays(15), 3, "");

        pantry(d, "chicken breast", "Fridge", "2", today);
        pantry(d, "onion", "Cupboard", "3", today);
        pantry(d, "chopped tomatoes", "Cupboard", "4 tins", today);
        pantry(d, "basmati rice", "Cupboard", "1kg", today);
        pantry(d, "frozen peas", "Freezer", "1 bag", today);
        pantry(d, "fat-free natural yogurt", "Fridge", "500g", today);

        PreparedMeal ready = new PreparedMeal();
        ready.name = "Smoky Bean And Beef Chilli";
        ready.recipeId = chilli.id;
        ready.portions = 2;
        ready.madeOn = today.minusDays(12).toString();
        d.prepared.add(ready);
        return d;
    }

    private static Recipe recipe(KitchenData d, String name, String cuisine, String protein, int prep, int cook,
                                 int rating, boolean favourite, String[] ingredients, String[] steps) {
        Recipe r = new Recipe();
        r.name = name;
        r.cuisine = cuisine;
        r.protein = protein;
        r.prepMinutes = prep;
        r.cookMinutes = cook;
        r.serves = 2;
        r.rating = rating;
        r.favourite = favourite;
        for (String i : ingredients) r.ingredients.add(Ingredient.of(i));
        for (String s : steps) r.method.add(s);
        d.recipes.add(r);
        return r;
    }

    private static void plan(KitchenData d, Recipe r, LocalDate day) {
        PlannedMeal m = new PlannedMeal(r.id);
        m.day = day.toString();
        d.plan.meals.add(m);
    }

    private static void cooked(KitchenData d, Recipe r, LocalDate on, int rating, String note) {
        HistoryEntry h = new HistoryEntry();
        h.recipeId = r.id;
        h.recipeName = r.name;
        h.date = on.toString();
        h.rating = rating;
        h.note = note;
        d.history.add(h);
    }

    private static void pantry(KitchenData d, String name, String where, String amount, LocalDate today) {
        PantryItem p = new PantryItem();
        p.name = name;
        p.location = where;
        p.amount = amount;
        p.addedOn = today.toString();
        d.pantry.add(p);
    }
}
