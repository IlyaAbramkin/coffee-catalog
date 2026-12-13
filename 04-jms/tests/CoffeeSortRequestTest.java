import java.io.StringReader;
import java.math.BigInteger;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import javax.xml.xpath.XPathFactory;

import jakarta.json.Json;
import jakarta.json.JsonObject;
import org.xml.sax.InputSource;

public class CoffeeSortRequestTest {
    private static final URI SORTS = URI.create("http://127.0.0.1:8080/coffee-catalog-jms/api/coffee-sorts");
    private static final URI MAIL = URI.create("http://mailpit:8025/api/v1/messages?limit=100");
    private static final Duration TIMEOUT = Duration.ofSeconds(15);
    private final HttpClient client;
    private final Connection db;
    private final long roasterId;

    CoffeeSortRequestTest(HttpClient client, Connection db) throws SQLException {
        this.client = client;
        this.db = db;
        try (var query = db.createStatement();
             var rows = query.executeQuery("SELECT id FROM roasters ORDER BY id LIMIT 1")) {
            if (!rows.next()) {
                throw new AssertionError("Для теста нужен хотя бы один обжарщик");
            }
            roasterId = rows.getLong(1);
        }
    }

    public static void main(String[] args) throws Exception {
        try (var client = HttpClient.newHttpClient();
             var db = DriverManager.getConnection("jdbc:postgresql://postgres:5432/coffee_catalog",
                     "coffee_app", System.getenv("COFFEE_DB_PASSWORD"))) {
            var test = new CoffeeSortRequestTest(client, db);
            for (String format : List.of("json", "xml")) {
                test.checkRequests(format);
                System.out.println("PASS: " + format + " POST/PUT, PostgreSQL, audit and Mailpit");
            }
        }
    }

    private void checkRequests(String format) throws Exception {
        String name = "Stock-" + UUID.randomUUID();
        String zeroName = name + "-zero";
        try {
            var created = send(format, "POST", SORTS, name, 10, "8", null);
            expect(201, created.statusCode(), "create sort");
            URI item = URI.create(created.headers().firstValue("Location").orElseThrow());
            long original = version(format, created.body());
            expectEffects(name, List.of("INSERT:8"), 0);

            List<String> missingStocks = format.equals("json")
                    ? List.of("", "null", "\"\"", "\" \"")
                    : List.of("", "<stock/>", "<stock> </stock>",
                            "<stock xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\" xsi:nil=\"true\"/>");
            List<String> invalidStocks = new ArrayList<>(missingStocks);
            invalidStocks.addAll(List.of("0.9", "4294967296", "-1"));
            for (String stock : invalidStocks) {
                var update = send(format, "PUT", item, name, 15, stock, original);
                var create = send(format, "POST", SORTS, name, 15, stock, null);
                String scenario = format + " stock=" + (stock.isEmpty() ? "missing" : stock);
                expect(List.of(400, 400), List.of(update.statusCode(), create.statusCode()), scenario + " PUT/POST");
                if (missingStocks.contains(stock)) {
                    expect("Укажите остаток на складе.", update.body(), scenario + " PUT error");
                    expect("Укажите остаток на складе.", create.body(), scenario + " POST error");
                }
                expect(List.of("10.00:8"), stored(name), scenario + " must preserve price, stock and row count");
            }
            String overflow = BigInteger.ONE.shiftLeft(64).add(BigInteger.valueOf(roasterId)).toString();
            for (String id : List.of(roasterId + ".9", overflow, "0", "-1", format.equals("json") ? "\"abc\"" : "abc")) {
                var update = send(format, "PUT", item, name, 15, "0", original, id);
                var create = send(format, "POST", SORTS, name, 15, "0", null, id);
                expect(List.of(400, 400), List.of(update.statusCode(), create.statusCode()),
                        format + " roaster.id=" + id + " PUT/POST");
            }
            expect(List.of("10.00:8"), stored(name), "invalid roaster ID must preserve the sort");
            expectEffects(name, List.of("INSERT:8"), 0);

            expect(201, send(format, "POST", SORTS, zeroName, 10, "0", null).statusCode(), "create with zero");
            expect(List.of("10.00:0"), stored(zeroName), "initial zero");
            expectEffects(zeroName, List.of("INSERT:0"), 0);

            var priceChange = send(format, "PUT", item, name, 12, "8", original);
            expect(200, priceChange.statusCode(), "change price");
            long current = version(format, priceChange.body());
            if (current <= original) {
                throw new AssertionError("PUT did not return an incremented version");
            }
            expect(409, send(format, "PUT", item, name, 12, "8", original).statusCode(),
                    "stale version even when values match");
            expect(409, send(format, "PUT", item, name, 10, "0", original).statusCode(), "stale update");
            expect(400, send(format, "PUT", item, name, 10, "0", null).statusCode(), "missing version");
            expect(List.of("12.00:8"), stored(name), "rejected requests must not overwrite data");
            expectEffects(name, List.of("INSERT:8", "UPDATE:8"), 0);

            // PostgreSQL returns 12.00. The same price sent as 12 must not trigger an update.
            var unchanged = send(format, "PUT", item, "  " + name + " ", 12, "8", current);
            expect(200, unchanged.statusCode(), "unchanged sort");
            expect(current, version(format, unchanged.body()), "unchanged sort version");
            expectEffects(name, List.of("INSERT:8", "UPDATE:8"), 0);

            var empty = send(format, "PUT", item, name, 15, "0", current);
            expect(200, empty.statusCode(), "update 8 -> 0");
            expect(List.of("15.00:0"), stored(name), "explicit zero");
            expectEffects(name, List.of("INSERT:8", "UPDATE:8", "UPDATE:0"), 1);
            long emptyVersion = version(format, empty.body());
            var repeat = send(format, "PUT", item, name, 15, "0", emptyVersion);
            expect(200, repeat.statusCode(), "repeat low stock");
            expect(emptyVersion, version(format, repeat.body()), "low stock version");
            expectEffects(name, List.of("INSERT:8", "UPDATE:8", "UPDATE:0"), 1);
            var restock = send(format, "PUT", item, name, 15, "8", emptyVersion);
            expect(200, restock.statusCode(), "restock");
            expectEffects(name, List.of("INSERT:8", "UPDATE:8", "UPDATE:0", "UPDATE:8"), 1);
            var decrease = send(format, "PUT", item, name, 15, "6", version(format, restock.body()));
            expect(200, decrease.statusCode(), "update 8 -> 6");
            expectEffects(name, List.of("INSERT:8", "UPDATE:8", "UPDATE:0", "UPDATE:8", "UPDATE:6"), 1);
            expect(404, send(format, "PUT", URI.create(SORTS + "/-1"), name, 15, "", null).statusCode(), "missing sort");
        } finally {
            for (String fixture : List.of(name, zeroName)) {
                for (String id : query("SELECT id FROM coffee_sorts WHERE name = ?", fixture)) {
                    var delete = HttpRequest.newBuilder(URI.create(SORTS + "/" + id)).timeout(TIMEOUT).DELETE().build();
                    expect(204, client.send(delete, HttpResponse.BodyHandlers.discarding()).statusCode(), "cleanup");
                }
            }
        }
    }

    private long version(String format, String body) throws Exception {
        if (format.equals("xml")) {
            String value = XPathFactory.newInstance().newXPath().evaluate("/coffeeSort/version",
                    new InputSource(new StringReader(body)));
            return Long.parseLong(value);
        }
        try (var reader = Json.createReader(new StringReader(body))) {
            var data = reader.readObject();
            if (!data.containsKey("version")) {
                throw new AssertionError("Missing version in coffee sort response");
            }
            return data.getJsonNumber("version").longValueExact();
        }
    }

    private HttpResponse<String> send(String format, String method, URI url, String name, int price, String stock,
                                      Long version)
            throws Exception {
        return send(format, method, url, name, price, stock, version, Long.toString(roasterId));
    }

    private HttpResponse<String> send(String format, String method, URI url, String name, int price, String stock,
                                      Long version, String ownerId) throws Exception {
        String body = format.equals("json") ? """
                {%s "name":"%s","originRegion":"Brazil","roastLevel":"LIGHT","price":%d,
                 %s "roaster":{"id":%s}}
                """.formatted(version == null ? "" : "\"version\":" + version + ",", name, price,
                        stock.isEmpty() ? "" : "\"stock\":" + stock + ",", ownerId)
                : """
                <coffeeSort>%s<name>%s</name><originRegion>Brazil</originRegion><roastLevel>LIGHT</roastLevel>
                <price>%d</price>%s<roaster><id>%s</id></roaster></coffeeSort>
                """.formatted(version == null ? "" : "<version>" + version + "</version>", name, price,
                        stock.isEmpty() || stock.startsWith("<")
                        ? stock : "<stock>" + stock + "</stock>", ownerId);
        var request = HttpRequest.newBuilder(url).timeout(TIMEOUT)
                .header("Content-Type", "application/" + format).header("Accept", "application/" + format)
                .method(method, HttpRequest.BodyPublishers.ofString(body)).build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private List<String> stored(String name) throws SQLException {
        return query("SELECT price || ':' || stock FROM coffee_sorts WHERE name = ?", name);
    }

    private List<String> query(String sql, String name) throws SQLException {
        try (var statement = db.prepareStatement(sql)) {
            statement.setString(1, name);
            try (var rows = statement.executeQuery()) {
                List<String> result = new ArrayList<>();
                while (rows.next()) {
                    result.add(rows.getString(1));
                }
                return result;
            }
        }
    }

    private long mailCount(String name) throws Exception {
        var request = HttpRequest.newBuilder(MAIL).timeout(TIMEOUT).build();
        var response = client.send(request, HttpResponse.BodyHandlers.ofString());
        expect(200, response.statusCode(), "Mailpit");
        try (var reader = Json.createReader(new StringReader(response.body()))) {
            return reader.readObject().getJsonArray("messages").getValuesAs(JsonObject.class).stream()
                    .filter(mail -> mail.getString("Snippet").contains("«" + name + "»")).count();
        }
    }

    private void expectEffects(String name, List<String> expected, long letters) throws Exception {
        long deadline = System.nanoTime() + TIMEOUT.toNanos();
        long stableSince = 0;
        do {
            var audit = query("""
                    SELECT operation || ':' || (details->>'stock') FROM catalog_audit
                    WHERE entity_type = 'CoffeeSort' AND details->>'name' = ? ORDER BY id
                    """, name);
            long mail = mailCount(name);
            if (audit.equals(expected) && mail == letters) {
                if (stableSince == 0) {
                    stableSince = System.nanoTime();
                } else if (System.nanoTime() - stableSince >= Duration.ofMillis(500).toNanos()) {
                    return;
                }
            } else {
                stableSince = 0;
            }
            if (System.nanoTime() >= deadline || audit.size() > expected.size() || mail > letters) {
                throw new AssertionError("Expected " + expected + ", mail=" + letters + ", got " + audit + ", mail=" + mail);
            }
            Thread.sleep(100);
        } while (true);
    }

    private static void expect(Object expected, Object actual, String step) {
        if (!Objects.equals(expected, actual)) {
            throw new AssertionError(step + ": expected " + expected + ", got " + actual);
        }
    }
}
