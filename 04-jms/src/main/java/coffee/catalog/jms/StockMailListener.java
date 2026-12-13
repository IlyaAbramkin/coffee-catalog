package coffee.catalog.jms;

import java.util.logging.Logger;

import jakarta.annotation.Resource;
import jakarta.ejb.ActivationConfigProperty;
import jakarta.ejb.EJBException;
import jakarta.ejb.MessageDriven;
import jakarta.jms.JMSException;
import jakarta.jms.Message;
import jakarta.jms.MessageListener;
import jakarta.mail.MessagingException;
import jakarta.mail.Session;
import jakarta.mail.Transport;
import jakarta.mail.internet.MimeMessage;

@MessageDriven(activationConfig = {
        @ActivationConfigProperty(propertyName = "destinationLookup", propertyValue = "jms/CoffeeCatalogChanges"),
        @ActivationConfigProperty(propertyName = "destinationType", propertyValue = "jakarta.jms.Topic"),
        @ActivationConfigProperty(propertyName = "subscriptionDurability", propertyValue = "Durable"),
        @ActivationConfigProperty(propertyName = "subscriptionName", propertyValue = "coffeeCatalogStockMail"),
        @ActivationConfigProperty(propertyName = "clientId", propertyValue = "coffeeCatalogStockMail")
})
public class StockMailListener implements MessageListener {
    private static final Logger LOGGER = Logger.getLogger(StockMailListener.class.getName());
    private static final int LOW_STOCK_LIMIT = 5;

    @Resource(lookup = "mail/CoffeeCatalog")
    private Session mailSession;

    @Override
    public void onMessage(Message message) {
        try {
            CatalogChange change = CatalogChange.read(message);
            if (change == null) {
                LOGGER.warning("Сообщение для уведомления пропущено из-за неверного типа или формата.");
                return;
            }
            if ("CoffeeSort".equals(change.entityType()) && "UPDATE".equals(change.operation())
                    && change.previousStock() >= LOW_STOCK_LIMIT && change.stock() < LOW_STOCK_LIMIT) {
                sendMail(change);
            }
        } catch (JMSException | MessagingException e) {
            throw new EJBException("Не удалось обработать почтовое уведомление.", e);
        }
    }

    private void sendMail(CatalogChange change) throws MessagingException {
        String recipient = mailSession.getProperty("mail.coffee.recipient");
        if (recipient == null || recipient.isBlank()) {
            throw new MessagingException("Укажи получателя в свойстве mail-coffee-recipient.");
        }

        MimeMessage mail = new MimeMessage(mailSession);
        mail.setFrom();
        mail.setRecipients(jakarta.mail.Message.RecipientType.TO, recipient);
        mail.setSubject("Мало кофе на складе", "UTF-8");
        mail.setText(
                "Сорт «%s» (ID %d). Остаток снизился с %d до %d пачек."
                        .formatted(change.entityName(), change.entityId(), change.previousStock(), change.stock()),
                "UTF-8");
        Transport.send(mail);
    }
}
