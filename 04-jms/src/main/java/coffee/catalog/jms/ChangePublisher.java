package coffee.catalog.jms;

import java.util.UUID;

import coffee.catalog.model.CoffeeSort;
import coffee.catalog.model.Roaster;
import jakarta.annotation.Resource;
import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import jakarta.inject.Inject;
import jakarta.jms.JMSConnectionFactory;
import jakarta.jms.JMSContext;
import jakarta.jms.Topic;
import jakarta.json.Json;
import jakarta.json.JsonObject;
import jakarta.json.JsonObjectBuilder;

@Stateless
@TransactionAttribute(TransactionAttributeType.MANDATORY)
public class ChangePublisher {
    @Inject
    @JMSConnectionFactory("jms/CoffeeCatalogConnectionFactory")
    private JMSContext jmsContext;

    @Resource(lookup = "jms/CoffeeCatalogChanges")
    private Topic topic;

    public void publishRoaster(String operation, Roaster roaster) {
        JsonObject details = Json.createObjectBuilder()
                .add("name", roaster.getName())
                .add("city", roaster.getCity())
                .add("country", roaster.getCountry())
                .add("foundedYear", roaster.getFoundedYear())
                .build();
        publish(operation, CatalogChange.ROASTER, roaster.getId(), roaster.getName(), details, null, null);
    }

    public void publishCoffeeSort(String operation, CoffeeSort sort, Integer previousStock) {
        JsonObject details = Json.createObjectBuilder()
                .add("name", sort.getName())
                .add("originRegion", sort.getOriginRegion())
                .add("roastLevel", sort.getRoastLevel().name())
                .add("price", sort.getPrice())
                .add("stock", sort.getStock())
                .add("roasterId", sort.getRoaster().getId())
                .build();
        Integer stock = CatalogChange.DELETE.equals(operation) ? null : sort.getStock();
        publish(operation, CatalogChange.COFFEE_SORT, sort.getId(), sort.getName(), details, previousStock, stock);
    }

    private void publish(String operation, String entityType, long entityId, String entityName,
                         JsonObject details, Integer previousStock, Integer stock) {
        JsonObjectBuilder event = Json.createObjectBuilder()
                .add("eventId", UUID.randomUUID().toString())
                .add("operation", operation)
                .add("entityType", entityType)
                .add("entityId", entityId)
                .add("entityName", entityName)
                .add("details", details);
        if (previousStock == null) {
            event.addNull("previousStock");
        } else {
            event.add("previousStock", previousStock);
        }
        if (stock == null) {
            event.addNull("stock");
        } else {
            event.add("stock", stock);
        }
        jmsContext.createProducer()
                .setJMSType(CatalogChange.MESSAGE_TYPE)
                .send(topic, event.build().toString());
    }
}
