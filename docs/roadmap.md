# Roadmap: a cupboard that keeps itself up to date

Agreed with Lewis, 7 December 2026. Not built yet.

## Why

Keeping the Kitchen list up to date by hand doesn't happen, so anything that relies
on it (shopping lists, "what can I make", checking a booked shop) nags about things
we already have (we keep 8 tins of chopped tomatoes). The list should mostly maintain
itself, and when it isn't sure it should ask a quick question, never guess.

## Rules

- **Never delete anything without asking.** "Used it up" marks an item *Out*: it stays
  on the list, greyed, with a "Buy again?" tick that feeds the shopping list.
- **Ask, don't tell.** Flags are questions with one-tap answers, and every answer
  quietly corrects the cupboard.
- **Learn what we always have.** Things we keep saying "got plenty" to, or buy in bulk,
  are treated like staples and stop being flagged. Editable in Settings.
- **Only flag what matters.** Fresh things and rarely bought items get a real flag;
  tins, pasta, rice and spices get a soft "check you've got".

## Step 1: cooking uses stock (Yorke's Kitchen only)

When a meal is marked cooked, a "What did you use?" panel lists only the kitchen items
the recipe used, for example:

- Chicken breast (had 500g, recipe used 250g): **Some left** · **Used it up**
- Chopped tomatoes (had 8 tins, used 2): **Some left** · **Used it up**

"Some left" is the default, so one tap on Done keeps everything; amounts go down when
known (500g → 250g, 8 → 6 tins). With no known amount, the item is marked
*Running low?* instead.

Needs: amounts on kitchen items as numbers + units (not just text), an *Out* state,
and "always have" learning.

## Step 2: deliveries add stock (both apps)

Trolley Trends shares delivered order items (name, quantity, pack size), like it
shares prices today. Yorke's Kitchen adds them to the kitchen, matched by the same
product matching used for prices, and asks where new things live (fridge, freezer,
cupboard) the first time.

## Step 3: check a booked shop (both apps)

Trolley Trends reads the upcoming, not-yet-delivered order (items and the "change by"
deadline, where the supermarket shows them). Yorke's Kitchen compares it with the
week's shopping list and asks about anything missing, e.g.

> Chopped tomatoes aren't in Thursday's order. Got enough?
> **Got plenty** · **Add to order** · **Not needed this week**

as a banner on the Shopping tab and a notification the evening before the deadline.
It also works the other way: "You've booked a whole chicken but no meal uses it. Plan one?"

To check first: which supermarkets list upcoming order items and the deadline.
