package com.yorkeskitchen.pcreader;

import com.yorkeskitchen.core.ClaudeCard;
import com.yorkeskitchen.core.Codec;
import com.yorkeskitchen.core.IngredientBook;
import com.yorkeskitchen.core.Json;
import com.yorkeskitchen.core.KitchenData;
import com.yorkeskitchen.core.Recipe;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.io.FileWriter;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.TimeUnit;

/**
 * The PC reader: runs on the household's laptop and reads queued recipe photos with
 * Claude Code (signed in with the household's Claude plan).
 *
 * On the phone, "Read with Claude" saves the recipe with the phone's quick read, marks
 * it as waiting and uploads the photo (the normal household sync). This program, every
 * couple of minutes while the laptop is on:
 *   1. lists the household's recipes and picks the ones marked waiting;
 *   2. downloads each one's page photos;
 *   3. runs `claude -p` to read them (see ClaudeCard for the instructions);
 *   4. puts the result into the recipe and saves it back, which syncs to the phones.
 *
 * It talks to Firestore over its plain web API, signed in the same way the phones are
 * (anonymously, with the household code). Settings come from pc-reader.properties next
 * to the jar (made by install.cmd); messages go to pc-reader.log there too.
 */
public final class PcReader {
    private static final String FIRESTORE = "https://firestore.googleapis.com/v1/projects/";
    private static final Duration EVERY = Duration.ofMinutes(2);

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).build();
    private final Path home;
    private final String household, apiKey, project, claude;
    private final int householdSize;
    private String idToken = "", refreshToken = "";
    private long tokenExpires;
    private PrintWriter log;

    public static void main(String[] args) throws Exception {
        Path home = Path.of(PcReader.class.getProtectionDomain().getCodeSource().getLocation().toURI()).getParent();
        try {
            PcReader r = new PcReader(home);
            if (args.length > 0 && args[0].equals("--once")) {
                r.round();
                r.say("Connected to the household. Nothing went wrong.");
            } else {
                r.run();
            }
        } catch (Exception e) {
            System.err.println("The PC reader couldn't start: " + e.getMessage());
            System.exit(1);
        }
    }

    PcReader(Path home) throws IOException {
        this.home = home;
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(home.resolve("pc-reader.properties"))) {
            p.load(in);
        }
        household = p.getProperty("household", "").trim();
        claude = p.getProperty("claude", "claude").trim();
        householdSize = Integer.parseInt(p.getProperty("people", "2").trim());
        // the Firebase project's details: the same ones the app is built with
        try (InputStream in = PcReader.class.getResourceAsStream("/google-services.json")) {
            if (in == null) throw new IOException("google-services.json is missing from the jar");
            Map<String, Object> gs = Json.obj(Json.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8)));
            project = Json.str(Json.obj(gs.get("project_info")), "project_id", "");
            Map<String, Object> client = Json.obj(((List<?>) gs.get("client")).get(0));
            apiKey = Json.str(Json.obj(((List<?>) client.get("api_key")).get(0)), "current_key", "");
        }
        if (!household.matches("YK-[2-9A-Z]{4}-[2-9A-Z]{4}")) {
            throw new IOException("Put your household code (Settings > Household code in the app) in pc-reader.properties");
        }
        log = new PrintWriter(new FileWriter(home.resolve("pc-reader.log").toFile(), StandardCharsets.UTF_8, true), true);
    }

    private void say(String s) {
        String line = LocalDateTime.now().withNano(0) + "  " + s;
        System.out.println(line);
        log.println(line);
    }

    /** Checks for waiting photos every couple of minutes, for as long as the laptop is on. */
    void run() throws InterruptedException {
        say("Started. Household " + household + ", checking every " + EVERY.toMinutes() + " minutes.");
        while (true) {
            try {
                round();
            } catch (Exception e) {
                say("Couldn't check the queue: " + e.getMessage() + " (will try again)");
            }
            Thread.sleep(EVERY.toMillis());
        }
    }

    /** One look at the queue: reads every waiting recipe it can. */
    void round() throws Exception {
        signIn();
        Map<String, String> docs = listRecipes();
        KitchenData all = new KitchenData();
        List<String> waiting = new ArrayList<>();
        for (Map.Entry<String, String> e : docs.entrySet()) {
            Recipe r = Codec.recipeFromJson(e.getValue());
            r.id = e.getKey();
            all.recipes.add(r);
            if (Recipe.AI_WAITING.equals(r.aiStatus)) waiting.add(r.id);
        }
        if (waiting.isEmpty()) return;
        say(waiting.size() + " waiting to be read");
        List<String> known = IngredientBook.known(all);
        for (String id : waiting) {
            try {
                read(id, known);
            } catch (Exception e) {
                say("  " + id + ": " + e.getMessage());
            }
        }
    }

    private void read(String id, List<String> known) throws Exception {
        List<byte[]> pages = new ArrayList<>();
        for (int n = 0; n < 10; n++) {
            String b64 = getJson("photodata/" + id + "-page" + n);
            if (b64 == null) break;
            pages.add(Base64.getMimeDecoder().decode(b64));
        }
        if (pages.isEmpty()) {
            say("  " + id + ": photo not uploaded yet, will try again");
            return;
        }
        Path dir = Files.createTempDirectory("yk-card");
        List<String> files = new ArrayList<>();
        for (int i = 0; i < pages.size(); i++) {
            Path f = dir.resolve("page" + (i + 1) + ".jpg");
            Files.write(f, pages.get(i));
            files.add(f.toString());
        }
        String status;
        Recipe read = null;
        try {
            read = ClaudeCard.fromAnswer(askClaude(dir, ClaudeCard.prompt(files, householdSize)), known);
            status = Recipe.AI_DONE;
        } catch (IllegalArgumentException e) {
            status = "failed: " + e.getMessage();
        } finally {
            for (String f : files) Files.deleteIfExists(Path.of(f));
            Files.deleteIfExists(dir);
        }

        // read the recipe again just before saving, in case a phone changed it meanwhile
        String now = getJson("recipes/" + id);
        if (now == null) return; // deleted
        Recipe r = Codec.recipeFromJson(now);
        r.id = id;
        if (!Recipe.AI_WAITING.equals(r.aiStatus)) return; // someone took it out of the queue
        if (read != null) {
            boolean used = ClaudeCard.merge(r, read);
            say("  " + r.name + (used ? ": read" : ": already checked on a phone, left as it was"));
        } else {
            r.aiStatus = status;
            say("  " + r.name + ": " + status);
        }
        putJson("recipes/" + id, Json.write(Codec.recipeJson(r)));
    }

    /** Runs Claude Code on its own, with the photos' folder as its working folder. */
    private String askClaude(Path dir, String prompt) throws Exception {
        List<String> cmd = new ArrayList<>();
        boolean windows = System.getProperty("os.name").toLowerCase().contains("win");
        if (windows) { cmd.add("cmd"); cmd.add("/c"); }
        cmd.add(claude);
        cmd.add("-p");
        cmd.add("--output-format");
        cmd.add("json");
        cmd.add("--allowedTools");
        cmd.add("Read");
        Process p = new ProcessBuilder(cmd).directory(dir.toFile()).redirectErrorStream(false).start();
        try (OutputStream in = p.getOutputStream()) {
            in.write(prompt.getBytes(StandardCharsets.UTF_8));
        }
        byte[] out = p.getInputStream().readAllBytes();
        if (!p.waitFor(5, TimeUnit.MINUTES)) {
            p.destroyForcibly();
            throw new IOException("Claude took too long");
        }
        String text = new String(out, StandardCharsets.UTF_8);
        if (p.exitValue() != 0 && text.isBlank()) {
            throw new IOException("Claude Code didn't run (is it installed and signed in? try `claude` in a terminal)");
        }
        Map<String, Object> m = Json.obj(Json.parse(text.substring(text.indexOf('{'))));
        if (Json.bool(m, "is_error", false)) {
            throw new IOException("Claude Code said: " + Json.str(m, "result", "an error"));
        }
        return Json.str(m, "result", "");
    }

    // ---------- Firebase over its web API ----------

    /** Signs in like a phone does (anonymously), keeping the same sign-in between runs. */
    private void signIn() throws Exception {
        if (!idToken.isEmpty() && System.currentTimeMillis() < tokenExpires - 60_000) return;
        Path saved = home.resolve("pc-reader.signin");
        if (refreshToken.isEmpty() && Files.exists(saved)) refreshToken = Files.readString(saved).trim();
        Map<String, Object> m;
        if (!refreshToken.isEmpty()) {
            m = post("https://securetoken.googleapis.com/v1/token?key=" + apiKey,
                    "grant_type=refresh_token&refresh_token=" + URLEncoder.encode(refreshToken, StandardCharsets.UTF_8),
                    "application/x-www-form-urlencoded");
            idToken = Json.str(m, "id_token", "");
            refreshToken = Json.str(m, "refresh_token", refreshToken);
            tokenExpires = System.currentTimeMillis() + Long.parseLong(Json.str(m, "expires_in", "3600")) * 1000;
        } else {
            m = post("https://identitytoolkit.googleapis.com/v1/accounts:signUp?key=" + apiKey,
                    "{\"returnSecureToken\":true}", "application/json");
            idToken = Json.str(m, "idToken", "");
            refreshToken = Json.str(m, "refreshToken", "");
            tokenExpires = System.currentTimeMillis() + Long.parseLong(Json.str(m, "expiresIn", "3600")) * 1000;
        }
        if (idToken.isEmpty()) throw new IOException("couldn't sign in to the household sync");
        Files.writeString(saved, refreshToken);
    }

    private Map<String, Object> post(String url, String body, String type) throws Exception {
        HttpResponse<String> r = http.send(HttpRequest.newBuilder(URI.create(url))
                .header("Content-Type", type).POST(HttpRequest.BodyPublishers.ofString(body)).build(),
                HttpResponse.BodyHandlers.ofString());
        if (r.statusCode() >= 400) throw new IOException("sign-in failed (" + r.statusCode() + "): " + r.body());
        return Json.obj(Json.parse(r.body()));
    }

    private String base() {
        return FIRESTORE + project + "/databases/(default)/documents/households/" + household + "/";
    }

    /** All recipe documents: id -> json. */
    private Map<String, String> listRecipes() throws Exception {
        Map<String, String> out = new LinkedHashMap<>();
        String page = "";
        do {
            String url = base() + "recipes?pageSize=300" + (page.isEmpty() ? "" : "&pageToken=" + page);
            Map<String, Object> m = Json.obj(Json.parse(send(HttpRequest.newBuilder(URI.create(url)).GET())));
            Object docs = m.get("documents");
            if (docs instanceof List) {
                for (Object o : (List<?>) docs) {
                    Map<String, Object> d = Json.obj(o);
                    String name = Json.str(d, "name", "");
                    String json = fieldJson(d);
                    if (json != null) out.put(name.substring(name.lastIndexOf('/') + 1), json);
                }
            }
            page = Json.str(m, "nextPageToken", "");
        } while (!page.isEmpty());
        return out;
    }

    /** One document's "json" field, or null if it isn't there. */
    private String getJson(String path) throws Exception {
        HttpResponse<String> r = http.send(HttpRequest.newBuilder(URI.create(base() + path))
                .header("Authorization", "Bearer " + idToken).GET().build(), HttpResponse.BodyHandlers.ofString());
        if (r.statusCode() == 404) return null;
        if (r.statusCode() >= 400) throw new IOException("couldn't read " + path + " (" + r.statusCode() + ")");
        return fieldJson(Json.obj(Json.parse(r.body())));
    }

    private void putJson(String path, String json) throws Exception {
        Map<String, Object> value = new LinkedHashMap<>();
        value.put("stringValue", json);
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("json", value);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("fields", fields);
        send(HttpRequest.newBuilder(URI.create(base() + path + "?updateMask.fieldPaths=json"))
                .method("PATCH", HttpRequest.BodyPublishers.ofString(Json.write(body)))
                .header("Content-Type", "application/json"));
    }

    private String send(HttpRequest.Builder b) throws Exception {
        HttpResponse<String> r = http.send(b.header("Authorization", "Bearer " + idToken).build(),
                HttpResponse.BodyHandlers.ofString());
        if (r.statusCode() >= 400) throw new IOException("household sync said " + r.statusCode() + ": " + r.body());
        return r.body();
    }

    private static String fieldJson(Map<String, Object> doc) {
        Map<String, Object> fields = Json.obj(doc.get("fields"));
        if (fields == null || !fields.containsKey("json")) return null;
        return Json.str(Json.obj(fields.get("json")), "stringValue", null);
    }
}
