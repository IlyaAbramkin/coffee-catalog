import java.io.StringReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Connection;
import java.sql.DriverManager;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

import jakarta.json.Json;
import jakarta.json.JsonObject;

public class RoasterVersionTest {
    private static final String ROOT = "http://127.0.0.1:8080/coffee-catalog-jms/";
    private static final URI API = URI.create(ROOT + "api/roasters");
    private static final Duration TIMEOUT = Duration.ofSeconds(20);

    public static void main(String[] args) throws Exception {
        try (var client = HttpClient.newHttpClient();
             var db = DriverManager.getConnection("jdbc:postgresql://postgres:5432/coffee_catalog",
                     "coffee_app", System.getenv("COFFEE_DB_PASSWORD"))) {
            String name = "Version-" + UUID.randomUUID();
            var created = client.send(json(API, "POST", name, "Samara", null), HttpResponse.BodyHandlers.ofString());
            expect(201, created.statusCode(), "create roaster");
            URI item = URI.create(created.headers().firstValue("Location").orElseThrow());
            try {
                checkEdits(client, db, item, name);
            } finally {
                var deletion = HttpRequest.newBuilder(item).timeout(TIMEOUT).DELETE().build();
                expect(204, client.send(deletion, HttpResponse.BodyHandlers.discarding()).statusCode(), "cleanup");
            }
        }
        System.out.println("PASS: concurrent roaster updates, stale form and audit");
    }

    private static void checkEdits(HttpClient client, Connection db, URI item, String name) throws Exception {
        var before = get(client, item);
        long id = before.getJsonNumber("id").longValueExact();
        URI form = URI.create(ROOT + "roasters?action=edit&id=" + id);
        String html = client.send(HttpRequest.newBuilder(form).timeout(TIMEOUT).build(),
                HttpResponse.BodyHandlers.ofString()).body();
        var input = Pattern.compile("name=\"version\"\\s+value=\"(\\d+)\"").matcher(html);
        if (!input.find()) {
            throw new AssertionError("Missing version in roaster form");
        }
        long version = Long.parseLong(input.group(1));
        expect(version, before.getJsonNumber("version").longValueExact(), "form and REST version");
        checkInvalidYears(client, item, name, version);
        expect(before, get(client, item), "invalid year must not change the roaster");
        expect(400, client.send(json(item, "PUT", name, "Moscow", null),
                HttpResponse.BodyHandlers.discarding()).statusCode(), "PUT without version");

        var xml = HttpRequest.newBuilder(item).timeout(TIMEOUT).header("Content-Type", "application/xml")
                .PUT(HttpRequest.BodyPublishers.ofString("""
                        <roaster><version>%d</version><name>%s</name><city>Kazan</city>
                        <country>Russia</country><foundedYear>2020</foundedYear></roaster>
                        """.formatted(version, name))).build();
        // Both transactions must read the old version before either UPDATE can finish.
        db.setAutoCommit(false);
        try (var lock = db.createStatement()) {
            lock.executeQuery("SELECT id FROM roasters WHERE id = " + id + " FOR UPDATE").close();
            var first = client.sendAsync(json(item, "PUT", name, "Perm", version), HttpResponse.BodyHandlers.ofString());
            var second = client.sendAsync(xml, HttpResponse.BodyHandlers.ofString());
            long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
            while (count(db, """
                    SELECT count(*) FROM pg_stat_activity WHERE datname = current_database()
                    AND wait_event_type = 'Lock' AND query ILIKE 'UPDATE roasters%'
                    """) < 2) {
                if (System.nanoTime() >= deadline) {
                    throw new AssertionError("Two UPDATEs did not reach the row lock");
                }
                Thread.sleep(100);
                lock.executeQuery("SELECT pg_stat_clear_snapshot()").close();
            }
            db.commit();
            var statuses = List.of(first.join().statusCode(), second.join().statusCode());
            expect(List.of(200, 409), statuses.stream().sorted().toList(), "concurrent edits");
            var stale = editForm(id, version, name, "Ufa");
            var conflict = client.send(stale, HttpResponse.BodyHandlers.ofString());
            expect(409, conflict.statusCode(), "old form");
            expect(true, conflict.body().contains("Открыть актуальную запись"), "reload link");
            var saved = get(client, item);
            String city = saved.getString("city");
            expect(statuses.get(0) == 200 ? "Perm" : "Kazan", city, "winner");
            long current = saved.getJsonNumber("version").longValueExact();
            expect(409, client.send(json(item, "PUT", name, city, version),
                    HttpResponse.BodyHandlers.discarding()).statusCode(), "stale version even when values match");
            expect(200, client.send(json(item, "PUT", name, " " + city + " ", current),
                    HttpResponse.BodyHandlers.discarding()).statusCode(), "unchanged roaster");
            var repeat = editForm(id, current, name, city);
            expect(302, client.send(repeat, HttpResponse.BodyHandlers.discarding()).statusCode(), "unchanged form");
            expect(current, get(client, item).getJsonNumber("version").longValueExact(), "unchanged roaster version");
        } finally {
            db.rollback();
            db.setAutoCommit(true);
        }
        String updates = "SELECT count(*) FROM catalog_audit WHERE entity_type='Roaster' "
                + "AND operation='UPDATE' AND entity_id=" + id;
        long deadline = System.nanoTime() + TIMEOUT.toNanos();
        while (count(db, updates) == 0 && System.nanoTime() < deadline) {
            Thread.sleep(100);
        }
        Thread.sleep(500);
        expect(1, count(db, updates), "only the actual city change reaches the audit");
    }

    private static void checkInvalidYears(HttpClient client, URI item, String name, long version) throws Exception {
        for (String format : List.of("json", "xml")) {
            for (String year : List.of("2020.5", "4294969316", "abc")) {
                String body = format.equals("json") ? """
                        {"name":"%s","city":"Perm","country":"Russia","version":%d,"foundedYear":%s}
                        """.formatted(name, version, year.equals("abc") ? "\"abc\"" : year)
                        : """
                        <roaster><version>%d</version><name>%s</name><city>Perm</city>
                        <country>Russia</country><foundedYear>%s</foundedYear></roaster>
                        """.formatted(version, name, year);
                for (String method : List.of("POST", "PUT")) {
                    var request = HttpRequest.newBuilder(method.equals("POST") ? API : item).timeout(TIMEOUT)
                            .header("Content-Type", "application/" + format)
                            .method(method, HttpRequest.BodyPublishers.ofString(body)).build();
                    expect(400, client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode(),
                            format + " " + method + " foundedYear=" + year);
                }
            }
        }
    }

    private static HttpRequest editForm(long id, long version, String name, String city) {
        return HttpRequest.newBuilder(URI.create(ROOT + "roasters")).timeout(TIMEOUT)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(
                        "action=save&id=" + id + "&version=" + version + "&name=" + name
                        + "&city=" + city + "&country=Russia&foundedYear=2020")).build();
    }

    private static int count(Connection db, String sql) throws Exception {
        try (var query = db.createStatement(); var rows = query.executeQuery(sql)) {
            rows.next();
            return rows.getInt(1);
        }
    }

    private static JsonObject get(HttpClient client, URI item) throws Exception {
        var request = HttpRequest.newBuilder(item).timeout(TIMEOUT).header("Accept", "application/json").build();
        var response = client.send(request, HttpResponse.BodyHandlers.ofString());
        expect(200, response.statusCode(), "read roaster");
        try (var reader = Json.createReader(new StringReader(response.body()))) {
            return reader.readObject();
        }
    }

    private static HttpRequest json(URI uri, String method, String name, String city, Long version) {
        var body = Json.createObjectBuilder().add("name", name).add("city", city)
                .add("country", "Russia").add("foundedYear", 2020);
        if (version != null) {
            body.add("version", version);
        }
        return HttpRequest.newBuilder(uri).timeout(TIMEOUT).header("Content-Type", "application/json")
                .method(method, HttpRequest.BodyPublishers.ofString(body.build().toString())).build();
    }

    private static void expect(Object expected, Object actual, String step) {
        if (!expected.equals(actual)) {
            throw new AssertionError(step + ": expected " + expected + ", got " + actual);
        }
    }
}
