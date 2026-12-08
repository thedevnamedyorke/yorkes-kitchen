package com.yorkeskitchen;

import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.button.MaterialButton;
import com.yorkeskitchen.core.Json;
import com.yorkeskitchen.core.Suggestion;

/**
 * The big message when one of your ideas is approved, rejected, being built or done:
 * a huge emoji, the news, your idea and any reply, with a chime (and confetti for good
 * news). Opened by {@link Ideas} over whatever screen is showing, or from a notification.
 */
public class IdeaNewsActivity extends BaseActivity {
    private static final String EXTRA_IDEA = "idea";
    private static final String EXTRA_SOUND = "sound";
    private MediaPlayer player;

    /** {@code sound}: play the chime (a notification has already made its own sound). */
    static Intent intent(Context c, Suggestion s, boolean sound) {
        return new Intent(c, IdeaNewsActivity.class)
                .putExtra(EXTRA_IDEA, Json.write(Suggestion.toJson(s)))
                .putExtra(EXTRA_SOUND, sound);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Suggestion s;
        try {
            s = Suggestion.fromJson(getIntent().getStringExtra(EXTRA_IDEA));
        } catch (RuntimeException e) {
            finish();
            return;
        }
        if (getSupportActionBar() != null) getSupportActionBar().hide();
        boolean good = !Suggestion.REJECTED.equals(s.status);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xF2000000);
        if (good) root.addView(new MatchActivity.Confetti(this), new FrameLayout.LayoutParams(-1, -1));

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        int pad = Ui.dp(this, 28);
        box.setPadding(pad, pad, pad, pad);

        TextView emoji = text(s.emoji(), 96, 0xFFFFFFFF, false);
        box.addView(emoji);
        TextView headline = text(s.headline(), 34, Ui.primaryColor(this), true);
        headline.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 20));
        box.addView(headline);
        box.addView(text("Your idea", 14, 0xAAFFFFFF, false));
        TextView idea = text("“" + s.text + "”", 20, 0xFFFFFFFF, false);
        idea.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 16));
        box.addView(idea);
        if (!s.reply.isEmpty()) {
            box.addView(text("Lewis says", 14, 0xAAFFFFFF, false));
            TextView reply = text(s.reply, 20, 0xFFFFFFFF, false);
            reply.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 16));
            box.addView(reply);
        }
        MaterialButton ok = new MaterialButton(this);
        ok.setText(good ? "Brilliant!" : "OK");
        ok.setTextSize(18);
        ok.setOnClickListener(v -> finish());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.topMargin = Ui.dp(this, 12);
        box.addView(ok, lp);
        MaterialButton all = new MaterialButton(this, null, com.google.android.material.R.attr.borderlessButtonStyle);
        all.setText("See all my ideas");
        all.setOnClickListener(v -> {
            startActivity(new Intent(this, IdeasActivity.class));
            finish();
        });
        box.addView(all);
        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(box, new FrameLayout.LayoutParams(-1, -1));
        root.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);

        if (savedInstanceState == null && getIntent().getBooleanExtra(EXTRA_SOUND, true)) {
            player = MediaPlayer.create(this, Ideas.sound(this, s));
            if (player != null) {
                player.setOnCompletionListener(MediaPlayer::release);
                player.start();
            }
        }
    }

    private TextView text(String t, int sp, int colour, boolean bold) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextSize(sp);
        v.setTextColor(colour);
        v.setGravity(Gravity.CENTER);
        if (bold) v.setTypeface(v.getTypeface(), Typeface.BOLD);
        return v;
    }
}
