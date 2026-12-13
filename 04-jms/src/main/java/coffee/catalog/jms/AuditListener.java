package coffee.catalog.jms;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.UUID;
import java.util.logging.Logger;
import javax.sql.DataSource;

import jakarta.annotation.Resource;
import jakarta.ejb.ActivationConfigProperty;
import jakarta.ejb.EJBException;
import jakarta.ejb.MessageDriven;
import jakarta.jms.JMSException;
import jakarta.jms.Message;
import jakarta.jms.MessageListener;

@MessageDriven(activationConfig = {
        @ActivationConfigProperty(propertyName = "destinationLookup", propertyValue = "jms/CoffeeCatalogChanges"),
        @ActivationConfigProperty(propertyName = "destinationType", propertyValue = "jakarta.jms.Topic"),
        @ActivationConfigProperty(propertyName = "subscriptionDurability", propertyValue = "Durable"),
        @ActivationConfigProperty(propertyName = "subscriptionName", propertyValue = "coffeeCatalogAudit"),
        @ActivationConfigProperty(propertyName = "clientId", propertyValue = "coffeeCatalogAudit")
})
public class AuditListener implements MessageListener {
    private static final Logger LOGGER = Logger.getLogger(AuditListener.class.getName());
    private static final String INSERT_AUDIT = """
            INSERT INTO catalog_audit (event_id, operation, entity_type, entity_id, details)
            VALUES (?, ?, ?, ?, CAST(? AS jsonb))
            ON CONFLICT (event_id) DO NOTHING
            """;

    @Resource(lookup = "jdbc/CoffeeCatalog")
    private DataSource dataSource;

    @Override
    public void onMessage(Message message) {
        try {
            CatalogChange change = CatalogChange.read(message);
            if (change == null) {
                LOGGER.warning("Сообщение для журнала пропущено из-за неверного типа или формата.");
                return;
            }
            writeAudit(change);
        } catch (JMSException | SQLException e) {
            throw new EJBException("Не удалось записать изменение в журнал.", e);
        }
    }

    private void writeAudit(CatalogChange change) throws SQLException {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(INSERT_AUDIT)) {
            statement.setObject(1, UUID.fromString(change.eventId()));
            statement.setString(2, change.operation());
            statement.setString(3, change.entityType());
            statement.setLong(4, change.entityId());
            statement.setString(5, change.details());
            statement.executeUpdate();
        }
    }
}
