package com.yorkeskitchen;

import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

/** Every screen extends this so it uses the chosen colour theme. */
public abstract class BaseActivity extends AppCompatActivity {
    private int themeUsed;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        Themes.apply(this);
        themeUsed = Themes.index(this);
        super.onCreate(savedInstanceState);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // check in with the household for the desktop manager (every few minutes at most)
        DeviceReport.opened(this);
        // news about ideas you've suggested shows over this screen
        Ideas.shown(this);
        // hear about a game of Who said it? started on the other phone
        QuizLive.get(this).watch();
        // and to New ideas, for "your recipes are ready"
        NewIdeas.get(this).watch();
        // count frames that took too long to draw, for the manager's Devices tab
        Lag.watch(this);
    }

    @Override
    protected void onPause() {
        super.onPause();
        Ideas.hidden(this);
        Lag.stop(this);
        // anything waiting to be saved is saved now (the app may be closed next)
        Store.flush(this);
        // the theme was changed on another screen: redraw this one in the new colours
        if (themeUsed != Themes.index(this)) recreate();
    }
}
