package coffee.catalog.jms;

import java.io.StringReader;
import java.util.UUID;

import coffee.catalog.model.CatalogRules;
import coffee.catalog.model.RoastLevel;
import jakarta.jms.JMSException;
import jakarta.jms.Message;
import jakarta.jms.TextMessage;
import jakarta.json.Json;
import jakarta.json.JsonException;
import jakarta.json.JsonObject;
import jakarta.json.JsonReader;

public record CatalogChange(String eventId, String operation, String entityType, long entityId,
                            String entityName, String details, Integer previousStock, Integer stock) {
    public static final String MESSAGE_TYPE = "CatalogChange";
    public static final String INSERT = "INSERT";
    public static final String UPDATE = "UPDATE";
    public static final String DELETE = "DELETE";
    public static final String ROASTER = "Roaster";
    public static final String COFFEE_SORT = "CoffeeSort";

    public static CatalogChange read(Message message) throws JMSException {
        if (!(message instanceof TextMessage textMessage) || !MESSAGE_TYPE.equals(message.getJMSType())) {
            return null;
        }
        String text = textMessage.getText();
        if (text == null) {
            return null;
        }
        try (JsonReader reader = Json.createReader(new StringReader(text))) {
            JsonObject data = reader.readObject();
            String eventId = data.getString("eventId");
            String operation = data.getString("operation");
            String entityType = data.getString("entityType");
            long entityId = data.getJsonNumber("entityId").longValueExact();
            String entityName = data.getString("entityName");
            JsonObject details = data.getJsonObject("details");
            Integer previousStock = readStock(data, "previousStock");
            Integer stock = readStock(data, "stock");

            if (!UUID.fromString(eventId).toString().equals(eventId) || entityId <= 0
                    || !CatalogRules.validText(entityName) || details == null
                    || !entityName.equals(details.getString("name", null))
                    || !validDetails(entityType, operation, details, previousStock, stock)) {
                return null;
            }
            return new CatalogChange(eventId, operation, entityType, entityId, entityName,
                    details.toString(), previousStock, stock);
        } catch (JsonException | ArithmeticException | ClassCastException
                 | IllegalArgumentException | NullPointerException e) {
            return null;
        }
    }

    private static Integer readStock(JsonObject data, String key) {
        if (!data.containsKey(key) || data.isNull(key)) {
            return null;
        }
        int stock = data.getJsonNumber(key).intValueExact();
        if (stock < 0) {
            throw new IllegalArgumentException("Отрицательный остаток");
        }
        return stock;
    }

    private static boolean validDetails(String entityType, String operation, JsonObject details,
                                        Integer previousStock, Integer stock) {
        if (ROASTER.equals(entityType)) {
            return previousStock == null && stock == null
                    && (INSERT.equals(operation) || UPDATE.equals(operation) || DELETE.equals(operation))
                    && CatalogRules.validText(details.getString("city"))
                    && CatalogRules.validText(details.getString("country"))
                    && CatalogRules.validFoundedYear(details.getJsonNumber("foundedYear").intValueExact());
        }
        if (!COFFEE_SORT.equals(entityType)) {
            return false;
        }

        RoastLevel.valueOf(details.getString("roastLevel"));
        if (!CatalogRules.validText(details.getString("originRegion"))
                || !CatalogRules.validPrice(details.getJsonNumber("price").bigDecimalValue())
                || details.getJsonNumber("roasterId").longValueExact() <= 0) {
            return false;
        }
        int snapshotStock = details.getJsonNumber("stock").intValueExact();
        return switch (operation) {
            case INSERT -> previousStock == null && stock != null && snapshotStock == stock;
            case UPDATE -> previousStock != null && stock != null && snapshotStock == stock;
            case DELETE -> previousStock != null && stock == null && snapshotStock == previousStock;
            default -> false;
        };
    }
}
