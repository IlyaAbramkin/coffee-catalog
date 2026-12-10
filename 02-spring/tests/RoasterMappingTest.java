import coffee.catalog.model.CoffeeSort;
import coffee.catalog.model.Roaster;
import jakarta.persistence.JoinColumn;
import org.hibernate.cfg.Configuration;
import org.hibernate.dialect.PostgreSQLDialect;

import static org.hibernate.cfg.JdbcSettings.ALLOW_METADATA_ON_BOOT;
import static org.hibernate.cfg.JdbcSettings.DIALECT;

public class RoasterMappingTest {
    public static void main(String[] args) throws NoSuchFieldException {
        var configuration = new Configuration()
                .addAnnotatedClass(CoffeeSort.class)
                .addAnnotatedClass(Roaster.class)
                .setProperty(ALLOW_METADATA_ON_BOOT, "false")
                .setProperty(DIALECT, PostgreSQLDialect.class.getName());
        try (var sessionFactory = configuration.buildSessionFactory()) {
            var roaster = sessionFactory.getMetamodel().entity(CoffeeSort.class)
                    .getSingularAttribute("roaster", Roaster.class);
            JoinColumn column = CoffeeSort.class.getDeclaredField("roaster").getAnnotation(JoinColumn.class);
            if (roaster.isOptional() || column.nullable() || !"roaster_id".equals(column.name())) {
                throw new AssertionError("Expected a required coffee sort roaster at roaster_id, got optional="
                        + roaster.isOptional() + ", nullable=" + column.nullable() + ", column=" + column.name());
            }
        }
        System.out.println("PASS: the coffee sort roaster is required in the JPA metamodel and mapping");
    }
}
