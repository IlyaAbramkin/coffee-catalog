import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public class StaleEditTest {
    private static final String SORTS = "coffee-sorts";
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(15);
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(REQUEST_TIMEOUT).build();
    private final URI catalog;

    public StaleEditTest(String catalogUrl) {
        catalog = URI.create(catalogUrl.endsWith("/") ? catalogUrl : catalogUrl + "/");
    }

    public static void main(String[] args) throws IOException, InterruptedException {
        String catalogUrl = args.length == 0 ? "http://localhost:8080/coffee-catalog/" : args[0];
        new StaleEditTest(catalogUrl).staleFormCannotOverwritePrice();
        System.out.println("PASS: stale edit returns 409 and preserves the saved price");
    }

    private void staleFormCannotOverwritePrice() throws IOException, InterruptedException {
        String roasterId = capture(get(SORTS + "?action=add"), "<option\\s+value=\"(\\d+)\"");
        String name = "Stale edit test " + UUID.randomUUID();
        Map<String, String> initial = Map.of(
                "action", "save", "name", name, "originRegion", "Brazil",
                "roastLevel", "MEDIUM", "price", "10.25", "stock", "5", "roasterId", roasterId);
        expect(302, post(initial).statusCode(), "create the test coffee sort");

        String id = capture(get(SORTS), "(?s)<td>" + Pattern.quote(name)
                + "</td>.*?\\?action=edit&amp;id=(\\d+)");
        try {
            String editUrl = SORTS + "?action=edit&id=" + id;
            Map<String, String> firstForm = openEditForm(editUrl, id, initial);
            Map<String, String> secondForm = openEditForm(editUrl, id, initial);

            firstForm.put("price", "11.50");
            expect(302, post(firstForm).statusCode(), "save the new price from the first form");
            expect("11.50", field(get(editUrl), "price"), "price after the first save");

            secondForm.put("stock", "6");
            HttpResponse<String> staleSave = post(secondForm);
            String currentForm = get(editUrl);
            String currentPrice = field(currentForm, "price");
            String currentStock = field(currentForm, "stock");
            expect(409, staleSave.statusCode(),
                    "save from the stale form (database has price " + currentPrice + ", stock " + currentStock + ")");
            expect("11.50", currentPrice, "price after the rejected save");
            expect("5", currentStock, "stock after the rejected save");
            expect("6", field(staleSave.body(), "stock"), "stock shown in the conflict form");
            expect(secondForm.get("version"), field(staleSave.body(), "version"), "version shown in the conflict form");
        } finally {
            expect(302, post(Map.of("action", "delete", "id", id)).statusCode(), "delete the test coffee sort");
        }
    }

    private Map<String, String> openEditForm(String path, String id, Map<String, String> initial)
            throws IOException, InterruptedException {
        String html = get(path);
        Map<String, String> form = new LinkedHashMap<>(initial);
        form.put("id", id);
        form.put("price", field(html, "price"));
        form.put("stock", field(html, "stock"));
        // The baseline page has no version field. Submit only the fields it actually renders.
        var version = Pattern.compile(inputPattern("version")).matcher(html);
        if (version.find()) {
            form.put("version", version.group(1));
        }
        return form;
    }

    private String get(String path) throws IOException, InterruptedException {
        HttpResponse<String> response = client.send(
                HttpRequest.newBuilder(catalog.resolve(path)).timeout(REQUEST_TIMEOUT).GET().build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        expect(200, response.statusCode(), "GET " + path);
        return response.body();
    }

    private HttpResponse<String> post(Map<String, String> form) throws IOException, InterruptedException {
        String body = form.entrySet().stream()
                .map(entry -> entry.getKey() + "=" + URLEncoder.encode(entry.getValue(), StandardCharsets.UTF_8))
                .collect(Collectors.joining("&"));
        return client.send(HttpRequest.newBuilder(catalog.resolve(SORTS)).timeout(REQUEST_TIMEOUT)
                        .header("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
                        .POST(HttpRequest.BodyPublishers.ofString(body)).build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private static String field(String html, String name) {
        return capture(html, inputPattern(name));
    }

    private static String inputPattern(String name) {
        return "<input\\s[^>]*\\bname=\"" + Pattern.quote(name) + "\"[^>]*\\bvalue=\"([^\"]*)\"";
    }

    private static String capture(String html, String regex) {
        var match = Pattern.compile(regex).matcher(html);
        if (!match.find()) {
            throw new AssertionError("Could not match " + regex + " in the catalog page");
        }
        return match.group(1);
    }

    private static void expect(Object expected, Object actual, String step) {
        if (!Objects.equals(expected, actual)) {
            throw new AssertionError(step + ": expected " + expected + ", got " + actual);
        }
    }
}
