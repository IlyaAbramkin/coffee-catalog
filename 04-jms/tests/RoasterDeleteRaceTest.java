import java.io.StringReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import jakarta.jms.JMSConsumer;
import jakarta.json.Json;

public class RoasterDeleteRaceTest {
    private static final String ROOT = "http://127.0.0.1:8080/coffee-catalog-jms/";
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(20);

    public static void main(String[] args) throws Exception {
        try (var client = HttpClient.newHttpClient();
             var observer = connect();
             var context = new com.sun.messaging.ConnectionFactory().createContext();
             var events = context.createConsumer(context.createTopic("CoffeeCatalogChanges"))) {
            checkDelete(client, observer, events, true);
            checkDelete(client, observer, events, false);
        }
    }

    private static void checkDelete(HttpClient client, Connection observer, JMSConsumer events, boolean rest)
            throws Exception {
        String fixture = "Roaster delete race " + UUID.randomUUID();
        long roasterId = queryLong(observer, """
                INSERT INTO roasters (name, city, country, founded_year)
                VALUES ('%s', 'Samara', 'Russia', 2020)
                RETURNING id
                """.formatted(fixture));
        var deletionRequest = rest
                ? HttpRequest.newBuilder(URI.create(ROOT + "api/roasters/" + roasterId))
                        .timeout(REQUEST_TIMEOUT).DELETE().build()
                : HttpRequest.newBuilder(URI.create(ROOT + "roasters")).timeout(REQUEST_TIMEOUT)
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString("action=delete&id=" + roasterId)).build();
        var body = HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8);
        long sortId = 0;
        try {
            try (Connection insertion = connect()) {
                insertion.setAutoCommit(false);
                long blocker = queryLong(insertion, "SELECT pg_backend_pid()");
                sortId = queryLong(insertion, """
                        INSERT INTO coffee_sorts (name, origin_region, roast_level, price, stock, roaster_id)
                        VALUES ('%s', 'Brazil', 'LIGHT', 10.25, 5, %d)
                        RETURNING id
                        """.formatted(fixture, roasterId));

                var deletion = client.sendAsync(deletionRequest, body);
                awaitDeleteBlocked(observer, blocker, deletion);
                insertion.commit();
                var response = deletion.get(REQUEST_TIMEOUT.toSeconds(), TimeUnit.SECONDS);
                expect(1, queryLong(observer, "SELECT COUNT(*) FROM roasters WHERE id = " + roasterId), "roaster");
                expect(1, queryLong(observer, "SELECT COUNT(*) FROM coffee_sorts WHERE id = " + sortId
                        + " AND roaster_id = " + roasterId), "linked sort");
                expect(0, deleteEvents(events, roasterId, 1000), "JMS after rollback");
                expect(0, auditCount(observer, roasterId), "audit after rollback");
                expectConflict(response, "concurrent insert");
            }

            expectConflict(client.send(deletionRequest, body), "existing sort");
            try (var unlink = observer.createStatement()) {
                unlink.executeUpdate("DELETE FROM coffee_sorts WHERE id = " + sortId);
            }
            expect(rest ? 204 : 302, client.send(deletionRequest, body).statusCode(), "successful delete");
            expect(0, queryLong(observer, "SELECT COUNT(*) FROM roasters WHERE id = " + roasterId), "deleted roaster");
            expect(1, deleteEvents(events, roasterId, 5000), "JMS after successful delete");
            long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
            while (auditCount(observer, roasterId) == 0 && System.nanoTime() < deadline) {
                Thread.sleep(100);
            }
            expect(1, auditCount(observer, roasterId), "audit after successful delete");
            if (rest) {
                expect(404, client.send(deletionRequest, body).statusCode(), "missing roaster");
            }
            System.out.println("PASS: " + (rest ? "REST" : "form") + " conflict, rollback and successful DELETE");
        } finally {
            try (var cleanup = observer.createStatement()) {
                if (sortId != 0) {
                    cleanup.executeUpdate("DELETE FROM coffee_sorts WHERE id = " + sortId);
                }
                cleanup.executeUpdate("DELETE FROM roasters WHERE id = " + roasterId);
            }
        }
    }

    private static void expectConflict(HttpResponse<String> response, String step) {
        expect(409, response.statusCode(), step);
        if (!response.body().contains("Сначала удалите или перенесите сорта кофе этого обжарщика.")) {
            throw new AssertionError(step + " did not explain how to resolve the conflict");
        }
    }

    private static long auditCount(Connection db, long id) throws SQLException {
        return queryLong(db, "SELECT COUNT(*) FROM catalog_audit WHERE operation = 'DELETE' "
                + "AND entity_type = 'Roaster' AND entity_id = " + id);
    }

    private static int deleteEvents(JMSConsumer events, long id, long waitMillis) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(waitMillis);
        int count = 0;
        while (System.nanoTime() < deadline) {
            var message = events.receive(100);
            if (message == null || !"CatalogChange".equals(message.getJMSType())) {
                continue;
            }
            try (var reader = Json.createReader(new StringReader(message.getBody(String.class)))) {
                var event = reader.readObject();
                if ("Roaster".equals(event.getString("entityType")) && "DELETE".equals(event.getString("operation"))
                        && event.getJsonNumber("entityId").longValueExact() == id) {
                    count++;
                }
            }
        }
        return count;
    }

    private static void expect(long expected, long actual, String step) {
        if (expected != actual) {
            throw new AssertionError(step + ": expected " + expected + ", got " + actual);
        }
    }

    private static void awaitDeleteBlocked(Connection observer, long blocker,
                                           CompletableFuture<HttpResponse<String>> deletion) throws Exception {
        long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
        String blockedDelete = """
                SELECT COUNT(*) FROM pg_stat_activity
                WHERE datname = current_database() AND wait_event_type = 'Lock'
                  AND query ILIKE 'DELETE FROM roasters%%'
                  AND %d = ANY (pg_blocking_pids(pid))
                """.formatted(blocker);
        while (System.nanoTime() < deadline) {
            if (queryLong(observer, blockedDelete) > 0) {
                return;
            }
            if (deletion.isDone()) {
                throw new AssertionError("Deletion returned HTTP " + deletion.get().statusCode()
                        + " before waiting on the test insertion");
            }
            Thread.sleep(100);
        }
        throw new AssertionError("PostgreSQL did not report the DELETE waiting for the insertion");
    }

    private static Connection connect() throws SQLException {
        return DriverManager.getConnection("jdbc:postgresql://postgres:5432/coffee_catalog?connectTimeout=5&socketTimeout=10",
                "coffee_app", System.getenv("COFFEE_DB_PASSWORD"));
    }

    private static long queryLong(Connection connection, String sql) throws SQLException {
        try (var query = connection.createStatement(); var rows = query.executeQuery(sql)) {
            if (!rows.next()) {
                throw new AssertionError("Expected one result row");
            }
            return rows.getLong(1);
        }
    }
}
