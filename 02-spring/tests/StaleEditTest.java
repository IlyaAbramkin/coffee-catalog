import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public class StaleEditTest {
    private static final String ROASTERS = "roasters";
    private static final String SORTS = "coffee-sorts";
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(15);
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(REQUEST_TIMEOUT).build();
    private final URI catalog;

    private StaleEditTest(String catalogUrl) {
        catalog = URI.create(catalogUrl.endsWith("/") ? catalogUrl : catalogUrl + "/");
    }

    public static void main(String[] args) throws IOException, InterruptedException {
        String catalogUrl = args.length == 0 ? "http://127.0.0.1:8081/" : args[0];
        new StaleEditTest(catalogUrl).verify();
        System.out.println("PASS: stale edits are rejected for roasters and coffee sorts");
    }

    private void verify() throws IOException, InterruptedException {
        List<String> failures = new ArrayList<>();
        Map<String, String> roaster = Map.of("name", "Stale edit roaster " + UUID.randomUUID(),
                "city", "Samara", "country", "Russia", "foundedYear", "2020");
        String roasterId = create(ROASTERS, roaster);
        try {
            verifyStaleEdit(ROASTERS, roasterId, roaster, "city", "Kazan", "foundedYear", "2021", failures);

            Map<String, String> sort = Map.of("name", "Stale edit sort " + UUID.randomUUID(),
                    "originRegion", "Brazil", "roastLevel", "MEDIUM", "price", "123.45",
                    "stock", "10", "roasterId", roasterId);
            String sortId = create(SORTS, sort);
            try {
                verifyStaleEdit(SORTS, sortId, sort, "price", "125.00", "stock", "11", failures);
            } finally {
                delete(SORTS, sortId);
            }
        } finally {
            delete(ROASTERS, roasterId);
        }
        if (!failures.isEmpty()) {
            throw new AssertionError(String.join(System.lineSeparator(), failures));
        }
    }

    private void verifyStaleEdit(String path, String id, Map<String, String> values,
                                 String firstField, String firstValue, String secondField, String secondValue,
                                 List<String> failures) throws IOException, InterruptedException {
        String editPath = path + "?action=edit&id=" + id;
        Map<String, String> firstForm = openEditForm(editPath, id, values);
        Map<String, String> secondForm = openEditForm(editPath, id, values);
        firstForm.put(firstField, firstValue);
        expect(302, post(path, firstForm).statusCode(), path + " first edit");
        expect(firstValue, field(get(editPath), firstField), path + " value after the first edit");

        secondForm.put(secondField, secondValue);
        HttpResponse<String> stale = post(path, secondForm);
        String current = get(editPath);
        if (stale.statusCode() != 409) {
            failures.add(path + " stale edit: expected 409, got " + stale.statusCode()
                    + ". Stored values: " + firstField + "=" + field(current, firstField)
                    + ", " + secondField + "=" + field(current, secondField));
            return;
        }
        expect(firstValue, field(current, firstField), path + " preserved first edit");
        expect(values.get(secondField), field(current, secondField), path + " unchanged second field");
        expect(secondValue, field(stale.body(), secondField), path + " submitted value on the conflict form");
        expect(secondForm.get("version"), field(stale.body(), "version"), path + " original form version");
        expect(true, stale.body().contains("Открыть актуальную запись"), path + " link to reload the record");
        expect(409, post(path, secondForm).statusCode(), path + " repeated stale edit");

        Map<String, String> freshForm = openEditForm(editPath, id, firstForm);
        expect(false, Objects.equals(firstForm.get("version"), freshForm.get("version")), path + " advanced version");
        freshForm.put(secondField, secondValue);
        Map<String, String> incomplete = new LinkedHashMap<>(freshForm);
        incomplete.remove("version");
        expect(400, post(path, incomplete).statusCode(), path + " edit without a version");
        expect(302, post(path, freshForm).statusCode(), path + " update from a reloaded form");
        current = get(editPath);
        expect(firstValue, field(current, firstField), path + " preserved value after retry");
        expect(secondValue, field(current, secondField), path + " saved value after retry");
    }

    private String create(String path, Map<String, String> values) throws IOException, InterruptedException {
        Map<String, String> form = new LinkedHashMap<>(values);
        form.put("action", "save");
        expect(302, post(path, form).statusCode(), path + " create test record");
        var link = Pattern.compile("(?s)<td>" + Pattern.quote(values.get("name"))
                + "</td>.*?\\?action=edit&amp;id=(\\d+)").matcher(get(path));
        if (!link.find()) {
            throw new AssertionError(path + " could not find the new test record");
        }
        return link.group(1);
    }

    private void delete(String path, String id) throws IOException, InterruptedException {
        expect(302, post(path, Map.of("action", "delete", "id", id)).statusCode(), path + " delete test record");
    }

    private Map<String, String> openEditForm(String path, String id, Map<String, String> values)
            throws IOException, InterruptedException {
        Map<String, String> form = new LinkedHashMap<>(values);
        form.put("id", id);
        form.put("action", "save");
        var version = input("version").matcher(get(path));
        if (version.find()) {
            form.put("version", version.group(1));
        }
        return form;
    }

    private String get(String path) throws IOException, InterruptedException {
        var response = client.send(HttpRequest.newBuilder(catalog.resolve(path)).timeout(REQUEST_TIMEOUT).GET().build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        expect(200, response.statusCode(), "GET " + path);
        return response.body();
    }

    private HttpResponse<String> post(String path, Map<String, String> form) throws IOException, InterruptedException {
        String body = form.entrySet().stream()
                .map(entry -> entry.getKey() + "=" + URLEncoder.encode(entry.getValue(), StandardCharsets.UTF_8))
                .collect(Collectors.joining("&"));
        return client.send(HttpRequest.newBuilder(catalog.resolve(path)).timeout(REQUEST_TIMEOUT)
                        .header("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
                        .POST(HttpRequest.BodyPublishers.ofString(body)).build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private static String field(String html, String name) {
        var match = input(name).matcher(html);
        if (!match.find()) {
            throw new AssertionError("Could not find input " + name + " in the response form");
        }
        return match.group(1);
    }

    private static Pattern input(String name) {
        return Pattern.compile("<input(?=[^>]*\\sname=\"" + Pattern.quote(name) + "\")[^>]*\\svalue=\"([^\"]*)\"");
    }

    private static void expect(Object expected, Object actual, String step) {
        if (!Objects.equals(expected, actual)) {
            throw new AssertionError(step + ": expected " + expected + ", got " + actual);
        }
    }
}
