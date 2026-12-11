package com.yorkeskitchen;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.view.GestureDetector;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.yorkeskitchen.core.Recipe;
import com.yorkeskitchen.core.StepTimers;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Cooking one step at a time in big text. Tap Next / Back, swipe, or tap the step.
 * With Hands-free cooking on (Settings), each step is read aloud and you can say
 * "next", "back", "repeat" or "timer" without touching the phone.
 */
public class StepsActivity extends BaseActivity {
    public static final String EXTRA_ID = "recipe_id";
    private static final String PREFS = "app", KEY = "handsFree";

    private final List<String> steps = new ArrayList<>();
    private String recipeName = "";
    private int index;
    private boolean handsFree;

    private TextView counter, stepText, listening;
    private LinearProgressIndicator progress;
    private MaterialButton timer, back, next;

    private TextToSpeech tts;
    private boolean ttsReady;
    private SpeechRecognizer recognizer;
    private boolean listeningOn;
    private final Handler main = new Handler(Looper.getMainLooper());

    private final ActivityResultLauncher<String> micPermission = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) startListening();
                else Ui.toast(this, "Without the microphone, use the buttons or swipe. Steps are still read aloud.");
            });

    public static boolean handsFree(Context c) {
        return c.getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(KEY, false);
    }

    public static void setHandsFree(Context c, boolean on) {
        c.getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(KEY, on).apply();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_steps);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        Recipe r = Store.get(this).recipe(getIntent().getStringExtra(EXTRA_ID));
        if (r == null || r.method.isEmpty()) {
            Ui.toast(this, "This recipe has no method steps");
            finish();
            return;
        }
        recipeName = r.name;
        setTitle(r.name);
        steps.addAll(r.method);
        if (savedInstanceState != null) index = savedInstanceState.getInt("index", 0);
        handsFree = handsFree(this);

        counter = findViewById(R.id.counter);
        stepText = findViewById(R.id.step);
        listening = findViewById(R.id.listening);
        progress = findViewById(R.id.progress);
        timer = findViewById(R.id.timer);
        back = findViewById(R.id.back);
        next = findViewById(R.id.next);
        progress.setMax(steps.size());

        back.setOnClickListener(v -> go(index - 1));
        next.setOnClickListener(v -> go(index + 1));
        GestureDetector swipe = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(@NonNull MotionEvent e) {
                return true; // so we're told about the rest of the swipe or tap
            }

            @Override
            public boolean onFling(MotionEvent e1, @NonNull MotionEvent e2, float vx, float vy) {
                if (Math.abs(vx) < Math.abs(vy) || Math.abs(vx) < 600) return false;
                go(vx < 0 ? index + 1 : index - 1);
                return true;
            }

            @Override
            public boolean onSingleTapUp(@NonNull MotionEvent e) {
                go(index + 1);
                return true;
            }
        });
        View scroll = findViewById(R.id.scroll);
        scroll.setOnTouchListener((v, e) -> swipe.onTouchEvent(e) && false);
        stepText.setOnTouchListener((v, e) -> swipe.onTouchEvent(e));

        if (handsFree) {
            tts = new TextToSpeech(this, status -> {
                if (status != TextToSpeech.SUCCESS) return;
                tts.setLanguage(Locale.UK);
                tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                    @Override public void onStart(String id) { main.post(StepsActivity.this::stopListening); }
                    @Override public void onDone(String id) { main.post(StepsActivity.this::startListening); }
                    @Override public void onError(String id) { main.post(StepsActivity.this::startListening); }
                });
                ttsReady = true;
                speak();
            });
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                    != PackageManager.PERMISSION_GRANTED) {
                micPermission.launch(Manifest.permission.RECORD_AUDIO);
            }
        }
        show();
    }

    private void go(int to) {
        if (to < 0) return;
        if (to >= steps.size()) {
            Ui.toast(this, "That's the last step. Enjoy!");
            if (ttsReady) tts.speak("That's the last step. Enjoy!", TextToSpeech.QUEUE_FLUSH, null, "end");
            return;
        }
        index = to;
        show();
        speak();
    }

    private void show() {
        counter.setText("Step " + (index + 1) + " of " + steps.size());
        stepText.setText(steps.get(index));
        progress.setProgressCompat(index + 1, true);
        back.setEnabled(index > 0);
        next.setText(index == steps.size() - 1 ? "Done" : "Next");
        if (index == steps.size() - 1) next.setOnClickListener(v -> finish());
        else next.setOnClickListener(v -> go(index + 1));
        int mins = StepTimers.minutes(steps.get(index));
        timer.setVisibility(mins > 0 ? View.VISIBLE : View.GONE);
        timer.setText("⏱  Start " + Ui.minutes(mins) + " timer");
        timer.setOnClickListener(v -> startTimer(mins));
    }

    private void speak() {
        if (!ttsReady) return;
        tts.speak("Step " + (index + 1) + ". " + steps.get(index), TextToSpeech.QUEUE_FLUSH, null, "step" + index);
    }

    private void startTimer(int minutes) {
        if (minutes <= 0) return;
        try {
            startActivity(new Intent(android.provider.AlarmClock.ACTION_SET_TIMER)
                    .putExtra(android.provider.AlarmClock.EXTRA_LENGTH, minutes * 60)
                    .putExtra(android.provider.AlarmClock.EXTRA_MESSAGE, recipeName)
                    .putExtra(android.provider.AlarmClock.EXTRA_SKIP_UI, true));
            Ui.toast(this, Ui.minutes(minutes) + " timer started");
        } catch (android.content.ActivityNotFoundException e) {
            Ui.toast(this, "Couldn't find a clock app for timers");
        }
    }

    // ---------- listening for "next", "back", "repeat", "timer" ----------

    private void startListening() {
        if (!handsFree || isFinishing() || isDestroyed() || !resumed()
                || !SpeechRecognizer.isRecognitionAvailable(this)) return;
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) return;
        if (recognizer == null) {
            recognizer = SpeechRecognizer.createSpeechRecognizer(this);
            recognizer.setRecognitionListener(new RecognitionListener() {
                @Override public void onReadyForSpeech(Bundle b) { listening.setVisibility(View.VISIBLE); }
                @Override public void onBeginningOfSpeech() {}
                @Override public void onRmsChanged(float v) {}
                @Override public void onBufferReceived(byte[] b) {}
                @Override public void onEndOfSpeech() {}
                @Override public void onError(int error) { listeningOn = false; again(); }
                @Override public void onResults(Bundle results) {
                    listeningOn = false;
                    if (!heard(results)) again();
                }
                @Override public void onPartialResults(Bundle partial) {
                    if (heard(partial)) {
                        recognizer.cancel();
                        listeningOn = false;
                    }
                }
                @Override public void onEvent(int type, Bundle b) {}
            });
        }
        if (listeningOn) return;
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-GB")
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3);
        listeningOn = true;
        recognizer.startListening(i);
    }

    private boolean resumed() {
        return getLifecycle().getCurrentState().isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED);
    }

    private void again() {
        main.postDelayed(this::startListening, 400);
    }

    private void stopListening() {
        if (recognizer != null && listeningOn) recognizer.cancel();
        listeningOn = false;
    }

    /** True if a command was heard and acted on. */
    private boolean heard(Bundle b) {
        ArrayList<String> words = b == null ? null : b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (words == null) return false;
        for (String w : words) {
            String s = w.toLowerCase(Locale.UK);
            if (s.matches(".*\\b(next|done|forward|carry on)\\b.*")) { go(index + 1); return true; }
            if (s.matches(".*\\b(back|previous|go back)\\b.*")) { go(index - 1); return true; }
            if (s.matches(".*\\b(repeat|again|say that again|what)\\b.*")) { speak(); return true; }
            if (s.matches(".*\\btimer\\b.*")) { startTimer(StepTimers.minutes(steps.get(index))); again(); return true; }
        }
        return false;
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("index", index);
    }

    /**
     * Hands-free listens for "next" in a loop. When this screen isn't showing (you've gone
     * to another app, or the phone is locked), that loop and any talking stop, so the
     * microphone isn't kept busy in your pocket; they start again when you come back.
     */
    @Override
    protected void onPause() {
        super.onPause();
        main.removeCallbacksAndMessages(null);
        stopListening();
        if (tts != null) tts.stop();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (handsFree) main.postDelayed(this::startListening, 400);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        main.removeCallbacksAndMessages(null);
        if (recognizer != null) recognizer.destroy();
        if (tts != null) tts.shutdown();
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
