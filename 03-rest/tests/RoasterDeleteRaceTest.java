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
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(20);

    public static void main(String[] args) throws Exception {
        URI roasters = URI.create(args[0]).resolve("api/roasters/");
        String jdbcUrl = args[1] + "?connectTimeout=5&socketTimeout=10";
        try (HttpClient client = HttpClient.newHttpClient(); Connection observer = connect(jdbcUrl)) {
            rejectDeleteWhenSortIsAdded(client, observer, roasters, jdbcUrl);
        }
        System.out.println("PASS: concurrent roaster deletion returns 409 and preserves both records");
    }

    private static void rejectDeleteWhenSortIsAdded(HttpClient client, Connection observer,
                                                    URI roastersUrl, String jdbcUrl) throws Exception {
        String fixture = "Roaster delete race " + UUID.randomUUID();
        long roasterId = queryLong(observer, """
                INSERT INTO roasters (name, city, country, founded_year)
                VALUES ('%s', 'Samara', 'Russia', 2020)
                RETURNING id
                """.formatted(fixture));
        long sortId = 0;
        try {
            try (Connection insertion = connect(jdbcUrl)) {
                insertion.setAutoCommit(false);
                long blocker = queryLong(insertion, "SELECT pg_backend_pid()");
                sortId = queryLong(insertion, """
                        INSERT INTO coffee_sorts (name, origin_region, roast_level, price, stock, roaster_id)
                        VALUES ('%s', 'Brazil', 'LIGHT', 10.25, 5, %d)
                        RETURNING id
                        """.formatted(fixture, roasterId));

                HttpRequest request = HttpRequest.newBuilder(roastersUrl.resolve(Long.toString(roasterId)))
                        .timeout(REQUEST_TIMEOUT)
                        .header("Accept", "application/json")
                        .DELETE().build();
                var deletion = client.sendAsync(request,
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

    private static Connection connect(String jdbcUrl) throws SQLException {
        return DriverManager.getConnection(jdbcUrl, System.getenv().getOrDefault("COFFEE_DB_USER", "coffee_app"),
                System.getenv("COFFEE_DB_PASSWORD"));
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
