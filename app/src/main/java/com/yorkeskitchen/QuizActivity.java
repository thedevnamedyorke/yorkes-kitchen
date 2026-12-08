package com.yorkeskitchen;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.yorkeskitchen.core.QuizGame;

import java.util.List;
import java.util.Map;

/**
 * "Who said it?" on screen. Depending on the game it shows:
 * the lobby (start or join, all-time scores), a question (your answer and your guess),
 * waiting for the other player, or the results.
 */
public class QuizActivity extends BaseActivity implements QuizLive.Listener {
    private QuizLive live;
    private LinearLayout page;
    /** The answer and guess picked for the question on screen (-1: not yet). */
    private int pickedMine = -1, pickedGuess = -1;
    private String onScreen = "";
    /** Which results were celebrated, so confetti only falls once. */
    private String celebrated = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle("Who said it?");
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        live = QuizLive.get(this);
        page = Ui.form(this);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(page);
        FrameLayout root = new FrameLayout(this);
        root.addView(scroll);
        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        live.watch();
        live.listen(this);
        draw();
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

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        menu.add(0, 1, 0, "Reset this game");
        menu.add(0, 2, 0, "Clear all-time scores");
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == 1) {
            confirmReset(this, live);
            return true;
        }
        if (item.getItemId() == 2) {
            new MaterialAlertDialogBuilder(this)
                    .setTitle("Clear the all-time scores?")
                    .setMessage("For both phones. The game itself isn't touched.")
                    .setPositiveButton("Clear", (d, w) -> live.resetScores())
                    .setNegativeButton("Cancel", null)
                    .show();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    /** "Reset this game": ends it on both phones. Also used from Settings. */
    static void confirmReset(android.app.Activity a, QuizLive live) {
        new MaterialAlertDialogBuilder(a)
                .setTitle("Reset Who said it?")
                .setMessage("Ends the game on both phones so you can start a new one. The all-time scores are kept.")
                .setPositiveButton("Reset", (d, w) -> {
                    live.reset();
                    Ui.toast(a, "Game reset");
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    @Override
    public void changed() {
        draw();
    }

    // ---------- which screen ----------

    /** What the screen last showed, so it's only rebuilt when something changed. */
    private String shown = "";

    private void draw() {
        // every message from the other phone calls this; rebuilding the whole screen each
        // time (dozens of buttons) is wasted work when nothing it shows has changed
        String now = signature();
        if (now.equals(shown)) return;
        shown = now;
        if (!live.connected()) {
            message("Join your household first", "Who said it? is played between your phones, through the household sync. "
                    + "Settings → Household code.");
            return;
        }
        if (live.myName().isEmpty()) {
            askName();
            return;
        }
        QuizGame g = live.game();
        String me = live.myId();
        if (g == null || g.done) {
            lobby(null);
            return;
        }
        if (!g.isPlayer(me)) {
            lobby(g);
            return;
        }
        QuizGame.Player mine = live.me(), other = live.other();
        if (g.over(mine, other)) {
            results(g, mine, other);
            return;
        }
        int next = g.next(mine);
        if (next < 0) waiting(g, mine, other);
        else question(g, next, other);
    }

    private String signature() {
        QuizGame g = live.game();
        QuizGame.Player other = live.other();
        return live.connected() + "|" + live.myName() + "|" + (g == null ? "-" : g.toJson())
                + "|" + QuizGame.playerJson(live.me()) + "|" + (other == null ? "-" : QuizGame.playerJson(other))
                + "|" + pickedMine + "," + pickedGuess + "|" + live.history().size() + "|" + asking;
    }

    private void clear() {
        page.removeAllViews();
    }

    private void message(String title, String text) {
        clear();
        page.addView(text(title, 24, true));
        page.addView(text(text, 16, false));
    }

    private boolean asking;

    private void askName() {
        clear();
        if (asking) return;
        asking = true;
        LinearLayout form = Ui.form(this);
        TextInputEditText name = Ui.textField(form, "Your name", "");
        new MaterialAlertDialogBuilder(this)
                .setTitle("Who's playing on this phone?")
                .setMessage("So the questions can say \"What would Lewis say?\"")
                .setView(form)
                .setPositiveButton("Play", (d, w) -> {
                    String n = Ui.text(name);
                    MatchLive.get(this).setMyName(n.isEmpty() ? "Me" : n);
                    asking = false;
                    draw();
                })
                .setCancelable(false)
                .show();
    }

    // ---------- lobby ----------

    private void lobby(QuizGame other) {
        clear();
        page.addView(text("🤔", 64, false));
        page.addView(text("Who said it?", 30, true));
        page.addView(text("Food questions about yourselves. Answer each one for you, then guess what the other "
                + "said. A point for every right guess. Who knows who best?", 16, false));

        if (other != null && other.canJoin(live.myId())) {
            String who = other.byName.isEmpty() ? "Someone" : other.byName;
            page.addView(space(16));
            MaterialButton join = Ui.tonalButton(page, "Join " + who + "'s game (" + other.questions.size() + " questions)");
            join.setOnClickListener(v -> {
                if (!live.join()) Ui.toast(this, "That game already has two players");
            });
            page.addView(join);
        } else if (other != null) {
            page.addView(space(16));
            page.addView(text(other.byName + " and " + other.joinedName + " are playing. You can reset it from the menu.", 15, false));
        }

        page.addView(space(20));
        page.addView(text("Start a new game", 18, true));
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER);
        for (int n : new int[]{5, 10, 15}) {
            MaterialButton b = Ui.tonalButton(row, n + " questions");
            b.setOnClickListener(v -> start(n, other));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
            lp.setMarginEnd(Ui.dp(this, 6));
            row.addView(b, lp);
        }
        page.addView(row);

        List<QuizGame.Result> hist = live.history();
        if (!hist.isEmpty()) {
            page.addView(space(24));
            page.addView(text("All-time", 18, true));
            StringBuilder wins = new StringBuilder();
            for (Map.Entry<String, Integer> e : QuizGame.wins(hist).entrySet()) {
                if (wins.length() > 0) wins.append("   ·   ");
                wins.append(e.getKey()).append(": ").append(e.getValue()).append(e.getValue() == 1 ? " win" : " wins");
            }
            page.addView(text(wins.toString(), 17, false));
            StringBuilder last = new StringBuilder();
            for (int i = hist.size() - 1; i >= Math.max(0, hist.size() - 5); i--) {
                QuizGame.Result r = hist.get(i);
                last.append(java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(new java.util.Date(r.at)))
                        .append("   ").append(r.nameA).append(" ").append(r.scoreA).append(" – ")
                        .append(r.scoreB).append(" ").append(r.nameB).append("  (of ").append(r.total).append(")\n");
            }
            TextView t = text(last.toString().trim(), 14, false);
            t.setAlpha(0.75f);
            page.addView(t);
        }
    }

    private void start(int questions, QuizGame running) {
        Runnable go = () -> {
            live.start(questions);
            Ui.toast(this, "Started: the other phone gets a message to join");
        };
        if (running != null && !running.done) {
            new MaterialAlertDialogBuilder(this)
                    .setTitle("Start a new game?")
                    .setMessage("The game that's going will end on both phones.")
                    .setPositiveButton("Start", (d, w) -> go.run())
                    .setNegativeButton("Cancel", null)
                    .show();
        } else {
            go.run();
        }
    }

    // ---------- a question ----------

    private void question(QuizGame g, int index, QuizGame.Player other) {
        String qid = g.questions.get(index);
        QuizGame.Question q = QuizGame.question(qid);
        if (q == null) return;
        if (!qid.equals(onScreen)) {
            onScreen = qid;
            pickedMine = -1;
            pickedGuess = -1;
        }
        String them = g.nameOf(g.otherOf(live.myId()));
        clear();
        TextView progress = text("Question " + (index + 1) + " of " + g.questions.size()
                + (other == null ? "   ·   waiting for someone to join"
                : "   ·   " + them + " has answered " + answeredCount(g, other)), 14, false);
        progress.setAlpha(0.7f);
        page.addView(progress);
        page.addView(text(q.text, 26, true));

        page.addView(space(8));
        page.addView(label("You"));
        LinearLayout mine = options(q, pickedMine, i -> { pickedMine = i; draw(); });
        page.addView(mine);

        page.addView(space(8));
        page.addView(label("What did " + them + " say?"));
        LinearLayout guess = options(q, pickedGuess, i -> { pickedGuess = i; draw(); });
        page.addView(guess);

        page.addView(space(12));
        MaterialButton next = Ui.tonalButton(page, index + 1 == g.questions.size() ? "Finish" : "Next");
        next.setEnabled(pickedMine >= 0 && pickedGuess >= 0);
        next.setOnClickListener(v -> {
            int m = pickedMine, gu = pickedGuess;
            live.answer(qid, m, gu);
            QuizGame.Player o = live.other();
            if (QuizGame.revealed(live.me(), o, qid)) reveal(q, them, m, gu, o.mine.get(qid), o.guess.get(qid));
        });
        page.addView(next);
    }

    private interface Pick {
        void picked(int i);
    }

    /** The answers as big buttons; the picked one filled in. */
    private LinearLayout options(QuizGame.Question q, int picked, Pick pick) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < q.options.size(); i++) {
            int index = i;
            MaterialButton b = new MaterialButton(this, null,
                    i == picked ? com.google.android.material.R.attr.materialButtonStyle
                            : com.google.android.material.R.attr.materialButtonOutlinedStyle);
            b.setText((i == picked ? "✓  " : "") + q.options.get(i));
            b.setTextSize(16);
            b.setAllCaps(false);
            if (i == picked) b.setBackgroundTintList(ColorStateList.valueOf(Ui.primaryColor(this)));
            b.setOnClickListener(v -> pick.picked(index));
            box.addView(b, new LinearLayout.LayoutParams(-1, Ui.dp(this, 52)));
        }
        return box;
    }

    /** Straight after answering, if the other player already has: what they said. */
    private void reveal(QuizGame.Question q, String them, int mine, int guess, int theirs, int theirGuess) {
        boolean right = guess == theirs, theyRight = theirGuess == mine;
        new MaterialAlertDialogBuilder(this)
                .setTitle(right ? "✓ You got it!" : "✗ Not quite")
                .setMessage(them + " said: " + q.options.get(theirs)
                        + "\nYou guessed: " + q.options.get(guess)
                        + "\n\n" + them + " guessed you'd say: " + q.options.get(theirGuess) + (theyRight ? " ✓" : " ✗"))
                .setPositiveButton("Next", null)
                .show();
    }

    private int answeredCount(QuizGame g, QuizGame.Player p) {
        int n = 0;
        for (String q : g.questions) if (p.answered(q)) n++;
        return n;
    }

    // ---------- waiting and results ----------

    private void waiting(QuizGame g, QuizGame.Player mine, QuizGame.Player other) {
        clear();
        String them = g.nameOf(g.otherOf(live.myId()));
        page.addView(text("⏳", 56, false));
        page.addView(text("All done!", 26, true));
        page.addView(text(other == null ? "Waiting for someone to join."
                : "Waiting for " + them + ": " + answeredCount(g, other) + " of " + g.questions.size() + " answered.", 16, false));
        page.addView(text("The results appear here as soon as you've both finished.", 15, false));
        if (other != null) {
            page.addView(space(16));
            page.addView(text("So far: you " + g.score(mine, other) + " · " + them + " " + g.score(other, mine), 18, true));
        }
    }

    private void results(QuizGame g, QuizGame.Player mine, QuizGame.Player other) {
        clear();
        String them = g.nameOf(g.otherOf(live.myId()));
        int you = g.score(mine, other), they = g.score(other, mine), total = g.questions.size();
        String headline = you > they ? "You win! 🏆" : they > you ? them + " wins! 🏆" : "It's a draw! 🤝";
        page.addView(text(headline, 30, true));
        page.addView(text("You " + you + "  ·  " + them + " " + they + "   (out of " + total + ")", 22, true));
        page.addView(text("You: " + QuizGame.verdict(you, total) + "\n" + them + ": " + QuizGame.verdict(they, total), 16, false));
        page.addView(text("You gave the same answer " + g.agreed(mine, other) + " times.", 15, false));

        page.addView(space(16));
        for (String qid : g.questions) {
            QuizGame.Question q = QuizGame.question(qid);
            if (q == null) continue;
            int m = mine.mine.get(qid), t = other.mine.get(qid);
            int mg = mine.guess.get(qid), tg = other.guess.get(qid);
            TextView row = new TextView(this);
            row.setText(q.text + "\n"
                    + "You: " + q.options.get(m) + "   ·   " + them + ": " + q.options.get(t) + "\n"
                    + (mg == t ? "✓" : "✗") + " your guess   " + (tg == m ? "✓" : "✗") + " " + them + "'s guess");
            row.setTextSize(15);
            row.setPadding(Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 14), Ui.dp(this, 10));
            row.setBackground(Ui.groupBackground(this, true, true));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = Ui.dp(this, 6);
            page.addView(row, lp);
        }

        page.addView(space(16));
        MaterialButton again = Ui.tonalButton(page, "Play again");
        again.setOnClickListener(v -> {
            live.reset();
            live.start(total);
        });
        page.addView(again);

        if (!g.id.equals(celebrated) && you >= they) {
            celebrated = g.id;
            FrameLayout root = (FrameLayout) page.getParent().getParent();
            View confetti = new MatchActivity.Confetti(this);
            root.addView(confetti, new FrameLayout.LayoutParams(-1, -1));
            confetti.postDelayed(() -> root.removeView(confetti), 4000);
        }
    }

    // ---------- bits ----------

    private TextView text(String t, int sp, boolean bold) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextSize(sp);
        v.setGravity(Gravity.CENTER_HORIZONTAL);
        v.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
        if (bold) v.setTypeface(v.getTypeface(), Typeface.BOLD);
        return v;
    }

    private TextView label(String t) {
        TextView v = text(t, 15, true);
        v.setGravity(Gravity.START);
        v.setAlpha(0.8f);
        return v;
    }

    private View space(int dp) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, Ui.dp(this, dp)));
        return v;
    }

    /** Opens the game. */
    static Intent intent(android.content.Context c) {
        return new Intent(c, QuizActivity.class);
    }
}
