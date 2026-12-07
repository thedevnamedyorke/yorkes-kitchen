package com.yorkeskitchen.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reading a recipe card with Claude (optional: needs an API key in Settings).
 *
 * The app sends the photo(s) with the instructions below and gets back the recipe as
 * JSON in a fixed shape, which this class turns into a Recipe. The network call itself
 * is in the app (ClaudeReader); everything here is plain Java so it can be tested.
 */
public final class ClaudeRecipe {
    private ClaudeRecipe() {}

    /** The model that reads the cards: good at photos of text, and cheap per card. */
    public static final String MODEL = "claude-sonnet-5-5";
    public static final String URL = "https://api.anthropic.com/v1/messages";
    public static final String API_VERSION = "2023-06-01";
    /** What a shared key looks like in a QR code, so the scanner knows what it is. */
    public static final String QR_PREFIX = "YK-CLAUDE-KEY:";

    /** What we ask Claude to do with the photo. */
    public static String prompt(int householdSize) {
        int people = householdSize > 0 ? householdSize : 2;
        return "These photos are one recipe (a recipe card or a page; several photos are its pages in order). "
                + "Read it and reply with only a JSON object, no other text, in this shape:\n"
                + "{\"name\": \"\", \"serves\": 0, \"prepMinutes\": 0, \"cookMinutes\": 0,\n"
                + " \"ingredients\": [{\"amount\": \"\", \"name\": \"\", \"prep\": \"\"}],\n"
                + " \"method\": [\"\"], \"notes\": \"\"}\n"
                + "Rules:\n"
                + "- name: the recipe's title in normal Title Case, not a recipe number.\n"
                + "- If amounts are given for different numbers of portions (columns like \"2 portions\" and "
                + "\"4 portions\"), use the column for " + people + " portions if there is one, otherwise the "
                + "first column, and set serves to that number of portions. Otherwise serves is what the recipe says.\n"
                + "- ingredients: one per item. amount is the quantity and unit as written (\"140g\", \"2 tsp\", "
                + "\"1\", \"a handful\"), or \"\" if none. name is what you'd buy, lower case and singular where "
                + "natural (\"onion\", \"basmati rice\", \"chopped tomatoes\" for a tin). prep is how to prepare it "
                + "if the card says (\"chopped\", \"deseeded and sliced\"), else \"\". Leave out allergen notes "
                + "like \"(soya)\". Include items from a \"you'll also need\" list.\n"
                + "- method: one entry per step, in order, without step numbers, bullets or sub-headings.\n"
                + "- prepMinutes / cookMinutes: from the card if given (a single total time goes in cookMinutes), else 0.\n"
                + "- notes: tips or serving suggestions on the card, else \"\". Leave out nutrition badges and syns.\n"
                + "- Fix obvious misreadings from the photo, but don't invent anything that isn't on the card.";
    }

    /** The request body for the Messages API: the photos (base64 JPEG) then the instructions. */
    public static String request(List<String> base64Jpegs, int householdSize) {
        List<Object> content = new ArrayList<>();
        for (String img : base64Jpegs) {
            Map<String, Object> source = new LinkedHashMap<>();
            source.put("type", "base64");
            source.put("media_type", "image/jpeg");
            source.put("data", img);
            Map<String, Object> block = new LinkedHashMap<>();
            block.put("type", "image");
            block.put("source", source);
            content.add(block);
        }
        Map<String, Object> text = new LinkedHashMap<>();
        text.put("type", "text");
        text.put("text", prompt(householdSize));
        content.add(text);
        Map<String, Object> message = new LinkedHashMap<>();
        message.put("role", "user");
        message.put("content", content);
        List<Object> messages = new ArrayList<>();
        messages.add(message);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", MODEL);
        body.put("max_tokens", 4000);
        body.put("messages", messages);
        return Json.write(body);
    }

    /**
     * The recipe from Claude's reply (the whole API response), with ingredient names
     * tidied to the household's spellings. Throws IllegalArgumentException if there's
     * no recipe in it.
     */
    public static Recipe fromReply(String apiResponse, List<String> known) {
        Map<String, Object> resp = Json.obj(Json.parse(apiResponse));
        StringBuilder text = new StringBuilder();
        Object content = resp.get("content");
        if (content instanceof List) {
            for (Object o : (List<?>) content) {
                Map<String, Object> block = Json.obj(o);
                if ("text".equals(Json.str(block, "type", ""))) text.append(Json.str(block, "text", ""));
            }
        }
        String t = text.toString();
        int start = t.indexOf('{'), end = t.lastIndexOf('}');
        if (start < 0 || end <= start) throw new IllegalArgumentException("Claude didn't send back a recipe");
        Map<String, Object> m = Json.obj(Json.parse(t.substring(start, end + 1)));

        Recipe r = new Recipe();
        r.name = RecipeTextParser.tidyTitle(Json.str(m, "name", "").trim());
        r.serves = Json.integer(m, "serves", 0);
        r.prepMinutes = Json.integer(m, "prepMinutes", 0);
        r.cookMinutes = Json.integer(m, "cookMinutes", 0);
        r.notes = Json.str(m, "notes", "").trim();
        Object ings = m.get("ingredients");
        if (ings instanceof List) {
            for (Object o : (List<?>) ings) {
                Map<String, Object> i = Json.obj(o);
                String name = Json.str(i, "name", "").trim();
                if (name.isEmpty()) continue;
                r.ingredients.add(IngredientBook.of(Json.str(i, "amount", ""), name, Json.str(i, "prep", ""), known));
            }
        }
        Object steps = m.get("method");
        if (steps instanceof List) {
            for (Object o : (List<?>) steps) {
                String s = String.valueOf(o).trim();
                if (!s.isEmpty() && !s.equals("null")) r.method.add(s);
            }
        }
        if (r.name.isEmpty() && r.ingredients.isEmpty()) throw new IllegalArgumentException("Claude couldn't find a recipe in the photo");
        return r;
    }

    /** A plain-English reason for an API error, to show on the phone. */
    public static String problem(int httpCode, String body) {
        String b = body == null ? "" : body.toLowerCase(java.util.Locale.ROOT);
        if (httpCode == 401) return "the Claude API key isn't right (Settings → Read recipe cards with Claude)";
        if (httpCode == 403) return "that Claude API key isn't allowed to do this";
        if (b.contains("credit balance")) return "the Claude account is out of credit (top up at console.anthropic.com)";
        if (httpCode == 429 || httpCode == 529 || httpCode >= 500) return "Claude is busy right now; try again in a minute";
        if (httpCode == 413) return "the photo is too big";
        return "Claude said no (" + httpCode + ")";
    }

    /** True if this looks like an Anthropic API key, to catch a bad paste. */
    public static boolean looksLikeKey(String key) {
        return key != null && key.trim().matches("sk-ant-[A-Za-z0-9_\\-]{20,}");
    }
}
