package com.yorkeskitchen;

import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.google.android.material.button.MaterialButton;
import com.yorkeskitchen.core.Suggestion;

/**
 * "Suggest a feature": a box to send an idea to the desktop manager, and the ideas sent
 * from this phone with what's happened to each.
 */
public class IdeasActivity extends BaseActivity {
    private LinearLayout list;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle("Suggest a feature");
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);

        LinearLayout page = Ui.form(this);
        TextView intro = new TextView(this);
        intro.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyLarge);
        intro.setText("Something you'd like the app to do? Write it here and it goes to Lewis. "
                + "You'll get a message on this phone when it's approved, being built or done.");
        page.addView(intro);
        EditText box = Ui.field(page, "Your idea", "", InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        box.setMinLines(4);
        MaterialButton send = Ui.tonalButton(page, "Send idea");
        send.setOnClickListener(v -> {
            String text = Ui.text(box);
            if (text.length() < 5) {
                box.setError("Say a bit more");
                return;
            }
            if (!Ideas.send(this, text)) {
                Ui.toast(this, "Join your household first (Settings → Household code), so it can reach Lewis");
                return;
            }
            box.setText("");
            Ui.toast(this, "Sent! You'll hear back here.");
            showMine();
        });
        page.addView(send);

        TextView heading = new TextView(this);
        heading.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_TitleMedium);
        heading.setText("Your ideas");
        heading.setPadding(0, Ui.dp(this, 24), 0, Ui.dp(this, 4));
        page.addView(heading);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        page.addView(list);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(page);
        setContentView(scroll);
        showMine();
    }

    @Override
    protected void onResume() {
        super.onResume();
        showMine(); // a decision may have come in while away
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }

    private void showMine() {
        if (list == null) return;
        list.removeAllViews();
        java.util.List<Suggestion> mine = Ideas.mine(this);
        if (mine.isEmpty()) {
            TextView none = new TextView(this);
            none.setText("None yet.");
            list.addView(none);
            return;
        }
        for (Suggestion s : mine) {
            TextView row = new TextView(this);
            row.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyMedium);
            row.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12));
            row.setBackground(Ui.groupBackground(this, true, true));
            row.setText(s.emoji() + "  " + s.label() + "\n" + s.text + (s.reply.isEmpty() ? "" : "\n\n↪ " + s.reply));
            row.setOnClickListener(s.status.equals(Suggestion.NEW) ? null
                    : v -> startActivity(IdeaNewsActivity.intent(this, s, false)));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = Ui.dp(this, 8);
            list.addView(row, lp);
        }
        list.setVisibility(View.VISIBLE);
    }
}
