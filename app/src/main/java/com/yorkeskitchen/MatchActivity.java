package com.yorkeskitchen;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.annotation.SuppressLint;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Bundle;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.yorkeskitchen.core.KitchenData;
import com.yorkeskitchen.core.MatchGame;
import com.yorkeskitchen.core.Recipe;
import com.yorkeskitchen.core.SharedIngredients;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Swipe to match: a stack of recipe cards. Drag right (or tap ♥) for yes, left (or ✕)
 * for no. When everyone in the household has said yes to the same recipe, every phone
 * celebrates at once. The rules are in core/MatchGame; the live part in MatchLive.
 */
public class MatchActivity extends BaseActivity implements MatchLive.Listener {
    private MatchLive live;
    private FrameLayout stack, root;
    private TextView status, others, empty;
    private LinearLayout buttons;
    private View topCard;
    private String topId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle("Swipe to match");
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        live = MatchLive.get(this);
        build();
        if (!Sync.get(this).isLive()) {
            new MaterialAlertDialogBuilder(this)
                    .setTitle("Needs the household sync")
                    .setMessage("Swipe to match is played on two phones at once, through the household sync. "
                            + "Set it up in Settings → Household code, on both phones.")
                    .setPositiveButton("OK", (d, w) -> finish())
                    .setCancelable(false)
                    .show();
            return;
        }
        askNameThen(() -> {
            if (live.live()) {
                myGame = live.game().id;
                live.join();
                refresh();
            } else {
                startGame();
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        live.listen(this);
        refresh();
    }

    @Override
    protected void onPause() {
        super.onPause();
        live.stopListening(this);
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }

    // ---------- setting up ----------

    private void askNameThen(Runnable then) {
        if (!live.myName().isEmpty()) {
            then.run();
            return;
        }
        LinearLayout form = Ui.form(this);
        TextInputEditText name = Ui.textField(form, "Your name", "");
        new MaterialAlertDialogBuilder(this)
                .setTitle("Who's playing on this phone?")
                .setMessage("So the other phone can see who it's playing with.")
                .setView(form)
                .setPositiveButton("Play", (d, w) -> {
                    String n = Ui.text(name);
                    live.setMyName(n.isEmpty() ? "Me" : n);
                    then.run();
                })
                .setCancelable(false)
                .show();
    }

    private void startGame() {
        KitchenData d = Store.get(this);
        int[] target = {4};
        String[] from = {"All recipes"};
        LinearLayout form = Ui.form(this);
        TextView a = new TextView(this);
        a.setText("How many meals are you after?");
        a.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_TitleSmall);
        form.addView(a);
        com.google.android.material.chip.ChipGroup counts = Ui.chipGroup(this, true);
        for (int n = 2; n <= 7; n++) {
            int count = n;
            com.google.android.material.chip.Chip c = Ui.chip(counts, String.valueOf(n), n == 4);
            c.setOnClickListener(v -> target[0] = count);
        }
        form.addView(counts);
        TextView b = new TextView(this);
        b.setText("From which recipes?");
        b.setPadding(0, Ui.dp(this, 16), 0, 0);
        b.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_TitleSmall);
        form.addView(b);
        com.google.android.material.chip.ChipGroup pools = Ui.chipGroup(this, true);
        for (String p : new String[]{"All recipes", "Favourites", "Not had lately"}) {
            com.google.android.material.chip.Chip c = Ui.chip(pools, p, p.equals("All recipes"));
            c.setOnClickListener(v -> from[0] = p);
        }
        form.addView(pools);
        new MaterialAlertDialogBuilder(this)
                .setTitle("💘 Swipe to match")
                .setView(form)
                .setPositiveButton("Start", (dlg, w) -> {
                    List<Recipe> pool = pool(d, from[0]);
                    if (pool.size() < 2) {
                        Ui.toast(this, "Not enough recipes there: try All recipes");
                        finish();
                        return;
                    }
                    stack.removeAllViews(); // clear the last game's results
                    empty = new TextView(this);
                    empty.setGravity(Gravity.CENTER);
                    empty.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyLarge);
                    stack.addView(empty, new FrameLayout.LayoutParams(-1, -1));
                    topCard = null;
                    topId = null;
                    live.start(pool, target[0]);
                    myGame = live.game().id;
                    Ui.toast(this, "Started! The other phone gets a message to join.");
                    refresh();
                })
                .setNegativeButton("Cancel", (dlg, w) -> finish())
                .setCancelable(false)
                .show();
    }

    private static List<Recipe> pool(KitchenData d, String from) {
        List<Recipe> out = new ArrayList<>();
        java.time.LocalDate cutoff = java.time.LocalDate.now().minusDays(21);
        for (Recipe r : d.recipes) {
            if (MatchGame.isPudding(r)) continue; // it's for main meals
            if (from.equals("Favourites") && !r.favourite) continue;
            if (from.equals("Not had lately")) {
                String last = d.lastCooked(r.id);
                if (last != null && !last.isEmpty() && java.time.LocalDate.parse(last).isAfter(cutoff)) continue;
            }
            out.add(r);
        }
        // at most 30 cards: enough to find a week's meals, short enough to finish
        java.util.Collections.shuffle(out, new Random());
        return out.size() > 30 ? new ArrayList<>(out.subList(0, 30)) : out;
    }

    // ---------- the screen ----------

    private void build() {
        root = new FrameLayout(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 20);
        col.setPadding(pad, pad / 2, pad, pad);

        status = new TextView(this);
        status.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_TitleLarge);
        col.addView(status);
        others = new TextView(this);
        others.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyLarge);
        others.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 12));
        col.addView(others);

        stack = new FrameLayout(this);
        col.addView(stack, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));
        empty = new TextView(this);
        empty.setGravity(Gravity.CENTER);
        empty.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyLarge);
        stack.addView(empty, new FrameLayout.LayoutParams(-1, -1));

        buttons = new LinearLayout(this);
        buttons.setGravity(Gravity.CENTER);
        buttons.setPadding(0, Ui.dp(this, 16), 0, 0);
        buttons.addView(roundButton("✕", false));
        View gap = new View(this);
        buttons.addView(gap, new LinearLayout.LayoutParams(Ui.dp(this, 48), 1));
        buttons.addView(roundButton("♥", true));
        col.addView(buttons);
        root.addView(col);
        setContentView(root);
    }

    private View roundButton(String label, boolean yes) {
        MaterialButton b = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        b.setText(label);
        b.setTextSize(30);
        b.setCornerRadius(Ui.dp(this, 40));
        b.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 84), Ui.dp(this, 84)));
        b.setInsetTop(0);
        b.setInsetBottom(0);
        b.setPadding(0, 0, 0, 0);
        if (yes) {
            b.setBackgroundColor(Ui.primaryColor(this));
            b.setTextColor(Ui.onPrimaryColor(this));
        }
        b.setOnClickListener(v -> flyAway(yes));
        return b;
    }

    @Override
    public void changed() {
        refresh();
    }

    private void refresh() {
        if (isFinishing()) return;
        MatchGame g = live.game();
        // an earlier game that's already over isn't this one: ignore it while a new one is being set up
        if (g != null && g.done && !g.id.equals(myGame)) g = null;
        if (g == null) {
            status.setText("Swipe to match");
            others.setText("");
            showCard(null);
            return;
        }
        List<MatchGame.Player> ps = live.players();
        int matches = live.matches().size();
        status.setText(matches + (matches == 1 ? " match" : " matches") + " so far · looking for " + g.target);
        StringBuilder sb = new StringBuilder();
        for (int i = 1; i < ps.size(); i++) {
            MatchGame.Player p = ps.get(i);
            sb.append(sb.length() == 0 ? "" : " · ").append(p.name.isEmpty() ? "They" : p.name)
                    .append(" is on ").append(Math.min(p.seen() + 1, g.deck.size())).append(" of ").append(g.deck.size());
        }
        if (ps.size() < 2) {
            sb.append(g.by.equals(live.myId()) ? "Waiting for someone to join…" : "Joining…");
        }
        others.setText(sb.toString());
        if (g.over(ps) || seeingResults) {
            showResults();
            return;
        }
        String next = g.next(live.me());
        if (next == null) {
            showWaiting();
        } else if (!next.equals(topId)) {
            showCard(next);
        }
    }

    // ---------- cards ----------

    private void showCard(String recipeId) {
        if (topCard != null) stack.removeView(topCard);
        topCard = null;
        topId = recipeId;
        buttons.setVisibility(recipeId == null ? View.INVISIBLE : View.VISIBLE);
        empty.setText(recipeId == null ? "" : "");
        if (recipeId == null) return;
        Recipe r = Store.get(this).recipe(recipeId);
        if (r == null) { // deleted meanwhile: count it as a no
            live.swipe(recipeId, false);
            return;
        }
        topCard = card(r);
        stack.addView(topCard, new FrameLayout.LayoutParams(-1, -1));
        topCard.setAlpha(0f);
        topCard.setScaleX(0.92f);
        topCard.setScaleY(0.92f);
        topCard.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(220).start();
        warmNext(recipeId);
    }

    /** Loads the next few cards' photos in the background, so swiping never waits for one. */
    private void warmNext(String current) {
        if (live.game() == null) return;
        List<String> order = live.game().orderFor(live.myId());
        int at = order.indexOf(current);
        List<String> photos = new ArrayList<>();
        for (int i = at + 1; i < order.size() && i <= at + 3; i++) {
            Recipe next = Store.get(this).recipe(order.get(i));
            if (next != null && !RecipeArt.photoFor(next).isEmpty()) photos.add(RecipeArt.photoFor(next));
        }
        if (!photos.isEmpty()) Photos.warm(photos, RecipeArt.cardPx(this), () -> { });
    }

    @SuppressLint("ClickableViewAccessibility")
    private View card(Recipe r) {
        MaterialCardView card = new MaterialCardView(this);
        card.setRadius(Ui.dp(this, 28));
        card.setCardElevation(Ui.dp(this, 6));
        LinearLayout in = new LinearLayout(this);
        in.setOrientation(LinearLayout.VERTICAL);
        ImageView img = new ImageView(this);
        img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        // card-sized, and usually already loaded in the background (see warmNext)
        img.setImageDrawable(RecipeArt.forRecipe(this, r, RecipeArt.cardPx(this)));
        in.addView(img, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 20);
        text.setPadding(p, p, p, p);
        TextView name = new TextView(this);
        name.setText(r.name);
        name.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_HeadlineSmall);
        text.addView(name);
        TextView meta = new TextView(this);
        List<String> bits = new ArrayList<>();
        if (r.totalMinutes() > 0) bits.add(r.totalMinutes() + " min");
        if (!r.cuisine.isEmpty()) bits.add(r.cuisine);
        if (!r.protein.isEmpty()) bits.add(r.protein);
        if (r.rating > 0) {
            StringBuilder stars = new StringBuilder();
            for (int i = 0; i < r.rating; i++) stars.append('★');
            bits.add(stars.toString());
        }
        if (r.favourite) bits.add("♥ favourite");
        meta.setText(String.join(" · ", bits));
        meta.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyLarge);
        text.addView(meta);
        in.addView(text);
        card.addView(in);

        // the YES / NOPE stamps that show as you drag
        FrameLayout frame = new FrameLayout(this);
        frame.addView(card, new FrameLayout.LayoutParams(-1, -1));
        TextView yes = stamp("YES", 0xFF2BB673, -14), no = stamp("NOPE", 0xFFE2463A, 14);
        FrameLayout.LayoutParams yl = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START);
        yl.setMargins(p, p * 2, 0, 0);
        FrameLayout.LayoutParams nl = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END);
        nl.setMargins(0, p * 2, p, 0);
        frame.addView(yes, yl);
        frame.addView(no, nl);

        float[] start = new float[2];
        frame.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    start[0] = e.getRawX();
                    start[1] = e.getRawY();
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    float dx = e.getRawX() - start[0], dy = e.getRawY() - start[1];
                    v.setTranslationX(dx);
                    v.setTranslationY(dy * 0.3f);
                    v.setRotation(dx / 25f);
                    yes.setAlpha(Math.max(0, Math.min(1, dx / (v.getWidth() * 0.25f))));
                    no.setAlpha(Math.max(0, Math.min(1, -dx / (v.getWidth() * 0.25f))));
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL: {
                    float dx = e.getRawX() - start[0];
                    if (Math.abs(dx) > v.getWidth() * 0.3f) {
                        flyAway(dx > 0);
                    } else {
                        v.animate().translationX(0).translationY(0).rotation(0).setDuration(200).start();
                        yes.setAlpha(0);
                        no.setAlpha(0);
                    }
                    return true;
                }
            }
            return false;
        });
        return frame;
    }

    private TextView stamp(String text, int color, float rotation) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(34);
        t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        t.setTextColor(color);
        t.setRotation(rotation);
        t.setPadding(Ui.dp(this, 14), Ui.dp(this, 4), Ui.dp(this, 14), Ui.dp(this, 4));
        android.graphics.drawable.GradientDrawable border = new android.graphics.drawable.GradientDrawable();
        border.setStroke(Ui.dp(this, 4), color);
        border.setCornerRadius(Ui.dp(this, 10));
        t.setBackground(border);
        t.setAlpha(0);
        return t;
    }

    private void flyAway(boolean yes) {
        if (topCard == null || topId == null) return;
        View v = topCard;
        String id = topId;
        topCard = null;
        topId = null;
        int w = stack.getWidth();
        v.animate().translationX(yes ? w * 1.5f : -w * 1.5f).rotation(yes ? 25 : -25).alpha(0.4f).setDuration(260)
                .setListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(Animator a) {
                        stack.removeView(v);
                    }
                }).start();
        v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        live.swipe(id, yes);
        refresh();
    }

    // ---------- a match! ----------

    @Override
    public void matched(String recipeId) {
        runOnUiThread(() -> celebrate(recipeId));
    }

    private void celebrate(String recipeId) {
        Recipe r = Store.get(this).recipe(recipeId);
        FrameLayout overlay = new FrameLayout(this);
        overlay.setBackgroundColor(0xE6000000);
        Confetti confetti = new Confetti(this);
        overlay.addView(confetti, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        TextView big = new TextView(this);
        big.setText("It's a match!");
        big.setTextSize(44);
        big.setTypeface(big.getTypeface(), android.graphics.Typeface.BOLD);
        big.setTextColor(Ui.primaryColor(this));
        box.addView(big);
        if (r != null) {
            ImageView img = new ImageView(this);
            img.setImageDrawable(RecipeArt.forRecipe(this, r, RecipeArt.cardPx(this)));
            img.setScaleType(ImageView.ScaleType.CENTER_CROP);
            img.setClipToOutline(true);
            img.setOutlineProvider(new android.view.ViewOutlineProvider() {
                @Override
                public void getOutline(View view, android.graphics.Outline o) {
                    o.setRoundRect(0, 0, view.getWidth(), view.getHeight(), Ui.dp(MatchActivity.this, 24));
                }
            });
            LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(Ui.dp(this, 240), Ui.dp(this, 240));
            il.setMargins(0, Ui.dp(this, 24), 0, Ui.dp(this, 16));
            box.addView(img, il);
            TextView name = new TextView(this);
            name.setText(r.name);
            name.setTextSize(24);
            name.setTextColor(Color.WHITE);
            name.setGravity(Gravity.CENTER);
            box.addView(name);
        }
        TextView sub = new TextView(this);
        sub.setText("You both said yes");
        sub.setTextColor(0xFFCCCCCC);
        sub.setTextSize(17);
        sub.setPadding(0, Ui.dp(this, 8), 0, 0);
        box.addView(sub);
        overlay.addView(box, new FrameLayout.LayoutParams(-1, -1));
        root.addView(overlay, new FrameLayout.LayoutParams(-1, -1));
        box.setScaleX(0.6f);
        box.setScaleY(0.6f);
        box.setAlpha(0f);
        box.animate().scaleX(1f).scaleY(1f).alpha(1f).setInterpolator(new android.view.animation.OvershootInterpolator(2f))
                .setDuration(450).start();
        root.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        overlay.setOnClickListener(v -> root.removeView(overlay));
        overlay.postDelayed(() -> {
            if (overlay.getParent() != null) {
                overlay.animate().alpha(0).setDuration(300).withEndAction(() -> root.removeView(overlay)).start();
            }
        }, 2600);
    }

    /** Bits of colour falling and spinning, for a few seconds. */
    static final class Confetti extends View {
        private final float[][] bits = new float[90][6]; // x, y, speed, spin, angle, colour
        private final int[] colours = {0xFFFF7A3D, 0xFFFFD23D, 0xFF2BB673, 0xFF2E86FF, 0xFFF107A3, 0xFFFFFFFF};
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final long born = System.currentTimeMillis();

        Confetti(android.content.Context c) {
            super(c);
            Random r = new Random();
            for (float[] b : bits) {
                b[0] = r.nextFloat();
                b[1] = -r.nextFloat() * 0.6f;
                b[2] = 0.25f + r.nextFloat() * 0.35f;
                b[3] = (r.nextFloat() - 0.5f) * 720;
                b[4] = r.nextFloat() * 360;
                b[5] = r.nextInt(6);
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float t = (System.currentTimeMillis() - born) / 1000f;
            int w = getWidth(), h = getHeight();
            float size = w / 40f;
            for (float[] b : bits) {
                float y = (b[1] + b[2] * t) * h;
                if (y > h) continue;
                float x = b[0] * w + (float) Math.sin(t * 3 + b[4]) * size * 2;
                paint.setColor(colours[(int) b[5]]);
                canvas.save();
                canvas.rotate(b[4] + b[3] * t, x, y);
                canvas.drawRect(x - size / 2, y - size / 4, x + size / 2, y + size / 4, paint);
                canvas.restore();
            }
            if (t < 4) postInvalidateOnAnimation();
        }
    }

    // ---------- the end ----------

    /** True once I've asked to see the results before the others have finished. */
    private boolean seeingResults;
    /** What the results list last showed, so it's only redrawn when something changed. */
    private String shownResults = "";
    private boolean closing;

    /** I've seen every card; the others are still going. Show my matches so far. */
    private void showWaiting() {
        showCard(null);
        List<String> m = live.matches();
        StringBuilder sb = new StringBuilder("That's every card for you.\nWaiting for the others to finish…");
        if (!m.isEmpty()) {
            sb.append("\n\nMatches so far:");
            for (String id : m) {
                Recipe r = Store.get(this).recipe(id);
                if (r != null) sb.append("\n").append(r.name);
            }
        }
        empty.setText(sb.toString());
        if (stack.findViewWithTag("early") == null) {
            MaterialButton early = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
            early.setTag("early");
            early.setText("See the results now");
            early.setOnClickListener(v -> { seeingResults = true; refresh(); });
            stack.addView(early, new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
        }
    }

    /** "In more than one": each shared ingredient and how many of the matches use it. */
    private View sharedCard(List<SharedIngredients.Shared> shared) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 14);
        box.setPadding(pad, pad, pad, pad);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setCornerRadius(Ui.dp(this, 16));
        bg.setColor(com.google.android.material.color.MaterialColors.getColor(box,
                com.google.android.material.R.attr.colorSecondaryContainer));
        box.setBackground(bg);
        TextView title = new TextView(this);
        title.setText("In more than one");
        title.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_TitleMedium);
        box.addView(title);
        TextView note = new TextView(this);
        note.setText("Pick recipes that share ingredients and there's less to buy and less left over. Meat and cupboard staples aren't counted.");
        note.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodySmall);
        note.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 8));
        box.addView(note);
        int shown = 0;
        for (SharedIngredients.Shared sh : shared) {
            if (++shown > 12) break;   // the most shared first; a long tail isn't useful
            TextView row = new TextView(this);
            String name = sh.name.substring(0, 1).toUpperCase(java.util.Locale.ROOT) + sh.name.substring(1);
            row.setText(name + "  ·  " + sh.recipeIds.size() + " recipes");
            row.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyLarge);
            row.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 2));
            box.addView(row);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = Ui.dp(this, 16);
        box.setLayoutParams(lp);
        return box;
    }

    /** The game this screen is playing: joined or started here. Empty while setting up a new one. */
    private String myGame = "";

    private void showResults() {
        MatchGame g = live.game();
        // someone added them to the week: that's the end, on every phone
        if (g.done && !g.addedBy.isEmpty()) {
            if (!closing) {
                closing = true;
                Ui.toast(this, g.addedBy + " added them to this week");
                finish();
            }
            return;
        }
        List<String> m = live.matches();
        List<String> picked = live.picks();
        String sig = m + "|" + picked + "|" + g.over(live.players());
        if (sig.equals(shownResults)) return; // nothing new
        shownResults = sig;
        showCard(null);
        buttons.setVisibility(View.GONE);
        KitchenData d = Store.get(this);
        LinearLayout list = new LinearLayout(this);
        list.setTag("results");
        list.setOrientation(LinearLayout.VERTICAL);
        TextView head = new TextView(this);
        head.setText(m.isEmpty() ? "No matches this time" : "🎉 " + m.size() + (m.size() == 1 ? " match" : " matches"));
        head.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_HeadlineMedium);
        list.addView(head);
        if (!m.isEmpty()) {
            TextView hint = new TextView(this);
            hint.setText(picked.size() + " of " + g.target + " picked for the week. Ticks are shared, so you both see the same list. "
                    + "To swap in a spare, untick one first.");
            hint.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyMedium);
            hint.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 8));
            list.addView(hint);
        }
        // which matches have ingredients in common (meat and staples left out)
        List<Recipe> matched = new java.util.ArrayList<>();
        for (String id : m) { Recipe r = d.recipe(id); if (r != null) matched.add(r); }
        List<SharedIngredients.Shared> shared = SharedIngredients.between(matched, d.settings.staples);
        for (String id : m) {
            Recipe r = d.recipe(id);
            if (r == null) continue;
            com.google.android.material.checkbox.MaterialCheckBox box = new com.google.android.material.checkbox.MaterialCheckBox(this);
            box.setText(r.name);
            box.setTextSize(19);
            box.setChecked(picked.contains(id));
            box.setOnCheckedChangeListener((b, on) -> {
                if (!live.setPicked(id, on)) {
                    b.setChecked(false);
                    Ui.toast(this, "You're playing for " + g.target + ". Untick one to swap this in.");
                }
            });
            list.addView(box);
            List<String> common = SharedIngredients.namesFor(id, shared);
            if (!common.isEmpty()) {
                TextView line = new TextView(this);
                line.setText("Shares " + String.join(", ", common));
                line.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodySmall);
                line.setPadding(Ui.dp(this, 48), 0, 0, Ui.dp(this, 6));
                list.addView(line);
            }
        }
        if (!shared.isEmpty()) list.addView(sharedCard(shared));
        if (!m.isEmpty()) {
            MaterialButton add = new MaterialButton(this);
            add.setText(picked.isEmpty() ? "Tick some to add" : "Add " + picked.size() + " to this week");
            LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(-1, Ui.dp(this, 56));
            al.topMargin = Ui.dp(this, 20);
            list.addView(add, al);
            add.setOnClickListener(v -> {
                if (live.picks().isEmpty()) return;
                closing = true;
                int n = live.addPicksToPlan();
                Ui.toast(this, n == 0 ? "They're already on this week" : "Added " + n + " to this week");
                finish();
            });
        }
        if (!g.over(live.players())) {
            TextView still = new TextView(this);
            still.setText("The others are still swiping: more matches may turn up here.");
            still.setPadding(0, Ui.dp(this, 12), 0, 0);
            list.addView(still);
        }
        MaterialButton again = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        again.setText("Play again");
        list.addView(again);
        again.setOnClickListener(v -> {
            live.finish();
            seeingResults = false;
            shownResults = "";
            startGame();
        });
        ScrollView sv = new ScrollView(this);
        sv.addView(list);
        stack.removeAllViews();
        stack.addView(sv, new FrameLayout.LayoutParams(-1, -1));
        empty = new TextView(this); // the old one went with removeAllViews
    }
}
