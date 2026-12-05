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

public class RoasterDeleteRaceTest {
    private static final URI ROASTERS = URI.create("http://127.0.0.1:8080/coffee-catalog/roasters");
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(20);

    public static void main(String[] args) throws Exception {
        try (HttpClient client = HttpClient.newHttpClient(); Connection observer = connect()) {
            rejectDeleteWhenSortIsAdded(client, observer);
        }
        System.out.println("PASS: concurrent roaster deletion returns 409 and preserves both records");
    }

    private static void rejectDeleteWhenSortIsAdded(HttpClient client, Connection observer) throws Exception {
        String fixture = "Roaster delete race " + UUID.randomUUID();
        long roasterId = queryLong(observer, """
                INSERT INTO roasters (name, city, country, founded_year)
                VALUES ('%s', 'Samara', 'Russia', 2020)
                RETURNING id
                """.formatted(fixture));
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

                var deletion = client.sendAsync(HttpRequest.newBuilder(ROASTERS).timeout(REQUEST_TIMEOUT)
                                .header("Content-Type", "application/x-www-form-urlencoded")
                                .POST(HttpRequest.BodyPublishers.ofString("action=delete&id=" + roasterId)).build(),
                        HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                awaitDeleteBlocked(observer, blocker, deletion);
                insertion.commit();

                HttpResponse<String> response = deletion.get(REQUEST_TIMEOUT.toSeconds(), TimeUnit.SECONDS);
                long roasters = queryLong(observer, "SELECT COUNT(*) FROM roasters WHERE id = " + roasterId);
                long sorts = queryLong(observer, "SELECT COUNT(*) FROM coffee_sorts WHERE id = " + sortId
                        + " AND roaster_id = " + roasterId);
                if (response.statusCode() != 409 || roasters != 1 || sorts != 1) {
                    throw new AssertionError("Expected HTTP 409, one roaster and one linked sort, got HTTP "
                            + response.statusCode() + ", roasters=" + roasters + ", sorts=" + sorts);
                }
                if (!response.body().contains("Сначала удалите или перенесите сорта кофе этого обжарщика.")) {
                    throw new AssertionError("The response did not explain how to resolve the conflict");
                }
            }
        } finally {
            try (var cleanup = observer.createStatement()) {
                if (sortId != 0) {
                    cleanup.executeUpdate("DELETE FROM coffee_sorts WHERE id = " + sortId);
                }
                cleanup.executeUpdate("DELETE FROM roasters WHERE id = " + roasterId);
            }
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
