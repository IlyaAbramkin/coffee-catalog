import jakarta.json.Json;
import jakarta.json.JsonObject;
import jakarta.json.JsonObjectBuilder;

import java.io.StringReader;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;

import javax.xml.XMLConstants;
import javax.xml.transform.Templates;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.stream.StreamResult;
import javax.xml.transform.stream.StreamSource;

public class RestApiTest {
    private static final String JSON = "application/json";
    private static final String XML = "application/xml";
    private static final String FORM = "application/x-www-form-urlencoded";
    private static final String ROASTERS = "api/roasters";
    private static final String SORTS = "api/coffee-sorts";

    private final HttpClient client;
    private final URI root;

    private RestApiTest(HttpClient client, URI root) {
        this.client = client;
        this.root = root;
    }

    public static void main(String[] args) throws Exception {
        String catalogUrl = args.length == 0 ? "http://127.0.0.1:8082/coffee-catalog-rest/" : args[0];
        URI catalog = URI.create(catalogUrl.endsWith("/") ? catalogUrl : catalogUrl + "/");
        try (HttpClient client = HttpClient.newHttpClient()) {
            new RestApiTest(client, catalog).run();
        }
        System.out.println("PASS: REST CRUD, filtering, XML/XSLT, numeric validation and stale edits");
    }

    private void run() throws Exception {
        // Согласуем HTTP/2 с GlassFish на GET до первого запроса с телом.
        check(get(SORTS).getJsonArray("coffeeSorts") != null, "Missing coffeeSorts array");
        String suffix = UUID.randomUUID().toString();
        var roasterResponse = request("POST", ROASTERS, JSON, 201, JSON, """
                {"name":"Roaster %s","city":"Samara","country":"Russia","foundedYear":2.02e3}
                """.formatted(suffix));
        JsonObject roaster = json(roasterResponse);
        long roasterId = id(roaster);
        String roasterPath = ROASTERS + "/" + roasterId;
        try {
            verifyLocation(roasterResponse, roasterPath);
            check(roaster.getInt("foundedYear") == 2020, "Incorrect foundedYear");
            var sortResponse = request("POST", SORTS, JSON, 201, XML, """
                    <coffeeSort>
                      <name>Coffee %s</name><originRegion>Brazil</originRegion>
                      <roastLevel>MEDIUM</roastLevel><price>10.25</price><stock>0</stock>
                      <roaster><id>%d</id></roaster>
                    </coffeeSort>
                    """.formatted(suffix, roasterId));
            JsonObject sort = json(sortResponse);
            String sortPath = SORTS + "/" + id(sort);
            try {
                verifyLocation(sortResponse, sortPath);
                check(sort.getInt("stock") == 0 && id(sort.getJsonObject("roaster")) == roasterId,
                        "Incorrect stock or roaster after XML POST");
                request("DELETE", roasterPath, JSON, 409);
                verifyListsAndLinks(roaster, sort);
                rejectInvalidNumbers(roasterPath, roaster, sortPath, sort);
                verifyRoasterEdit(roasterPath, roaster);
                verifySortEdit(sortPath, sort);
            } finally {
                delete(sortPath);
            }
        } finally {
            delete(roasterPath);
        }
    }

    private void verifyListsAndLinks(JsonObject roaster, JsonObject sort) throws Exception {
        String roasterPath = ROASTERS + "/" + id(roaster);
        String sortPath = SORTS + "/" + id(sort);
        String filtered = SORTS + "?roasterId=" + id(roaster);
        check(get(ROASTERS).getJsonArray("roasters").stream()
                .anyMatch(item -> id(item.asJsonObject()) == id(roaster)), "Roaster missing from list");
        var sorts = get(filtered).getJsonArray("coffeeSorts");
        check(sorts.size() == 1 && id(sorts.getJsonObject(0)) == id(sort), "Incorrect roasterId filter");

        String xsl = request("GET", "catalog.xsl", "*/*", 200).body();
        TransformerFactory factory = TransformerFactory.newInstance();
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_STYLESHEET, "");
        Templates templates = factory.newTemplates(new StreamSource(new StringReader(xsl)));
        verifyPage(templates, ROASTERS, roaster.getString("name"), roasterPath);
        verifyPage(templates, roasterPath, roaster.getString("name"), filtered);
        verifyPage(templates, filtered, sort.getString("name"), sortPath);
        verifyPage(templates, sortPath, sort.getString("name"), roasterPath);
    }

    private void verifyPage(Templates templates, String path, String name, String link) throws Exception {
        String xml = request("GET", path, XML, 200).body();
        check(xml.contains("<?xml-stylesheet type=\"text/xsl\" href=\"" + root.resolve("catalog.xsl").getPath()
                + "\"?>"), "Missing stylesheet in " + path);
        StringWriter html = new StringWriter();
        templates.newTransformer().transform(new StreamSource(new StringReader(xml)), new StreamResult(html));
        String page = html.toString();
        check(page.contains(name) && page.contains("href=\"" + root.getPath() + link + "\""),
                "Missing name or link to " + link + " in " + path);
    }

    private void rejectInvalidNumbers(String roasterPath, JsonObject roaster,
                                      String sortPath, JsonObject sort) throws Exception {
        reject(roasterPath, Json.createObjectBuilder(roaster).add("foundedYear", 2020.5));
        reject(roasterPath, Json.createObjectBuilder(roaster).add("foundedYear", 10000));
        reject(roasterPath, Json.createObjectBuilder(roaster).add("foundedYear", "abc"));
        reject(roasterPath, Json.createObjectBuilder(roaster).remove("version"));
        reject(sortPath, Json.createObjectBuilder(sort).add("version", 1.5));
        reject(sortPath, Json.createObjectBuilder(sort).remove("stock"));
        reject(sortPath, Json.createObjectBuilder(sort).add("stock", -1));
        reject(sortPath, Json.createObjectBuilder(sort).add("stock", 1.5));
        reject(sortPath, Json.createObjectBuilder(sort).add("stock", 2147483648L));
        reject(sortPath, Json.createObjectBuilder(sort).add("price", new BigDecimal("10.001")));
        reject(sortPath, Json.createObjectBuilder(sort).add("price", 100000000));
        reject(sortPath, Json.createObjectBuilder(sort).add("roaster",
                Json.createObjectBuilder().add("id", new BigDecimal(id(roaster) + ".5"))));
        check(get(sortPath).getInt("stock") == 0 && get(roasterPath).getInt("foundedYear") == 2020,
                "Invalid update changed stored numbers");
    }

    private void reject(String path, JsonObjectBuilder body) throws Exception {
        request("PUT", path, JSON, 400, JSON, body.build().toString());
    }

    private void verifyRoasterEdit(String path, JsonObject original) throws Exception {
        long version = version(original);
        String xml = """
                <roaster>
                  <version>%d</version><name>%s</name><city>Saratov</city>
                  <country>Russia</country><foundedYear>%s</foundedYear>
                </roaster>
                """;
        String name = original.getString("name");
        request("PUT", path, JSON, 400, XML, xml.formatted(version, name, "2020.5"));
        JsonObject saved = json(request("PUT", path, JSON, 200, XML, xml.formatted(version, name, "2020")));
        check(version(saved) > version, "Roaster version did not increase");
        request("PUT", path, JSON, 409, JSON, original.toString());
        check(get(path).getString("city").equals("Saratov"), "Stale edit overwrote city");
    }

    private void verifySortEdit(String path, JsonObject original) throws Exception {
        long version = version(original);
        String hiddenVersion = "name=\"version\" value=\"" + version + "\"";
        String form = request("GET", "coffee-sorts?action=edit&id=" + id(original), "text/html", 200).body();
        check(form.contains(hiddenVersion), "Edit form is missing the current version");

        String update = Json.createObjectBuilder(original).add("stock", 10).build().toString();
        JsonObject saved = json(request("PUT", path, JSON, 200, JSON, update));
        check(version(saved) > version, "Coffee sort version did not increase");
        request("PUT", path, JSON, 409, JSON, original.toString());

        String stale = "action=save&id=" + id(original) + "&version=" + version
                + "&name=Stale&originRegion=Brazil&roastLevel=MEDIUM&price=10.25&stock=2"
                + "&roasterId=" + id(original.getJsonObject("roaster"));
        String conflict = request("POST", "coffee-sorts", "text/html", 409, FORM, stale).body();
        check(conflict.contains(hiddenVersion) && conflict.contains("Открыть актуальную запись"),
                "Conflict form should retain the old version and offer to reload");
        check(get(path).getInt("stock") == 10, "Stale edit overwrote stock");
    }

    private void verifyLocation(HttpResponse<String> response, String path) {
        URI expected = root.resolve(path);
        check(response.headers().firstValue("Location").orElse("").equals(expected.toString()),
                "Expected Location " + expected);
    }

    private void delete(String path) throws Exception {
        request("DELETE", path, JSON, 204);
        request("GET", path, JSON, 404);
        request("DELETE", path, JSON, 404);
    }

    private JsonObject get(String path) throws Exception {
        return json(request("GET", path, JSON, 200));
    }

    private HttpResponse<String> request(String method, String path, String accept, int status) throws Exception {
        return request(method, path, accept, status, null, null);
    }

    private HttpResponse<String> request(String method, String path, String accept, int status,
                                         String type, String body) throws Exception {
        var builder = HttpRequest.newBuilder(root.resolve(path)).timeout(Duration.ofSeconds(30))
                .header("Accept", accept);
        if (type != null) {
            builder.header("Content-Type", type);
        }
        builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(body));
        var response = client.send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() != status) {
            throw new AssertionError(method + " " + path + " expected HTTP " + status
                    + ", got " + response.statusCode() + ": " + response.body()
                    + (body == null ? "" : "\nRequest: " + body));
        }
        if ((status == 200 || status == 201) && !accept.equals("*/*")) {
            String contentType = response.headers().firstValue("Content-Type").orElse("");
            check(contentType.startsWith(accept), "Expected " + accept + " for " + path + ", got " + contentType);
        }
        return response;
    }

    private static JsonObject json(HttpResponse<String> response) {
        try (var reader = Json.createReader(new StringReader(response.body()))) {
            return reader.readObject();
        }
    }

    private static long id(JsonObject entity) {
        return entity.getJsonNumber("id").longValueExact();
    }

    private static long version(JsonObject entity) {
        return entity.getJsonNumber("version").longValueExact();
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
