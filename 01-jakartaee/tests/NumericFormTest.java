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

public class NumericFormTest {
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(15);
    private final HttpClient client;
    private final URI catalog;

    private NumericFormTest(HttpClient client, URI catalog) {
        this.client = client;
        this.catalog = catalog;
    }

    public static void main(String[] args) throws IOException, InterruptedException {
        String catalogUrl = args.length == 0 ? "http://localhost:8080/coffee-catalog/" : args[0];
        URI catalog = URI.create(catalogUrl.endsWith("/") ? catalogUrl : catalogUrl + "/");
        try (HttpClient client = HttpClient.newHttpClient()) {
            new NumericFormTest(client, catalog).parseWholeNumbersAndRejectInvalidInput();
        }
        System.out.println("PASS: exponent-form integers are saved and invalid numbers get field errors");
    }

    private void parseWholeNumbersAndRejectInvalidInput() throws IOException, InterruptedException {
        String name = "Numeric form test " + UUID.randomUUID();
        var roaster = Map.of("action", "save", "name", name,
                "city", "Samara", "country", "Russia", "foundedYear", "2.02e3");
        String roasterId = create("roasters", roaster, "save year 2.02e3");
        try {
            var sort = Map.of("action", "save", "name", name, "originRegion", "Brazil",
                    "roastLevel", "MEDIUM", "price", "10.25", "stock", "1e1", "roasterId", roasterId);
            String sortId = create("coffee-sorts", sort, "save stock 1e1");
            try {
                expectField("2020", get(editPath("roasters", roasterId)), "foundedYear");
                expectField("10", get(editPath("coffee-sorts", sortId)), "stock");
                rejectEdit("roasters", roasterId, roaster, "foundedYear", "2020.5",
                        "id=\"foundedYear-error\"");
                rejectEdit("coffee-sorts", sortId, sort, "stock", "1e-1", "id=\"stock-error\"");
                rejectEdit("coffee-sorts", sortId, sort, "stock", "2147483648", "id=\"stock-error\"");
                rejectEdit("roasters", roasterId, roaster, "foundedYear", "1e4",
                        "Укажите год основания от 1 до 9999.");
                rejectEdit("coffee-sorts", sortId, sort, "stock", "-1e0",
                        "Остаток на складе должен быть неотрицательным.");
                expectField("2020", get(editPath("roasters", roasterId)), "foundedYear");
                expectField("10", get(editPath("coffee-sorts", sortId)), "stock");
            } finally {
                delete("coffee-sorts", sortId);
            }
        } finally {
            delete("roasters", roasterId);
        }
    }

    private String create(String path, Map<String, String> fields, String step)
            throws IOException, InterruptedException {
        expect(302, post(path, fields).statusCode(), step);
        return capture(get(path), "(?s)<td>" + Pattern.quote(fields.get("name"))
                + "</td>.*?\\?action=edit&amp;id=(\\d+)");
    }

    private void delete(String path, String id) throws IOException, InterruptedException {
        expect(302, post(path, Map.of("action", "delete", "id", id)).statusCode(), "delete test record from " + path);
    }

    private void rejectEdit(String path, String id, Map<String, String> source,
                            String field, String invalid, String expectedMessage)
            throws IOException, InterruptedException {
        var fields = new LinkedHashMap<>(source);
        fields.put("id", id);
        fields.put("version", field(get(editPath(path, id)), "version"));
        fields.put(field, invalid);

        var response = post(path, fields);
        expect(400, response.statusCode(), "reject " + field + "=" + invalid);
        if (!response.body().contains(expectedMessage)) {
            throw new AssertionError("Missing validation feedback for " + field + "=" + invalid);
        }
        expectField(invalid, response.body(), field);
    }

    private static String editPath(String path, String id) {
        return path + "?action=edit&id=" + id;
    }

    private String get(String path) throws IOException, InterruptedException {
        var response = client.send(HttpRequest.newBuilder(catalog.resolve(path)).timeout(REQUEST_TIMEOUT).GET().build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        expect(200, response.statusCode(), "GET " + path);
        return response.body();
    }

    private HttpResponse<String> post(String path, Map<String, String> fields)
            throws IOException, InterruptedException {
        String body = fields.entrySet().stream()
                .map(entry -> entry.getKey() + "=" + URLEncoder.encode(entry.getValue(), StandardCharsets.UTF_8))
                .collect(Collectors.joining("&"));
        return client.send(HttpRequest.newBuilder(catalog.resolve(path)).timeout(REQUEST_TIMEOUT)
                        .header("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
                        .POST(HttpRequest.BodyPublishers.ofString(body)).build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private static void expectField(String expected, String html, String name) {
        expect(expected, field(html, name), "value of " + name);
    }

    private static String field(String html, String name) {
        return capture(html, "<input\\s[^>]*\\bname=\"" + Pattern.quote(name) + "\"[^>]*\\bvalue=\"([^\"]*)\"");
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
