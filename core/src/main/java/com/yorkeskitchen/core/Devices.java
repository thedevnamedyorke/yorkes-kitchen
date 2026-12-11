package com.yorkeskitchen.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The phones in a household, for the desktop manager (manager/manager.html).
 *
 * Each phone writes a {@link Report} about itself when the app opens (and every few
 * minutes while it's open): model, app version, permissions, storage, recent errors and
 * its own settings. The manager can send a phone new settings as {@link Wanted}; the
 * phone applies them the next time it opens, and says so in its next report.
 *
 * Both live in the household's "photodata" collection as "device-&lt;id&gt;" and
 * "devicewant-&lt;id&gt;", because the phones never list that collection: they only fetch
 * photos by name. So older versions of the app leave them alone, and the Firestore rules
 * don't need changing.
 */
public final class Devices {
    private Devices() {}

    public static final String REPORT_PREFIX = "device-";
    public static final String WANTED_PREFIX = "devicewant-";
    /** Errors kept in a report: the newest ones. */
    public static final int MAX_ERRORS = 25;
    /** Longest error detail kept (a stack trace is cut down to this). */
    public static final int MAX_DETAIL = 2000;

    /** One error on a phone. */
    public static final class Problem {
        public long at;
        /** Where it happened: "Sync", "Photo upload", "Crash"… */
        public String where = "";
        public String message = "";
        /** The full detail, e.g. a stack trace. */
        public String detail = "";

        public static Problem of(long at, String where, String message, String detail) {
            Problem p = new Problem();
            p.at = at;
            p.where = where == null ? "" : where;
            p.message = message == null ? "" : message;
            p.detail = cut(detail == null ? "" : detail, MAX_DETAIL);
            return p;
        }
    }

    /** What a phone says about itself. */
    public static final class Report {
        public String id = "";
        /** What people call it: "Emily's phone". */
        public String name = "";
        public String model = "";
        public String android = "";
        public String appVersion = "";
        public long firstSeen, lastSeen;
        public String syncStatus = "";
        public boolean demo;
        public boolean notifications, camera;
        public long photoBytes, freeBytes;
        public int recipes, awaiting;
        /** This phone's own settings (not synced): theme, handsFree, pricing, reminders… */
        public Map<String, Object> settings = new LinkedHashMap<>();
        /** The last {@link Wanted#seq} this phone applied. */
        public long appliedSeq;
        public List<Problem> problems = new ArrayList<>();
        /** The app's memory in use and the most it may use, in bytes (a leak shows as a climb). */
        public long memoryUsed, memoryMax;
        /** Screen name → frames that took too long to draw (felt as lag), since the app started. */
        public Map<String, Object> slowFrames = new LinkedHashMap<>();

        /** Adds an error, keeping only the newest {@link #MAX_ERRORS}. */
        public void add(Problem p) {
            problems.add(p);
            while (problems.size() > MAX_ERRORS) problems.remove(0);
        }
    }

    /** Settings the manager wants a phone to use. Empty values mean "leave it". */
    public static final class Wanted {
        /** Goes up each time the manager changes something, so a phone applies it once. */
        public long seq;
        public Map<String, Object> settings = new LinkedHashMap<>();
    }

    public static Map<String, Object> toJson(Report r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", r.id);
        m.put("name", r.name);
        m.put("model", r.model);
        m.put("android", r.android);
        m.put("appVersion", r.appVersion);
        m.put("firstSeen", r.firstSeen);
        m.put("lastSeen", r.lastSeen);
        m.put("syncStatus", r.syncStatus);
        m.put("demo", r.demo);
        m.put("notifications", r.notifications);
        m.put("camera", r.camera);
        m.put("photoBytes", r.photoBytes);
        m.put("freeBytes", r.freeBytes);
        m.put("recipes", r.recipes);
        m.put("awaiting", r.awaiting);
        m.put("settings", r.settings);
        m.put("appliedSeq", r.appliedSeq);
        m.put("memoryUsed", r.memoryUsed);
        m.put("memoryMax", r.memoryMax);
        m.put("slowFrames", r.slowFrames);
        List<Object> ps = new ArrayList<>();
        for (Problem p : r.problems) {
            Map<String, Object> pm = new LinkedHashMap<>();
            pm.put("at", p.at);
            pm.put("where", p.where);
            pm.put("message", p.message);
            pm.put("detail", p.detail);
            ps.add(pm);
        }
        m.put("problems", ps);
        return m;
    }

    public static Report reportFromJson(String json) {
        Map<String, Object> m = Json.obj(Json.parse(json));
        Report r = new Report();
        r.id = Json.str(m, "id", "");
        r.name = Json.str(m, "name", "");
        r.model = Json.str(m, "model", "");
        r.android = Json.str(m, "android", "");
        r.appVersion = Json.str(m, "appVersion", "");
        r.firstSeen = number(m.get("firstSeen"));
        r.lastSeen = number(m.get("lastSeen"));
        r.syncStatus = Json.str(m, "syncStatus", "");
        r.demo = Boolean.TRUE.equals(m.get("demo"));
        r.notifications = Boolean.TRUE.equals(m.get("notifications"));
        r.camera = Boolean.TRUE.equals(m.get("camera"));
        r.photoBytes = number(m.get("photoBytes"));
        r.freeBytes = number(m.get("freeBytes"));
        r.recipes = (int) number(m.get("recipes"));
        r.awaiting = (int) number(m.get("awaiting"));
        Object s = m.get("settings");
        if (s instanceof Map) r.settings.putAll(Json.obj(s));
        r.appliedSeq = number(m.get("appliedSeq"));
        r.memoryUsed = number(m.get("memoryUsed"));
        r.memoryMax = number(m.get("memoryMax"));
        Object slow = m.get("slowFrames");
        if (slow instanceof Map) r.slowFrames.putAll(Json.obj(slow));
        Object ps = m.get("problems");
        if (ps instanceof List) {
            for (Object o : (List<?>) ps) {
                Map<String, Object> pm = Json.obj(o);
                r.problems.add(Problem.of(number(pm.get("at")), Json.str(pm, "where", ""),
                        Json.str(pm, "message", ""), Json.str(pm, "detail", "")));
            }
        }
        return r;
    }

    public static Map<String, Object> toJson(Wanted w) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("seq", w.seq);
        m.put("settings", w.settings);
        return m;
    }

    public static Wanted wantedFromJson(String json) {
        Map<String, Object> m = Json.obj(Json.parse(json));
        Wanted w = new Wanted();
        w.seq = number(m.get("seq"));
        Object s = m.get("settings");
        if (s instanceof Map) w.settings.putAll(Json.obj(s));
        return w;
    }

    /** True when the manager's wanted settings are newer than the ones the phone applied. */
    public static boolean shouldApply(Wanted w, long appliedSeq) {
        return w != null && w.seq > appliedSeq;
    }

    /**
     * "1.2.2" is older than "1.3.0"; a preview ("1.3.0-preview") counts as older than
     * the release of the same number. Used to flag a phone that hasn't updated.
     */
    public static boolean isBehind(String version, String latest) {
        int[] a = parts(version), b = parts(latest);
        for (int i = 0; i < 3; i++) if (a[i] != b[i]) return a[i] < b[i];
        return version.contains("-") && !latest.contains("-");
    }

    private static int[] parts(String v) {
        int[] out = new int[3];
        String[] p = (v == null ? "" : v).replaceFirst("^v", "").split("-")[0].split("\\.");
        for (int i = 0; i < 3 && i < p.length; i++) {
            try { out[i] = Integer.parseInt(p[i].trim()); } catch (NumberFormatException ignored) { }
        }
        return out;
    }

    /** Cuts long text to {@code max} characters, saying how much was left out. */
    public static String cut(String s, int max) {
        if (s.length() <= max) return s;
        return s.substring(0, max) + "\n… (" + (s.length() - max) + " more characters)";
    }

    private static long number(Object o) {
        return o instanceof Number ? ((Number) o).longValue() : 0;
    }
}
