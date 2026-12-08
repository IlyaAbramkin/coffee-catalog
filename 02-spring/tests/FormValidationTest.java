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
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public class FormValidationTest {
    private static final String ROASTERS = "roasters";
    private static final String SORTS = "coffee-sorts";
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(15);
    private final URI catalog;
    private final HttpClient client = HttpClient.newHttpClient();
    private final List<String> failures = new ArrayList<>();

    private FormValidationTest(String url) {
        catalog = URI.create(url.endsWith("/") ? url : url + "/");
    }

    public static void main(String[] args) throws Exception {
        var test = new FormValidationTest(args.length == 0 ? "http://127.0.0.1:8081/" : args[0]);
        try (test.client) {
            test.verify();
        }
        System.out.println("PASS: field errors preserve valid form values, zero stock and changing roasters work");
    }

    private void verify() throws Exception {
        List<String> roasterIds = Pattern.compile("<option(?=[^>]*\\svalue=\"(\\d+)\")[^>]*>")
                .matcher(get(SORTS + "?action=add")).results().map(match -> match.group(1)).limit(2).toList();
        if (roasterIds.size() != 2) {
            throw new AssertionError("Expected at least two roasters in the test catalog");
        }
        Map<String, String> roaster = Map.of("action", "save", "name", "Form roaster " + UUID.randomUUID(),
                "city", "Samara", "country", "Russia", "foundedYear", "2020");
        Map<String, String> sort = Map.of("action", "save", "name", "Form sort " + UUID.randomUUID(),
                "originRegion", "Brazil", "roastLevel", "MEDIUM", "price", "123.45",
                "stock", "0", "roasterId", roasterIds.getFirst());

        rejects(ROASTERS, roaster, "id", "invalid", "Некорректный идентификатор записи.");
        rejects(ROASTERS, roaster, "foundedYear", "", "Укажите год основания.");
        rejects(SORTS, sort, "id", "invalid", "Некорректный идентификатор записи.");
        rejects(SORTS, sort, "price", "invalid", "Введите цену числом.");
        rejects(SORTS, sort, "price", "123.456", "с точностью до копейки.");
        rejects(SORTS, sort, "roasterId", "invalid", "Выберите обжарщика из списка.");
        rejects(SORTS, sort, "roasterId", "9223372036854775807", "Обжарщик не найден.");
        rejects(SORTS, sort, "stock", "", "Укажите остаток на складе.");
        if (!failures.isEmpty()) {
            throw new AssertionError(String.join(System.lineSeparator(), failures));
        }

        verifySaveAndTransfer(sort, roasterIds.getLast());
    }

    private void rejects(String path, Map<String, String> values, String field, String value, String message)
            throws IOException, InterruptedException {
        Map<String, String> submitted = new LinkedHashMap<>(values);
        submitted.put(field, value);
        var response = post(path, submitted);
        String html = response.body();
        var error = Pattern.compile(
                "(?s)<(?:p|span)\\b(?=[^>]*\\sid=\"" + field + "-error\")[^>]*>(.*?)</(?:p|span)>")
                .matcher(html);
        boolean found = error.find();
        String label = path + " " + field + "=" + value;
        if (response.statusCode() != 400 || !found || !error.group(1).contains(message)) {
            failures.add(label + ": expected HTTP 400 and a specific error at " + field
                    + ", got HTTP " + response.statusCode());
        } else if (field.equals("id") && error.start() > html.indexOf("<form")) {
            failures.add(label + ": the error for the hidden ID should be above the form");
        }

        var retained = input("name").matcher(html);
        if (!retained.find() || !retained.group(1).equals(values.get("name"))) {
            failures.add(label + ": the submitted name was lost");
        }
        if (path.equals(SORTS) && !field.equals("roasterId") && !selected(html, values.get("roasterId"))) {
            failures.add(label + ": the selected roaster was lost");
        }
    }

    private void verifySaveAndTransfer(Map<String, String> values, String newRoasterId) throws Exception {
        expect(302, post(SORTS, values).statusCode(), "create sort with zero stock");
        var link = Pattern.compile("(?s)<td>" + Pattern.quote(values.get("name"))
                + "</td>.*?\\?action=edit&amp;id=(\\d+)").matcher(get(SORTS));
        if (!link.find()) {
            throw new AssertionError("Could not find the new test sort");
        }
        String id = link.group(1);
        try {
            String editPath = SORTS + "?action=edit&id=" + id;
            String form = get(editPath);
            expect(true, selected(form, values.get("roasterId")), "original roaster in the edit form");
            expect("0", field(form, "stock"), "stored stock");
            Map<String, String> edit = new LinkedHashMap<>(values);
            edit.put("id", id);
            edit.put("version", field(form, "version"));
            edit.put("roasterId", newRoasterId);
            Map<String, String> invalidEdit = new LinkedHashMap<>(edit);
            invalidEdit.put("price", "invalid");
            var rejected = post(SORTS, invalidEdit);
            expect(400, rejected.statusCode(), "reject an invalid edit");
            expect(id, field(rejected.body(), "id"), "record ID after a validation error");
            expect(edit.get("version"), field(rejected.body(), "version"), "edit version after a validation error");
            expect(true, selected(rejected.body(), newRoasterId), "submitted roaster after a validation error");
            expect(true, selected(get(editPath), values.get("roasterId")), "invalid edit did not change the stored roaster");
            expect(302, post(SORTS, edit).statusCode(), "save with a different roaster");
            expect(true, selected(get(editPath), newRoasterId), "the new roaster was saved");
        } finally {
            expect(302, post(SORTS, Map.of("action", "delete", "id", id)).statusCode(), "delete test sort");
        }
    }

    private static boolean selected(String html, String id) {
        return Pattern.compile("<option(?=[^>]*\\svalue=\"" + Pattern.quote(id)
                + "\")(?=[^>]*\\sselected(?:=|\\s|>))[^>]*>").matcher(html).find();
    }

    private static String field(String html, String name) {
        var match = input(name).matcher(html);
        if (!match.find()) {
            throw new AssertionError("Could not find the form input " + name);
        }
        return match.group(1);
    }

    private static Pattern input(String name) {
        return Pattern.compile("<input(?=[^>]*\\sname=\"" + Pattern.quote(name) + "\")[^>]*\\svalue=\"([^\"]*)\"");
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

    private static void expect(Object expected, Object actual, String step) {
        if (!expected.equals(actual)) {
            throw new AssertionError(step + ": expected " + expected + ", got " + actual);
        }
    }
}
