package com.yorkeskitchen.core;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Finds a time in a method step, e.g. "simmer for 15-20 mins" -> 20 minutes. */
public final class StepTimers {
    private static final Pattern TIME = Pattern.compile(
            "(\\d+)(?:\\s*(?:-|–|to)\\s*(\\d+))?\\s*(hours?|hrs?|minutes?|mins?)\\b", Pattern.CASE_INSENSITIVE);

    private StepTimers() {}

    /** Minutes for the longest time mentioned, or 0 if there isn't one. */
    public static int minutes(String step) {
        Matcher m = TIME.matcher(step);
        int best = 0;
        while (m.find()) {
            int n = Integer.parseInt(m.group(2) != null ? m.group(2) : m.group(1));
            int mins = m.group(3).toLowerCase().startsWith("h") ? n * 60 : n;
            if (mins > best && mins <= 24 * 60) best = mins;
        }
        return best;
    }
}
