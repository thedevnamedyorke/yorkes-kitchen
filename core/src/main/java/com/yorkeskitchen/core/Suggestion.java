package com.yorkeskitchen.core;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * An idea for the app, sent from a phone ("Suggest a feature") to the desktop manager,
 * where it's approved, rejected, started or marked done. Each time that changes, the
 * phone that sent it shows a big message with a sound ({@link #headline()}).
 *
 * Kept in the household's "photodata" collection as "suggestion-&lt;id&gt;" (see Devices for
 * why there), so older versions of the app leave them alone.
 */
public final class Suggestion {
    public static final String PREFIX = "suggestion-";
    public static final String NEW = "new";
    public static final String APPROVED = "approved";
    public static final String REJECTED = "rejected";
    public static final String IN_PROGRESS = "in progress";
    public static final String DONE = "done";
    /** Longest idea that can be sent. */
    public static final int MAX_TEXT = 2000;

    public String id = Ids.newId();
    public String text = "";
    /** Who sent it: the phone's name ("Emily's phone"). */
    public String by = "";
    /** The phone that sent it (Devices id), which is told when it changes. */
    public String deviceId = "";
    public long createdAt;
    public String status = NEW;
    /** A note back from the manager: why, or what's coming. */
    public String reply = "";
    /** The app version it arrived in, once done ("1.5.0"). */
    public String version = "";
    public long updatedAt;

    public static Suggestion of(String text, String by, String deviceId, long now) {
        Suggestion s = new Suggestion();
        String t = text == null ? "" : text.trim();
        s.text = t.length() > MAX_TEXT ? t.substring(0, MAX_TEXT) : t;
        s.by = by == null ? "" : by;
        s.deviceId = deviceId == null ? "" : deviceId;
        s.createdAt = now;
        s.updatedAt = now;
        return s;
    }

    /**
     * True when the phone should tell its owner: the status or the reply is different from
     * what it last showed ({@code seenStatus}/{@code seenReply}). A brand new idea isn't news.
     */
    public boolean isNewsSince(String seenStatus, String seenReply) {
        if (NEW.equals(status) && (seenStatus == null || NEW.equals(seenStatus)) && reply.isEmpty()) return false;
        return !status.equals(seenStatus) || !reply.equals(seenReply == null ? "" : seenReply);
    }

    /** The big emoji for the message. */
    public String emoji() {
        switch (status) {
            case APPROVED: return "👍";
            case REJECTED: return "🙅";
            case IN_PROGRESS: return "🛠";
            case DONE: return "🎉";
            default: return "💬";
        }
    }

    /** The big line on the phone: "Your idea was approved!" */
    public String headline() {
        switch (status) {
            case APPROVED: return "Your idea was approved!";
            case REJECTED: return "Your idea won't be added";
            case IN_PROGRESS: return "Your idea is being built!";
            case DONE: return version.isEmpty() ? "Your idea is in the app!" : "Your idea is in version " + version + "!";
            default: return "A reply about your idea";
        }
    }

    /** Short label for a list: "Approved", "In progress"… */
    public String label() {
        switch (status) {
            case APPROVED: return "Approved";
            case REJECTED: return "Not this time";
            case IN_PROGRESS: return "Being built";
            case DONE: return version.isEmpty() ? "Done" : "Done in " + version;
            default: return "Waiting for a decision";
        }
    }

    public static Map<String, Object> toJson(Suggestion s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", s.id);
        m.put("text", s.text);
        m.put("by", s.by);
        m.put("deviceId", s.deviceId);
        m.put("createdAt", s.createdAt);
        m.put("status", s.status);
        m.put("reply", s.reply);
        m.put("version", s.version);
        m.put("updatedAt", s.updatedAt);
        return m;
    }

    public static Suggestion fromJson(String json) {
        Map<String, Object> m = Json.obj(Json.parse(json));
        Suggestion s = new Suggestion();
        s.id = Json.str(m, "id", s.id);
        s.text = Json.str(m, "text", "");
        s.by = Json.str(m, "by", "");
        s.deviceId = Json.str(m, "deviceId", "");
        s.createdAt = number(m.get("createdAt"));
        s.status = Json.str(m, "status", NEW);
        s.reply = Json.str(m, "reply", "");
        s.version = Json.str(m, "version", "");
        s.updatedAt = number(m.get("updatedAt"));
        return s;
    }

    private static long number(Object o) {
        return o instanceof Number ? ((Number) o).longValue() : 0;
    }
}
