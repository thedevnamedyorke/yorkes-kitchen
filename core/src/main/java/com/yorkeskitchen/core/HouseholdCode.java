package com.yorkeskitchen.core;

import java.security.SecureRandom;
import java.util.Locale;

/**
 * The code that links phones to the same kitchen, e.g. "YK-7KQ4-M9TD".
 * Made once, on the first phone; the others type or scan it.
 * No 0/O or 1/I/L, so it's easy to read out.
 */
public final class HouseholdCode {
    private static final String ALPHABET = "23456789ABCDEFGHJKMNPQRSTUVWXYZ";
    private static final SecureRandom RANDOM = new SecureRandom();

    private HouseholdCode() {}

    public static String newCode() {
        StringBuilder sb = new StringBuilder("YK-");
        for (int i = 0; i < 8; i++) {
            if (i == 4) sb.append('-');
            sb.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }

    /** Tidies what someone typed: "yk 7kq4 m9td" -> "YK-7KQ4-M9TD". Returns null if it isn't a valid code. */
    public static String normalise(String input) {
        if (input == null) return null;
        String s = input.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
        if (s.startsWith("YK")) s = s.substring(2);
        if (s.length() != 8) return null;
        for (char c : s.toCharArray()) if (ALPHABET.indexOf(c) < 0) return null;
        return "YK-" + s.substring(0, 4) + "-" + s.substring(4);
    }
}
