import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

public class RoasterDeleteRaceTest {
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(25);
    private static final String LINKED_SORTS_MESSAGE = "Сначала удалите или перенесите сорта кофе этого обжарщика.";

    public static void main(String[] args) throws Exception {
        URI roasters = URI.create(args.length == 0 ? "http://127.0.0.1:8081/roasters" : args[0]);
        try (HttpClient client = HttpClient.newHttpClient()) {
            rejectDeleteWhenSortIsAdded(client, roasters);
        }
        System.out.println("PASS: concurrent and existing links return 409, an unlinked roaster can be deleted");
    }

    private static void rejectDeleteWhenSortIsAdded(HttpClient client, URI roasters) throws Exception {
        String fixture = "Roaster delete race " + UUID.randomUUID();
        long roasterId = queryLong("""
                INSERT INTO roasters (name, city, country, founded_year)
                VALUES ('%s', 'Samara', 'Russia', 2020)
                RETURNING id
                """.formatted(fixture));
        try {
            HttpResponse<String> concurrentDelete = deleteWhileLinkIsPending(client, roasters, fixture, roasterId);
            assertLinkedSortConflict(concurrentDelete, roasterId, "concurrent insert");
            assertLinkedSortConflict(delete(client, roasters, roasterId).get(25, TimeUnit.SECONDS),
                    roasterId, "already linked");

            execute("DELETE FROM coffee_sorts WHERE roaster_id = " + roasterId);
            int status = delete(client, roasters, roasterId).get(25, TimeUnit.SECONDS).statusCode();
            if (status != 302 || queryLong("SELECT COUNT(*) FROM roasters WHERE id = " + roasterId) != 0) {
                throw new AssertionError("Expected HTTP 302 and deletion of the unlinked roaster, got HTTP " + status);
            }
        } finally {
            execute("DELETE FROM coffee_sorts WHERE roaster_id = " + roasterId
                    + "; DELETE FROM roasters WHERE id = " + roasterId);
        }
    }

    private static HttpResponse<String> deleteWhileLinkIsPending(HttpClient client, URI roasters,
                                                                String fixture, long roasterId) throws Exception {
        Process insertion = psql().start();
        try (var commands = insertion.outputWriter(StandardCharsets.UTF_8);
             var rows = insertion.inputReader(StandardCharsets.UTF_8)) {
            commands.write("""
                    SET statement_timeout = '8s';
                    SET idle_in_transaction_session_timeout = '30s';
                    BEGIN;
                    INSERT INTO coffee_sorts (name, origin_region, roast_level, price, stock, roaster_id)
                    VALUES ('%s', 'Brazil', 'LIGHT', 10.25, 5, %d);
                    SELECT pg_backend_pid();
                    """.formatted(fixture, roasterId));
            commands.flush();
            long blocker = parseRow(rows.readLine());

            var deletion = delete(client, roasters, roasterId);
            awaitDeleteBlocked(blocker, deletion);
            commands.write("COMMIT;\n\\q\n");
            commands.flush();
            awaitPsql(insertion);
            return deletion.get(REQUEST_TIMEOUT.toSeconds(), TimeUnit.SECONDS);
        } finally {
            if (insertion.isAlive()) {
                insertion.destroyForcibly();
            }
        }
    }

    private static CompletableFuture<HttpResponse<String>> delete(HttpClient client, URI roasters, long id) {
        return client.sendAsync(HttpRequest.newBuilder(roasters).timeout(REQUEST_TIMEOUT)
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString("action=delete&id=" + id)).build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private static void awaitDeleteBlocked(long blocker, CompletableFuture<HttpResponse<String>> deletion)
            throws Exception {
        long deadline = System.nanoTime() + Duration.ofSeconds(12).toNanos();
        String blockedDelete = """
                SELECT COUNT(*) FROM pg_stat_activity
                WHERE datname = current_database() AND wait_event_type = 'Lock'
                  AND query ILIKE 'DELETE FROM roasters%%'
                  AND %d = ANY (pg_blocking_pids(pid))
                """.formatted(blocker);
        while (System.nanoTime() < deadline) {
            if (queryLong(blockedDelete) > 0) {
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

    private static void assertLinkedSortConflict(HttpResponse<String> response, long roasterId, String step)
            throws Exception {
        long roasters = queryLong("SELECT COUNT(*) FROM roasters WHERE id = " + roasterId);
        long sorts = queryLong("SELECT COUNT(*) FROM coffee_sorts WHERE roaster_id = " + roasterId);
        if (response.statusCode() != 409 || roasters != 1 || sorts != 1) {
            throw new AssertionError(step + ": expected HTTP 409, one roaster and one linked sort, got HTTP "
                    + response.statusCode() + ", roasters=" + roasters + ", sorts=" + sorts);
        }
        if (!response.body().contains(LINKED_SORTS_MESSAGE)) {
            throw new AssertionError(step + ": the response did not explain how to resolve the conflict");
        }
    }

    private static ProcessBuilder psql() {
        return new ProcessBuilder("docker", "compose", "exec", "-T", "postgres", "psql",
                "-X", "-qAt", "-v", "ON_ERROR_STOP=1", "-U", "coffee_app", "-d", "coffee_catalog_spring")
                .redirectError(ProcessBuilder.Redirect.INHERIT);
    }

    private static long queryLong(String sql) throws Exception {
        return parseRow(execute(sql));
    }

    private static String execute(String sql) throws Exception {
        ProcessBuilder command = psql();
        command.command().add("-c");
        command.command().add(sql);
        Process process = command.start();
        try (var output = process.inputReader(StandardCharsets.UTF_8)) {
            awaitPsql(process);
            return output.readLine();
        }
    }

    private static void awaitPsql(Process process) throws InterruptedException {
        if (!process.waitFor(10, TimeUnit.SECONDS)) {
            process.destroyForcibly();
            throw new AssertionError("psql did not exit");
        }
        if (process.exitValue() != 0) {
            throw new AssertionError("psql exited with " + process.exitValue());
        }
    }

    private static long parseRow(String row) {
        if (row == null) {
            throw new AssertionError("Expected one result row from psql");
        }
        return Long.parseLong(row);
    }
}
