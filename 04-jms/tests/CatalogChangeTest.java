import java.io.StringReader;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Duration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;

import jakarta.jms.JMSContext;
import jakarta.jms.JMSProducer;
import jakarta.jms.Topic;
import jakarta.json.Json;
import jakarta.json.JsonObject;
import jakarta.json.JsonObjectBuilder;

public class CatalogChangeTest {
    private static final Duration TIMEOUT = Duration.ofSeconds(15);
    private final long entityId = ThreadLocalRandom.current().nextLong(1_000_000_000L, Long.MAX_VALUE);
    private final String prefix = "JMS-" + entityId + "-";
    private final Map<UUID, String> cases = new HashMap<>();
    private final Set<String> expected = new HashSet<>();
    private final JMSProducer producer;
    private final Topic topic;

    CatalogChangeTest(JMSContext context) {
        producer = context.createProducer().setJMSType("CatalogChange");
        topic = context.createTopic("CoffeeCatalogChanges");
    }

    public static void main(String[] args) throws Exception {
        try (var db = DriverManager.getConnection("jdbc:postgresql://postgres:5432/coffee_catalog",
                     "coffee_app", System.getenv("COFFEE_DB_PASSWORD"));
             var http = HttpClient.newHttpClient();
             var context = new com.sun.messaging.ConnectionFactory().createContext()) {
            var test = new CatalogChangeTest(context);
            test.publish();
            test.verify(db, http);
        }
    }

    private void publish() {
        send("conflicting-stock", "CoffeeSort", "UPDATE", d -> d.add("stock", 30));
        send("insert-stock", "CoffeeSort", "INSERT", d -> d.add("stock", 0));
        send("delete-stock", "CoffeeSort", "DELETE", d -> d.add("stock", 5));
        send("missing-stock", "CoffeeSort", "UPDATE", d -> d.remove("stock"));
        send("text-stock", "CoffeeSort", "UPDATE", d -> d.add("stock", "4"));
        send("fraction-stock", "CoffeeSort", "UPDATE", d -> d.add("stock", 4.5));
        send("wrong-name", "CoffeeSort", "UPDATE", d -> d.add("name", "Other"));
        send("missing-region", "CoffeeSort", "UPDATE", d -> d.remove("originRegion"));
        send("blank-region", "CoffeeSort", "UPDATE", d -> d.add("originRegion", " "));
        send("bad-roast", "CoffeeSort", "UPDATE", d -> d.add("roastLevel", "RAW"));
        send("null-price", "CoffeeSort", "UPDATE", d -> d.addNull("price"));
        send("negative-price", "CoffeeSort", "UPDATE", d -> d.add("price", -1));
        send("large-price", "CoffeeSort", "UPDATE", d -> d.add("price", 100_000_000));
        send("fraction-price", "CoffeeSort", "UPDATE", d -> d.add("price", new BigDecimal("1.234")));
        send("zero-id", "CoffeeSort", "UPDATE", d -> d.add("roasterId", 0));
        send("fraction-id", "CoffeeSort", "UPDATE", d -> d.add("roasterId", 1.5));
        send("missing-name", "Roaster", "INSERT", d -> d.remove("name"));
        send("wrong-city", "Roaster", "UPDATE", d -> d.add("city", false));
        send("missing-country", "Roaster", "DELETE", d -> d.remove("country"));
        send("long-country", "Roaster", "UPDATE", d -> d.add("country", "a".repeat(121)));
        send("early-year", "Roaster", "INSERT", d -> d.add("foundedYear", 0));
        send("late-year", "Roaster", "DELETE", d -> d.add("foundedYear", 10000));
        send("fraction-year", "Roaster", "UPDATE", d -> d.add("foundedYear", 2020.5));

        for (String type : List.of("Roaster", "CoffeeSort")) {
            for (String operation : List.of("INSERT", "UPDATE", "DELETE")) {
                String label = type + "-" + operation;
                expected.add(label);
                send(label, type, operation, details -> {});
            }
        }
    }

    private void send(String label, String type, String operation, Consumer<JsonObjectBuilder> mutate) {
        UUID id = UUID.randomUUID();
        cases.put(id, label);
        String name = prefix + label;
        var details = Json.createObjectBuilder().add("name", name);
        var event = Json.createObjectBuilder().add("eventId", id.toString()).add("entityId", entityId)
                .add("entityName", name).add("entityType", type).add("operation", operation)
                .addNull("stock").addNull("previousStock");
        if (type.equals("CoffeeSort")) {
            details.add("originRegion", "Brazil").add("roastLevel", "LIGHT").add("roasterId", 1)
                    .add("price", new BigDecimal("99999999.990")).add("stock", 4);
            if (!operation.equals("DELETE")) {
                event.add("stock", 4);
            }
            if (!operation.equals("INSERT")) {
                event.add("previousStock", operation.equals("DELETE") ? 4 : 5);
            }
        } else {
            details.add("city", "Samara").add("country", "Russia").add("foundedYear", 2020);
        }
        mutate.accept(details);
        producer.send(topic, event.add("details", details).build().toString());
    }

    private void verify(Connection db, HttpClient http) throws Exception {
        long deadline = System.nanoTime() + TIMEOUT.toNanos();
        long stableSince = 0;
        while (true) {
            var audit = readAudit(db);
            var mail = readMail(http);
            boolean complete = audit.containsAll(expected) && mail.contains("CoffeeSort-UPDATE");
            if (complete && stableSince == 0) {
                stableSince = System.nanoTime();
            }
            if (System.nanoTime() >= deadline || (complete && System.nanoTime() - stableSince > 500_000_000L)) {
                if (!audit.equals(expected) || !mail.equals(List.of("CoffeeSort-UPDATE"))) {
                    throw new AssertionError("Expected only six valid events and one low-stock alert. Audit: "
                            + audit + ", mail: " + mail);
                }
                System.out.printf("PASS: %d invalid events rejected, %d audit rows, one email%n",
                        cases.size() - expected.size(), audit.size());
                return;
            }
            Thread.sleep(100);
        }
    }

    private Set<String> readAudit(Connection db) throws SQLException {
        Set<String> result = new HashSet<>();
        try (var query = db.prepareStatement("SELECT event_id FROM catalog_audit WHERE entity_id = ?")) {
            query.setLong(1, entityId);
            try (var rows = query.executeQuery()) {
                while (rows.next()) {
                    result.add(cases.get(rows.getObject(1, UUID.class)));
                }
            }
        }
        return result;
    }

    private List<String> readMail(HttpClient http) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://mailpit:8025/api/v1/messages?limit=100"))
                .timeout(TIMEOUT).build();
        var response = http.send(request, HttpResponse.BodyHandlers.ofString());
        try (var reader = Json.createReader(new StringReader(response.body()))) {
            return reader.readObject().getJsonArray("messages").getValuesAs(JsonObject.class).stream()
                    .map(m -> m.getString("Snippet"))
                    .filter(text -> text.contains(prefix))
                    .map(text -> text.substring(text.indexOf(prefix) + prefix.length(), text.indexOf('»')))
                    .toList();
        }
    }
}
