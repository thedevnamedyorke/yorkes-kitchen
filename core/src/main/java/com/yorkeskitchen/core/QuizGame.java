package com.yorkeskitchen.core;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * "Who said it?": a game for two phones. Each question is about food and home
 * ("Pineapple on pizza?"). Each of you answers it for yourself, and guesses what the other
 * answered. A point for every right guess; at the end, who knows who best.
 *
 * The two of you play at your own speed: a question's answers are shown as soon as you've
 * both answered it. The rules are all here (tested); the app's QuizLive only sends the
 * pieces through the household sync.
 */
public final class QuizGame {

    /** One question and its answers to pick from. */
    public static final class Question {
        public final String id, text;
        public final List<String> options;

        Question(String id, String text, String... options) {
            this.id = id;
            this.text = text;
            this.options = List.of(options);
        }
    }

    /** The questions, all invented for the app. Ids stay the same so old games still read. */
    public static final List<Question> BANK = List.of(
            new Question("q1", "Pineapple on pizza?", "Yes, love it", "Absolutely not"),
            new Question("q2", "Best crisp flavour?", "Salt & vinegar", "Cheese & onion", "Ready salted", "Prawn cocktail"),
            new Question("q3", "The perfect Sunday dinner is…", "Roast chicken", "Roast beef", "Roast pork", "Nut roast"),
            new Question("q4", "Chips: what goes on them?", "Salt & vinegar", "Ketchup", "Mayo", "Gravy"),
            new Question("q5", "Breakfast on a lazy Saturday?", "Full English", "Bacon sandwich", "Pancakes", "Just coffee"),
            new Question("q6", "How spicy do you like a curry?", "Korma, please", "Tikka masala", "Madras", "Vindaloo, bring it on"),
            new Question("q7", "Takeaway night: what are we having?", "Chinese", "Indian", "Pizza", "Fish & chips"),
            new Question("q8", "Tea or coffee?", "Tea", "Coffee", "Neither", "Both, all day"),
            new Question("q9", "How do you take your tea?", "Milk, no sugar", "Milk and sugar", "Black", "I don't drink tea"),
            new Question("q10", "Steak: how should it be cooked?", "Rare", "Medium", "Well done", "No steak for me"),
            new Question("q11", "Best pudding?", "Sticky toffee", "Apple crumble", "Cheesecake", "Chocolate brownie"),
            new Question("q12", "Mushrooms?", "Love them", "Only cooked", "Pick them out", "Never"),
            new Question("q13", "Who's the better cook in this house?", "Me", "The other one", "We're equal", "The microwave"),
            new Question("q14", "Who leaves more washing up?", "Me", "The other one", "We're as bad as each other"),
            new Question("q15", "Brown sauce or ketchup?", "Brown sauce", "Ketchup", "Both", "Neither"),
            new Question("q16", "Favourite thing on a pizza?", "Pepperoni", "Ham & pineapple", "Mushroom", "Just cheese"),
            new Question("q17", "Eggs, how?", "Fried", "Scrambled", "Poached", "Boiled with soldiers"),
            new Question("q18", "Late-night snack?", "Toast", "Crisps", "Chocolate", "Cheese & crackers"),
            new Question("q19", "Marmite?", "Love it", "Hate it", "Never tried it"),
            new Question("q20", "Best meal of the day?", "Breakfast", "Lunch", "Dinner", "Snacks count"),
            new Question("q21", "Coriander tastes like…", "Fresh and lovely", "Soap"),
            new Question("q22", "Christmas dinner: the best bit?", "Roast potatoes", "Pigs in blankets", "Stuffing", "Sprouts (really)"),
            new Question("q23", "Gravy: how much?", "A drizzle", "A good pour", "Drowning in it"),
            new Question("q24", "Fizzy drink of choice?", "Cola", "Lemonade", "Orange", "Sparkling water"),
            new Question("q25", "Cereal goes…", "Milk first", "Cereal first", "Dry, no milk", "I don't eat cereal"),
            new Question("q26", "Fanciest thing you'd cook to impress?", "Beef Wellington", "Homemade pasta", "A curry from scratch", "Reservations"),
            new Question("q27", "Olives?", "Love them", "Green only", "Black only", "No thanks"),
            new Question("q28", "Chocolate: which kind?", "Milk", "Dark", "White", "Anything with caramel"),
            new Question("q29", "Cheese on toast or beans on toast?", "Cheese on toast", "Beans on toast", "Cheese AND beans"),
            new Question("q30", "Burger order?", "Plain cheeseburger", "Everything on it", "Chicken burger", "Veggie burger"),
            new Question("q31", "Ice cream flavour?", "Vanilla", "Chocolate", "Strawberry", "Mint choc chip"),
            new Question("q32", "Who's more likely to eat the last biscuit?", "Me", "The other one", "The dogs"),
            new Question("q33", "Favourite cuisine?", "Italian", "Indian", "Chinese", "Mexican"),
            new Question("q34", "Prawns?", "Love them", "In a curry only", "Prawn cocktail only", "Never"),
            new Question("q35", "Sandwich bread?", "White", "Brown", "Seeded", "Wrap instead"),
            new Question("q36", "Weeknight dinner should take…", "Under 20 minutes", "About half an hour", "An hour is fine", "Whatever it takes"),
            new Question("q37", "Leftovers for lunch?", "Yes please", "Only if they're good", "Never"),
            new Question("q38", "Who does the food shop better?", "Me", "The other one", "Online, obviously"),
            new Question("q39", "Pasta shape?", "Spaghetti", "Penne", "Fusilli", "Tagliatelle"),
            new Question("q40", "Toast is best with…", "Butter", "Jam", "Peanut butter", "Marmite"),
            new Question("q41", "Picnic or barbecue?", "Picnic", "Barbecue", "Neither, too many wasps"),
            new Question("q42", "Best sandwich filling?", "Cheese & pickle", "BLT", "Chicken mayo", "Tuna"),
            new Question("q43", "Something new on a menu: try it?", "Always", "Sometimes", "Stick to what I know"),
            new Question("q44", "Soup: chunky or smooth?", "Chunky", "Smooth", "Don't care, bread's the point"),
            new Question("q45", "Biggest cooking crime?", "Burnt toast", "Overcooked pasta", "Unsalted chips", "Raw-ish chicken"),
            new Question("q46", "Best biscuit to dunk?", "Chocolate digestive", "Rich tea", "Hobnob", "Custard cream"),
            new Question("q47", "Jam or cream first on a scone?", "Jam first", "Cream first", "Whatever, just give me the scone"),
            new Question("q48", "Favourite roast potato style?", "Extra crispy", "Fluffy inside", "Both, obviously", "I prefer mash"),
            new Question("q49", "Hot dinner on a hot day?", "Yes, always", "Salad weather only", "Barbecue counts"),
            new Question("q50", "Spicy food tolerance?", "Mild please", "A bit of a kick", "Hot", "Make me cry"),
            new Question("q51", "Best takeaway side?", "Prawn crackers", "Onion bhaji", "Garlic bread", "Chips"),
            new Question("q52", "Midnight fridge raid target?", "Cheese", "Leftovers", "Cold pizza", "Yoghurt"),
            new Question("q53", "Would you eat a bug for £100?", "Yes, easy money", "Only if it's cooked", "Absolutely not"),
            new Question("q54", "Favourite thing to put on a jacket potato?", "Beans & cheese", "Tuna mayo", "Chilli", "Just butter"),
            new Question("q55", "Best fruit?", "Strawberries", "Mango", "Apples", "Grapes"),
            new Question("q56", "Worst vegetable?", "Sprouts", "Celery", "Beetroot", "Aubergine"),
            new Question("q57", "Bread: crusts on or off?", "On", "Off", "Depends on the bread"),
            new Question("q58", "Doughnut filling?", "Jam", "Custard", "Chocolate", "No filling, just sugar"),
            new Question("q59", "Hot chocolate topping?", "Marshmallows", "Whipped cream", "Both", "Nothing"),
            new Question("q60", "Your signature dish?", "Spag bol", "Curry", "Stir fry", "Toast"),
            new Question("q61", "Cook with music on?", "Always", "Sometimes", "Silence please"),
            new Question("q62", "Recipe follower or freestyle?", "Follow it exactly", "Roughly follow it", "Freestyle all the way"),
            new Question("q63", "Messiest cook in the house?", "Me", "The other one", "We're both chaos"),
            new Question("q64", "Favourite crisp brand?", "Walkers", "Pringles", "McCoy's", "Supermarket own brand"),
            new Question("q65", "Popcorn?", "Sweet", "Salted", "Toffee", "Sweet & salty mix"),
            new Question("q66", "Peas: garden or mushy?", "Garden peas", "Mushy peas", "Neither"),
            new Question("q67", "Best kind of potato?", "Chips", "Mash", "Roast", "Wedges"),
            new Question("q68", "Ideal Friday night?", "Takeaway", "Fakeaway at home", "Out for dinner", "Whatever's in the fridge"),
            new Question("q69", "What's always in your basket?", "Crisps", "Chocolate", "Fruit", "Bread"),
            new Question("q70", "Garlic: how much?", "A little", "A lot", "Double whatever the recipe says"),
            new Question("q71", "Favourite herb?", "Basil", "Coriander", "Parsley", "Rosemary"),
            new Question("q72", "Fish & chips: what fish?", "Cod", "Haddock", "Plaice", "Just the chips"),
            new Question("q73", "Sweet or savoury breakfast?", "Sweet", "Savoury", "Both"),
            new Question("q74", "Best curry?", "Tikka masala", "Korma", "Jalfrezi", "Thai green"),
            new Question("q75", "Best sauce for pasta?", "Tomato", "Pesto", "Creamy carbonara", "Cheese"),
            new Question("q76", "Would you rather give up?", "Chocolate", "Cheese", "Bread", "Crisps"),
            new Question("q77", "Lunch at work?", "Packed lunch", "Meal deal", "Leftovers", "Skip it"),
            new Question("q78", "Best meal deal snack?", "Crisps", "Fruit", "Chocolate bar", "Pasta pot"),
            new Question("q79", "Best meal deal drink?", "Fizzy drink", "Water", "Smoothie", "Coffee"),
            new Question("q80", "Eat in front of the TV?", "Always", "Weekends only", "Never, table please"),
            new Question("q81", "Fruit in a savoury dish?", "Love it", "Sometimes", "Absolutely not"),
            new Question("q82", "Who decides what's for dinner more?", "Me", "The other one", "The app!"),
            new Question("q83", "Who's the fussier eater?", "Me", "The other one", "Neither of us"),
            new Question("q84", "Who'd win a bake-off?", "Me", "The other one", "Nobody, call the fire brigade"),
            new Question("q85", "Who eats faster?", "Me", "The other one", "We're as quick as each other"),
            new Question("q86", "Who's more likely to burn something?", "Me", "The other one", "Both, often"),
            new Question("q87", "Who's better at chopping onions?", "Me", "The other one", "Neither, we cry"),
            new Question("q88", "Who's more likely to try a weird food abroad?", "Me", "The other one", "Neither of us"),
            new Question("q89", "Who loves cheese more?", "Me", "The other one", "Equal cheese love"),
            new Question("q90", "Who snacks more?", "Me", "The other one", "It's a tie"),
            new Question("q91", "Who's in charge of the barbecue?", "Me", "The other one", "Nobody trusts either of us"),
            new Question("q92", "Who's better at making a cup of tea?", "Me", "The other one", "Equally good"),
            new Question("q93", "Who hogs the last roast potato?", "Me", "The other one", "We split it"),
            new Question("q94", "Who'd survive longer on a desert island?", "Me", "The other one", "Neither, we'd starve"),
            new Question("q95", "Who's more likely to order the same thing every time?", "Me", "The other one", "Both of us"),
            new Question("q96", "Dream holiday food?", "Italian pasta", "Spanish tapas", "Thai street food", "Full English abroad"),
            new Question("q97", "Favourite cheese?", "Cheddar", "Brie", "Mozzarella", "Stilton"),
            new Question("q98", "Toast: how done?", "Barely toasted", "Golden", "Dark", "Practically charcoal"),
            new Question("q99", "Best way to eat a Creme Egg?", "Bite it", "Lick the middle out", "Two bites, done"),
            new Question("q100", "Favourite sweet?", "Wine gums", "Jelly babies", "Fruit pastilles", "Sour ones"),
            new Question("q101", "Bacon: crispy or soft?", "Crispy", "Soft", "In between"),
            new Question("q102", "Sausages: which kind?", "Pork", "Cumberland", "Chicken", "Veggie"),
            new Question("q103", "Sausage roll or pasty?", "Sausage roll", "Pasty", "Both, please"),
            new Question("q104", "Ketchup in the fridge or cupboard?", "Fridge", "Cupboard"),
            new Question("q105", "Butter: hard or spreadable?", "Proper butter", "Spreadable", "Whatever's open"),
            new Question("q106", "Milk?", "Full fat", "Semi-skimmed", "Skimmed", "Oat or plant milk"),
            new Question("q107", "Favourite soup?", "Tomato", "Chicken", "Leek & potato", "Minestrone"),
            new Question("q108", "Bread or rice with curry?", "Naan", "Rice", "Both", "Chips (don't judge)"),
            new Question("q109", "Favourite noodles?", "Egg noodles", "Rice noodles", "Instant noodles", "Udon"),
            new Question("q110", "Chinese takeaway order?", "Sweet & sour chicken", "Chow mein", "Salt & pepper chicken", "Crispy duck"),
            new Question("q111", "Pizza base?", "Thin & crispy", "Deep pan", "Stuffed crust"),
            new Question("q112", "Pizza slice: eat the crust?", "Yes", "No, leave it", "Dip it in something"),
            new Question("q113", "Best Sunday dinner extra?", "Yorkshire pudding", "Cauliflower cheese", "Stuffing", "Extra gravy"),
            new Question("q114", "Yorkshire puddings with every roast?", "Yes, every roast", "Only with beef", "Not needed"),
            new Question("q115", "Best type of chocolate bar?", "Twix", "KitKat", "Dairy Milk", "Snickers"),
            new Question("q116", "Fondue night?", "Cheese", "Chocolate", "Both", "Neither"),
            new Question("q117", "Most overrated food?", "Avocado toast", "Sushi", "Kale", "Truffle anything"),
            new Question("q118", "Most underrated food?", "Beans on toast", "Sardines", "Cabbage", "Spam"),
            new Question("q119", "Snack while cooking?", "Always", "Just a taste", "Never"),
            new Question("q120", "Washing up: straight away or later?", "Straight away", "After a sit down", "Tomorrow problem"),
            new Question("q121", "Dishwasher loading?", "There's a system", "Just throw it in", "We don't have one"),
            new Question("q122", "Stack of pancakes topping?", "Lemon & sugar", "Nutella", "Syrup", "Bacon & syrup"),
            new Question("q123", "Pancake Day: who flips?", "Me", "The other one", "We take turns"),
            new Question("q124", "Easter: best egg?", "Milk chocolate", "Dark chocolate", "Creme Egg", "Mini Eggs"),
            new Question("q125", "Halloween treat?", "Toffee apple", "Chocolate", "Sweets", "Pumpkin pie"),
            new Question("q126", "Bonfire night food?", "Hot dog", "Jacket potato", "Toffee", "Soup in a flask"),
            new Question("q127", "Birthday cake flavour?", "Chocolate", "Victoria sponge", "Carrot cake", "Red velvet"),
            new Question("q128", "Best café order?", "Latte", "Cappuccino", "Tea", "Hot chocolate"),
            new Question("q129", "Best coffee shop snack?", "Cake", "Toastie", "Croissant", "Cookie"),
            new Question("q130", "Brunch order?", "Eggs Benedict", "Avocado toast", "Full English", "Pancakes"),
            new Question("q131", "Wedding food dream?", "Hog roast", "Three-course meal", "Pizza van", "Afternoon tea"),
            new Question("q132", "Afternoon tea: best bit?", "Sandwiches", "Scones", "Little cakes", "The tea itself"),
            new Question("q133", "Best picnic food?", "Scotch eggs", "Sandwiches", "Sausage rolls", "Strawberries"),
            new Question("q134", "Best barbecue food?", "Burgers", "Sausages", "Chicken", "Halloumi"),
            new Question("q135", "Kebab after a night out?", "Doner", "Chicken shish", "Chips instead", "Straight home"),
            new Question("q136", "Healthy swap you secretly hate?", "Cauliflower rice", "Courgetti", "Diet fizzy drinks", "Low-fat cheese"),
            new Question("q137", "Would you eat the same dinner every day for a month?", "Yes, easily", "For the right dinner", "Never"),
            new Question("q138", "Leftover curry next day?", "Better cold", "Better reheated", "Not a leftover fan"),
            new Question("q139", "Fridge staple you'd panic without?", "Milk", "Cheese", "Butter", "Eggs"),
            new Question("q140", "Cupboard staple you'd panic without?", "Pasta", "Rice", "Tinned tomatoes", "Stock cubes"),
            new Question("q141", "Spice you use most?", "Paprika", "Cumin", "Chilli flakes", "Garlic granules"),
            new Question("q142", "Best condiment?", "Mayo", "Ketchup", "Mustard", "Sriracha"),
            new Question("q143", "Mustard?", "English", "Dijon", "Wholegrain", "None"),
            new Question("q144", "Pickles?", "Love them", "On a burger only", "No thanks"),
            new Question("q145", "Beetroot?", "Love it", "Pickled only", "Never"),
            new Question("q146", "Hot or cold cereal?", "Hot (porridge)", "Cold", "Don't eat cereal"),
            new Question("q147", "Porridge topping?", "Honey", "Fruit", "Golden syrup", "Jam"),
            new Question("q148", "Best sandwich bread for a bacon butty?", "White bread", "Brown bread", "A bap", "A croissant"),
            new Question("q149", "Brown sauce or red on a bacon butty?", "Brown", "Red", "Neither"),
            new Question("q150", "Tuna: mayo or sweetcorn?", "Mayo", "Sweetcorn", "Both", "Neither"),
            new Question("q151", "Best jam?", "Strawberry", "Raspberry", "Apricot", "Marmalade"),
            new Question("q152", "Marmalade?", "Love it", "Only thick cut", "No thanks"),
            new Question("q153", "Best crumble topping extra?", "Oats", "Nuts", "Extra sugar", "Just plain"),
            new Question("q154", "Custard or cream?", "Custard", "Cream", "Ice cream", "All three"),
            new Question("q155", "Cold custard?", "Yes please", "Only warm", "No custard"),
            new Question("q156", "Trifle?", "Love it", "Only at Christmas", "No thanks"),
            new Question("q157", "Christmas pudding?", "Love it", "Once a year is fine", "Hate it"),
            new Question("q158", "Mince pies?", "Love them", "Only warm with cream", "Not for me"),
            new Question("q159", "Christmas leftovers sandwich?", "Turkey & stuffing", "Turkey & cranberry", "Everything in it", "Just turkey"),
            new Question("q160", "Boxing Day food?", "Leftovers", "Buffet", "Takeaway", "Cold meat & pickles"),
            new Question("q161", "New Year's Eve food?", "Party food", "Fancy meal out", "Takeaway", "Cheese board"),
            new Question("q162", "Cheese board: what crackers?", "Water biscuits", "Oatcakes", "Ritz", "Cream crackers"),
            new Question("q163", "Grapes with cheese?", "Yes", "Chutney instead", "Neither"),
            new Question("q164", "Chutney?", "Onion", "Mango", "Tomato", "No chutney"),
            new Question("q165", "Best cooking gadget?", "Air fryer", "Slow cooker", "Microwave", "Blender"),
            new Question("q166", "Air fryer: game changer?", "Life changing", "It's alright", "Don't have one"),
            new Question("q167", "Slow cooker meals?", "Love them", "Sometimes", "Never use it"),
            new Question("q168", "Microwave meals?", "Guilty pleasure", "In emergencies", "Never"),
            new Question("q169", "Frozen food hero?", "Fish fingers", "Chips", "Peas", "Pizza"),
            new Question("q170", "Fish finger sandwich?", "With ketchup", "With tartare", "With cheese", "Not a fan"),
            new Question("q171", "Beans: heated or cold from the tin?", "Heated", "Cold from the tin", "Depends"),
            new Question("q172", "Tinned spaghetti?", "Love it", "As a kid only", "No thanks"),
            new Question("q173", "Pot noodle flavour?", "Chicken & mushroom", "Bombay bad boy", "Beef & tomato", "Never had one"),
            new Question("q174", "Best potato snack?", "Hash browns", "Potato waffles", "Croquettes", "Smiley faces"),
            new Question("q175", "Toastie filling?", "Cheese & ham", "Cheese & beans", "Cheese & tomato", "Just cheese"),
            new Question("q176", "Grilled cheese with soup?", "Yes, perfect", "Soup's fine alone", "Neither"),
            new Question("q177", "Leftover pizza for breakfast?", "Yes, cold", "Yes, reheated", "No"),
            new Question("q178", "Restaurant: order first or last?", "First", "Last", "Whenever"),
            new Question("q179", "Restaurant: share food?", "Always share", "Sometimes", "Don't touch my plate"),
            new Question("q180", "Restaurant: try something new or favourite?", "New", "Favourite", "Ask the waiter"),
            new Question("q181", "Leave a tip?", "Always", "If service was good", "Only if it's not added"),
            new Question("q182", "Dessert at a restaurant?", "Always", "Sometimes", "Never, too full"),
            new Question("q183", "Starter at a restaurant?", "Always", "Only if sharing", "Skip to the main"),
            new Question("q184", "Food you'd never eat?", "Snails", "Liver", "Black pudding", "Oysters"),
            new Question("q185", "Black pudding?", "Love it", "Tried it, no", "Never tried it"),
            new Question("q186", "Haggis?", "Love it", "Tried it", "Never tried it", "Never will"),
            new Question("q187", "Sushi?", "Love it", "Only cooked rolls", "Never"),
            new Question("q188", "Spicy wings challenge?", "Bring it on", "Mild ones please", "No chance"),
            new Question("q189", "Eat breakfast every day?", "Always", "Sometimes", "Rarely"),
            new Question("q190", "Second breakfast?", "Every day", "At weekends", "What's that?"),
            new Question("q191", "Favourite smoothie?", "Strawberry & banana", "Tropical", "Green", "Don't like smoothies"),
            new Question("q192", "Squash or juice?", "Squash", "Juice", "Neither, water"),
            new Question("q193", "Orange juice: bits or smooth?", "Bits", "Smooth", "Don't drink it"),
            new Question("q194", "Fizzy water?", "Love it", "Sometimes", "Tastes like TV static"),
            new Question("q195", "Best ice lolly?", "Fab", "Calippo", "Magnum", "Twister"),
            new Question("q196", "Ice cream: cone or tub?", "Cone", "Tub", "Straight from the tub"),
            new Question("q197", "Ice cream sauce?", "Chocolate", "Strawberry", "Toffee", "No sauce"),
            new Question("q198", "99 Flake: eat the flake first?", "Flake first", "Save it for last", "Push it down"),
            new Question("q199", "Favourite bakery item?", "Sausage roll", "Steak bake", "Doughnut", "Cookie"),
            new Question("q200", "Scone: how do you say it?", "Rhymes with gone", "Rhymes with bone"),
            new Question("q201", "Favourite cake?", "Chocolate fudge", "Lemon drizzle", "Coffee & walnut", "Carrot"),
            new Question("q202", "Cupcakes or brownies?", "Cupcakes", "Brownies", "Both", "Neither"),
            new Question("q203", "Cookies: soft or crunchy?", "Soft", "Crunchy", "Gooey in the middle"),
            new Question("q204", "Raw cookie dough?", "Yes please", "Only a bit", "No"),
            new Question("q205", "Lick the spoon?", "Always", "Sometimes", "That's gross"),
            new Question("q206", "Who'd eat dessert first if allowed?", "Me", "The other one", "Both of us"),
            new Question("q207", "Best snack for a film night?", "Popcorn", "Sweets", "Crisps", "Nachos"),
            new Question("q208", "Best road trip snack?", "Crisps", "Sweets", "Sandwiches", "Service station food"),
            new Question("q209", "Service station meal?", "Burger", "Sandwich", "Coffee only", "Wait till home"),
            new Question("q210", "Best breakfast in bed?", "Croissants", "Bacon sandwich", "Pancakes", "Tea & toast"),
            new Question("q211", "Cooking for guests: stress or joy?", "Joy", "A bit of both", "Stress, pure stress"),
            new Question("q212", "Hosting style?", "Fancy dinner", "Big buffet", "Barbecue", "Order in"),
            new Question("q213", "Best party food?", "Mini sausage rolls", "Cheese & pineapple sticks", "Crisps & dips", "Vol-au-vents"),
            new Question("q214", "Best dip?", "Hummus", "Salsa", "Sour cream & chive", "Guacamole"),
            new Question("q215", "Garlic bread?", "With cheese", "Without", "Both, side by side"),
            new Question("q216", "Onion rings or chips?", "Onion rings", "Chips", "Both"),
            new Question("q217", "Gravy on chips?", "Yes", "Curry sauce instead", "Neither"),
            new Question("q218", "Chip shop extras?", "Curry sauce", "Mushy peas", "Battered sausage", "Scraps"),
            new Question("q219", "Salt & vinegar on chips: how much?", "A sprinkle", "A good shake", "Drenched"),
            new Question("q220", "Best type of chip?", "Chunky", "French fries", "Crinkle cut", "Curly"),
            new Question("q221", "Waffles or pancakes?", "Waffles", "Pancakes", "Both"),
            new Question("q222", "French toast?", "Sweet", "Savoury", "Never had it"),
            new Question("q223", "Eggy bread: ketchup?", "Ketchup", "Syrup", "Plain"),
            new Question("q224", "Boiled egg: runny or hard?", "Runny", "Jammy", "Hard"),
            new Question("q225", "Omelette filling?", "Cheese", "Ham & cheese", "Mushroom", "Everything"),
            new Question("q226", "Quiche?", "Love it", "It's fine", "Not for me"),
            new Question("q227", "Scotch egg?", "Love it", "Only the posh ones", "No thanks"),
            new Question("q228", "Pork pie?", "Love it", "With pickle", "No thanks"),
            new Question("q229", "Salad dressing?", "Balsamic", "Ranch", "Caesar", "Salad cream"),
            new Question("q230", "Salad cream or mayo?", "Salad cream", "Mayo", "Neither"),
            new Question("q231", "Sweetcorn?", "On the cob", "From a tin", "Not a fan"),
            new Question("q232", "Baked beans: brand matters?", "Has to be the best brand", "Any beans are fine", "Don't like beans"),
            new Question("q233", "Cheapest meal you love?", "Beans on toast", "Pasta & pesto", "Cheese toastie", "Noodles"),
            new Question("q234", "Most expensive thing you'd happily pay for?", "Steak", "Seafood", "Good coffee", "Fancy chocolate"),
            new Question("q235", "Food smell that makes you hungry?", "Bacon", "Fresh bread", "Garlic", "Popcorn"),
            new Question("q236", "Best food memory?", "A holiday meal", "Grandma's cooking", "A first date dinner", "A takeaway night"),
            new Question("q237", "Comfort food?", "Mac & cheese", "Shepherd's pie", "Soup", "Chocolate"),
            new Question("q238", "Favourite pie?", "Steak & ale", "Chicken & mushroom", "Fish pie", "Cottage pie"),
            new Question("q239", "Favourite pasta bake?", "Tuna", "Chicken & bacon", "Sausage", "Veggie"),
            new Question("q240", "Lasagne: best bit?", "The crispy edges", "The gooey middle", "All of it"),
            new Question("q241", "Spaghetti: cut or twirl?", "Twirl", "Cut it", "Slurp it"),
            new Question("q242", "Stir fry or curry?", "Stir fry", "Curry", "Both in one week"),
            new Question("q243", "Fajitas or tacos?", "Fajitas", "Tacos", "Burritos", "Nachos"),
            new Question("q244", "Chilli con carne with?", "Rice", "Jacket potato", "Nachos", "Chips"),
            new Question("q245", "Meatballs with?", "Spaghetti", "In a sub", "With mash", "On their own"),
            new Question("q246", "Best Slimming World swap?", "Syn-free chips", "Fakeaway curry", "Yoghurt desserts", "Speed soup"),
            new Question("q247", "Favourite fakeaway?", "Fakeaway curry", "Fakeaway kebab", "Fakeaway pizza", "Fakeaway chips"),
            new Question("q248", "Weigh-in day treat?", "Yes, earned it", "Maybe a little one", "No, stay on track"),
            new Question("q249", "Leftover Sunday dinner?", "Bubble & squeak", "Sandwich", "Pie", "Straight in the bin"),
            new Question("q250", "Eat the same lunch every day?", "Yes", "Sort of", "Never"),
            new Question("q251", "Try every new crisp flavour?", "Always", "Sometimes", "Stick to my favourite"),
            new Question("q252", "Food you were fussy about as a kid?", "Vegetables", "Fish", "Anything green", "Nothing"),
            new Question("q253", "Food you've learnt to love?", "Olives", "Mushrooms", "Spicy food", "Coffee"));

    // ---------- made-up questions: thousands more ----------

    /** Foods for "love it or hate it?" */
    static final List<String> FOODS = List.of("Olives", "Mushrooms", "Blue cheese", "Anchovies", "Marmite", "Coriander",
            "Beetroot", "Sprouts", "Liver", "Black pudding", "Sushi", "Oysters", "Prawns", "Tofu", "Aubergine", "Courgette",
            "Celery", "Cauliflower", "Broccoli", "Kale", "Spinach", "Avocado", "Pineapple", "Coconut", "Raisins", "Mango",
            "Grapefruit", "Rhubarb", "Gherkins", "Capers", "Pickled onions", "Horseradish", "Mint sauce", "Brown sauce",
            "Mayonnaise", "Salad cream", "Hummus", "Halloumi", "Feta", "Goat's cheese", "Brie", "Stilton", "Cottage cheese",
            "Rice pudding", "Semolina", "Custard", "Jelly", "Trifle", "Christmas pudding", "Fruit cake", "Marzipan",
            "Liquorice", "Dark chocolate", "White chocolate", "Turkish delight", "Candy floss", "Peanut butter", "Nutella",
            "Baked beans", "Tinned spaghetti", "Spam", "Corned beef", "Sardines", "Mackerel", "Smoked salmon", "Tuna",
            "Crab", "Mussels", "Squid", "Lamb", "Duck", "Venison", "Chorizo", "Salami", "Pâté", "Scotch eggs", "Pork pies",
            "Haggis", "Chilli", "Wasabi", "Jalapeños", "Garlic", "Raw onion", "Radishes", "Watercress", "Rocket",
            "Sweet potato", "Parsnips", "Swede", "Cabbage", "Sauerkraut", "Kimchi", "Pesto", "Quinoa", "Couscous", "Lentils",
            "Chickpeas", "Porridge", "Muesli", "Bran flakes", "Crumpets", "Croissants", "Bagels", "Sourdough", "Pitta bread",
            "Kippers", "Eggs Benedict", "Poached eggs", "Fried bread", "Bubble & squeak", "Yorkshire puddings",
            "Cauliflower cheese", "Mushy peas", "Curry sauce", "Gravy", "Cranberry sauce", "Bread sauce", "Stuffing",
            "Pigs in blankets", "Mince pies", "Hot cross buns", "Doughnuts", "Cheesecake", "Tiramisu", "Banoffee pie",
            "Key lime pie", "Lemon tart", "Eton mess", "Pavlova", "Sticky toffee pudding", "Bread & butter pudding");

    /** Dishes for "would you rather eat…?" */
    static final List<String> DISHES = List.of("pizza", "a curry", "a roast dinner", "fish & chips", "a burger", "pasta",
            "a Chinese takeaway", "tacos", "sushi", "a full English", "a kebab", "a stir fry", "lasagne", "a steak",
            "a pie & mash", "a jacket potato", "a ramen bowl", "a Thai green curry", "a chilli con carne", "fajitas",
            "a Sunday roast chicken", "sausage & mash", "a shepherd's pie", "spaghetti bolognese", "a risotto",
            "a club sandwich", "a toastie", "beans on toast", "a bacon sandwich", "pancakes", "a salad", "soup & bread",
            "a paella", "a pad thai", "nachos", "a hot dog", "chicken nuggets", "a ploughman's", "a cheese board",
            "a carbonara", "a mac & cheese", "a fish pie", "a cottage pie", "a toad in the hole", "a fry-up", "a falafel wrap",
            "a poke bowl", "a meze platter", "dim sum", "a katsu curry", "a biryani", "a tikka masala", "a doner",
            "a gourmet burger", "a hog roast roll", "an omelette", "a quiche", "a Cornish pasty", "a sausage roll",
            "a steak bake", "a chicken wrap", "a halloumi burger", "a veggie chilli", "a bean burger");

    /**
     * Makes up a question from its id: "rate:Olives", "wyr:pizza|a curry",
     * "pick:Bean chilli|Fish pie" (two of your recipes) or "rrate:Bean chilli".
     */
    public static Question made(String id) {
        int colon = id.indexOf(':');
        if (colon < 0) return null;
        String kind = id.substring(0, colon), rest = id.substring(colon + 1);
        String[] two = rest.split("\\|", 2);
        switch (kind) {
            case "rate": return new Question(id, rest + ": love it or hate it?", "Love it", "It's fine", "Can't stand it");
            case "wyr": return two.length == 2 ? new Question(id, "Would you rather eat " + two[0] + " or " + two[1] + "?",
                    capital(two[0]), capital(two[1])) : null;
            case "pick": return two.length == 2 ? new Question(id, "Which would you rather have tonight?", two[0], two[1]) : null;
            case "rrate": return new Question(id, rest + ": how good is it?", "One of the best", "Good", "It's fine", "Not again");
            default: return null;
        }
    }

    private static String capital(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    /** A random made-up question, or null if this kind can't be made (not enough recipes). */
    static String makeOne(Random random, List<String> recipes) {
        int kind = random.nextInt(recipes.size() >= 2 ? 5 : 2);
        switch (kind) {
            case 0: return "rate:" + FOODS.get(random.nextInt(FOODS.size()));
            case 1: {
                int a = random.nextInt(DISHES.size()), b = random.nextInt(DISHES.size() - 1);
                if (b >= a) b++;
                return "wyr:" + DISHES.get(a) + "|" + DISHES.get(b);
            }
            case 2:
            case 3: {
                int a = random.nextInt(recipes.size()), b = random.nextInt(recipes.size() - 1);
                if (b >= a) b++;
                return "pick:" + recipes.get(a) + "|" + recipes.get(b);
            }
            default: return "rrate:" + recipes.get(random.nextInt(recipes.size()));
        }
    }

    /** This game's question for an id: a written one, or a made-up one. */
    public Question q(String id) {
        Question q = question(id);
        return q != null ? q : made(id);
    }

    public static Question question(String id) {
        for (Question q : BANK) if (q.id.equals(id)) return q;
        return null;
    }

    public String id = Ids.newId();
    /** Who started it (player id and name). */
    public String by = "", byName = "";
    /** Who joined: the second (and last) player. */
    public String joined = "", joinedName = "";
    public List<String> questions = new ArrayList<>();
    public long startedAt;
    /** Ended for everyone (finished and recorded, or stopped). */
    public boolean done;
    /** The result went in the history (once). */
    public boolean recorded;

    public static QuizGame start(Random random, int count, String byId, String byName, long now) {
        return start(random, count, byId, byName, now, Collections.emptySet());
    }

    /**
     * A new game. Questions already {@code asked} in earlier games are left out until
     * every question has had a turn, so they don't keep coming back.
     */
    public static QuizGame start(Random random, int count, String byId, String byName, long now,
                                 java.util.Set<String> asked) {
        return start(random, count, byId, byName, now, asked, List.of());
    }

    /**
     * A new game: about half written questions, half made up (foods, "would you rather",
     * and your own {@code recipes} by name), none asked before if it can be helped.
     */
    public static QuizGame start(Random random, int count, String byId, String byName, long now,
                                 java.util.Set<String> asked, List<String> recipes) {
        QuizGame g = new QuizGame();
        g.by = byId;
        g.byName = byName == null ? "" : byName;
        g.startedAt = now;
        List<Question> fresh = new ArrayList<>(), used = new ArrayList<>();
        for (Question q : BANK) (asked.contains(q.id) ? used : fresh).add(q);
        Collections.shuffle(fresh, random);
        Collections.shuffle(used, random);
        fresh.addAll(used); // only reached once the fresh ones run out
        int written = 0;
        for (int i = 0; i < count; i++) {
            String id = null;
            if (random.nextBoolean()) {
                for (int tries = 0; tries < 40 && id == null; tries++) {
                    String m = makeOne(random, recipes);
                    if (!asked.contains(m) && !g.questions.contains(m)) id = m;
                }
            }
            if (id == null && written < fresh.size()) id = fresh.get(written++).id;
            if (id == null) id = makeOne(random, recipes); // run out of everything: very unlikely
            g.questions.add(id);
        }
        return g;
    }

    /**
     * Questions to leave out of the next game: every one asked so far, until fewer than
     * {@code needed} unasked ones remain, then it starts again from empty.
     */
    public static java.util.Set<String> stillAsked(java.util.Set<String> asked, int needed) {
        int writtenAsked = 0;
        for (String id : asked) if (question(id) != null) writtenAsked++;
        return BANK.size() - writtenAsked < needed ? new java.util.HashSet<>() : asked;
    }

    /** One player's answers: for themselves, and their guesses of the other's. */
    public static final class Player {
        public String id = "", name = "", game = "";
        /** question id → option picked for themselves */
        public Map<String, Integer> mine = new LinkedHashMap<>();
        /** question id → option they think the other picked */
        public Map<String, Integer> guess = new LinkedHashMap<>();

        public boolean answered(String qid) {
            return mine.containsKey(qid) && guess.containsKey(qid);
        }
    }

    /** A new player may join if the game has room (two players) and it isn't over. */
    public boolean canJoin(String playerId) {
        if (done) return false;
        return by.equals(playerId) || joined.isEmpty() || joined.equals(playerId);
    }

    public boolean isPlayer(String playerId) {
        return by.equals(playerId) || joined.equals(playerId);
    }

    /** The other player's id, or "" if nobody has joined yet. */
    public String otherOf(String playerId) {
        return by.equals(playerId) ? joined : by;
    }

    /** The other player's name, for questions like "What did Emily say?" */
    public String nameOf(String playerId) {
        String n = by.equals(playerId) ? byName : joinedName;
        return n.isEmpty() ? "the other player" : n;
    }

    /** The first question this player still has to answer, or -1 when they've answered them all. */
    public int next(Player p) {
        for (int i = 0; i < questions.size(); i++) if (!p.answered(questions.get(i))) return i;
        return -1;
    }

    /** Records an answer and a guess. False if it's not their game or the question isn't in it. */
    public boolean answer(Player p, String qid, int mine, int guess) {
        Question q = q(qid);
        if (done || q == null || !questions.contains(qid) || !p.game.equals(id)) return false;
        if (mine < 0 || mine >= q.options.size() || guess < 0 || guess >= q.options.size()) return false;
        p.mine.put(qid, mine);
        p.guess.put(qid, guess);
        return true;
    }

    /** Both have answered this question, so it can be revealed. */
    public static boolean revealed(Player a, Player b, String qid) {
        return a != null && b != null && a.answered(qid) && b.answered(qid);
    }

    /** Points for {@code guesser}: questions where they guessed what {@code other} said. */
    public int score(Player guesser, Player other) {
        int n = 0;
        for (String q : questions) {
            if (revealed(guesser, other, q) && guesser.guess.get(q).equals(other.mine.get(q))) n++;
        }
        return n;
    }

    /** Questions where you both gave the same answer for yourselves. */
    public int agreed(Player a, Player b) {
        int n = 0;
        for (String q : questions) if (revealed(a, b, q) && a.mine.get(q).equals(b.mine.get(q))) n++;
        return n;
    }

    /** Both players have answered everything. */
    public boolean over(Player a, Player b) {
        return a != null && b != null && next(a) < 0 && next(b) < 0;
    }

    /** What the score says about you, for the results screen. */
    public static String verdict(int score, int total) {
        if (total == 0) return "";
        double p = (double) score / total;
        if (p >= 0.9) return "Soulmates. Spooky.";
        if (p >= 0.7) return "You know them really well";
        if (p >= 0.5) return "Not bad at all";
        if (p >= 0.3) return "Room for improvement";
        return "Have you two actually met?";
    }

    // ---------- the history: past games' scores ----------

    /** One finished game. */
    public static final class Result {
        public long at;
        public String nameA = "", nameB = "";
        public int scoreA, scoreB, total;
    }

    /** Wins for each name across the history; a draw counts for neither. */
    public static Map<String, Integer> wins(List<Result> history) {
        Map<String, Integer> out = new LinkedHashMap<>();
        for (Result r : history) {
            out.putIfAbsent(r.nameA, 0);
            out.putIfAbsent(r.nameB, 0);
            if (r.scoreA > r.scoreB) out.merge(r.nameA, 1, Integer::sum);
            else if (r.scoreB > r.scoreA) out.merge(r.nameB, 1, Integer::sum);
        }
        return out;
    }

    public Result result(Player a, Player b, long now) {
        Result r = new Result();
        r.at = now;
        r.nameA = a.name.isEmpty() ? nameOf(b.id) : a.name;
        r.nameB = b.name.isEmpty() ? nameOf(a.id) : b.name;
        r.scoreA = score(a, b);
        r.scoreB = score(b, a);
        r.total = questions.size();
        return r;
    }

    // ---------- json ----------

    public String toJson() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("by", by);
        m.put("byName", byName);
        m.put("joined", joined);
        m.put("joinedName", joinedName);
        m.put("questions", questions);
        m.put("startedAt", startedAt);
        m.put("done", done);
        m.put("recorded", recorded);
        return Json.write(m);
    }

    public static QuizGame fromJson(String json) {
        Map<String, Object> m = Json.obj(Json.parse(json));
        QuizGame g = new QuizGame();
        g.id = Json.str(m, "id", g.id);
        g.by = Json.str(m, "by", "");
        g.byName = Json.str(m, "byName", "");
        g.joined = Json.str(m, "joined", "");
        g.joinedName = Json.str(m, "joinedName", "");
        Object q = m.get("questions");
        if (q instanceof List) for (Object o : (List<?>) q) g.questions.add(String.valueOf(o));
        g.startedAt = number(m.get("startedAt"));
        g.done = Boolean.TRUE.equals(m.get("done"));
        g.recorded = Boolean.TRUE.equals(m.get("recorded"));
        return g;
    }

    public static String playerJson(Player p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", p.id);
        m.put("name", p.name);
        m.put("game", p.game);
        m.put("mine", p.mine);
        m.put("guess", p.guess);
        return Json.write(m);
    }

    public static Player playerFromJson(String json) {
        Map<String, Object> m = Json.obj(Json.parse(json));
        Player p = new Player();
        p.id = Json.str(m, "id", "");
        p.name = Json.str(m, "name", "");
        p.game = Json.str(m, "game", "");
        readAnswers(m.get("mine"), p.mine);
        readAnswers(m.get("guess"), p.guess);
        return p;
    }

    private static void readAnswers(Object o, Map<String, Integer> into) {
        if (!(o instanceof Map)) return;
        for (Map.Entry<String, Object> e : Json.obj(o).entrySet()) {
            if (e.getValue() instanceof Number) into.put(e.getKey(), ((Number) e.getValue()).intValue());
        }
    }

    public static String historyJson(Collection<Result> history) {
        return historyJson(history, Collections.emptySet());
    }

    /** The history and the questions asked so far (so new games pick others). */
    public static String historyJson(Collection<Result> history, Collection<String> asked) {
        List<Object> list = new ArrayList<>();
        for (Result r : history) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("at", r.at);
            m.put("nameA", r.nameA);
            m.put("nameB", r.nameB);
            m.put("scoreA", r.scoreA);
            m.put("scoreB", r.scoreB);
            m.put("total", r.total);
            list.add(m);
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("results", list);
        m.put("asked", new ArrayList<>(asked));
        return Json.write(m);
    }

    public static List<Result> historyFromJson(String json) {
        List<Result> out = new ArrayList<>();
        if (json == null || json.isEmpty()) return out;
        Object list = Json.obj(Json.parse(json)).get("results");
        if (!(list instanceof List)) return out;
        for (Object o : (List<?>) list) {
            Map<String, Object> m = Json.obj(o);
            Result r = new Result();
            r.at = number(m.get("at"));
            r.nameA = Json.str(m, "nameA", "");
            r.nameB = Json.str(m, "nameB", "");
            r.scoreA = (int) number(m.get("scoreA"));
            r.scoreB = (int) number(m.get("scoreB"));
            r.total = (int) number(m.get("total"));
            out.add(r);
        }
        return out;
    }

    /** The questions asked so far, from the history. */
    public static java.util.Set<String> askedFromJson(String json) {
        java.util.Set<String> out = new java.util.LinkedHashSet<>();
        if (json == null || json.isEmpty()) return out;
        Object list = Json.obj(Json.parse(json)).get("asked");
        if (list instanceof List) for (Object o : (List<?>) list) out.add(String.valueOf(o));
        return out;
    }

    private static long number(Object o) {
        return o instanceof Number ? ((Number) o).longValue() : 0;
    }
}
