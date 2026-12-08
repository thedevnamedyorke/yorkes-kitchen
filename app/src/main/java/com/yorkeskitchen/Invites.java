package com.yorkeskitchen;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * "Lewis started a game, tap to join" should be said once per game, and only while it's
 * fresh. The phone remembers which games it has invited you to (it used to forget when the
 * app restarted, so finished games kept inviting you again).
 */
final class Invites {
    private Invites() {}

    /** An invite older than this is stale: the game has probably been played already. */
    static final long FRESH_MS = 30 * 60 * 1000L;

    /** True the first time it's asked about this game, if the game started in the last half hour. */
    static synchronized boolean firstTime(Context c, String game, String gameId, long startedAt) {
        if (System.currentTimeMillis() - startedAt > FRESH_MS) return false;
        SharedPreferences p = c.getApplicationContext().getSharedPreferences("invites", Context.MODE_PRIVATE);
        String key = game + "-last";
        if (gameId.equals(p.getString(key, ""))) return false;
        p.edit().putString(key, gameId).apply();
        return true;
    }
}
