package coffee.catalog.api;

import java.math.BigDecimal;

import coffee.catalog.model.CoffeeSort;
import coffee.catalog.model.RoastLevel;
import coffee.catalog.model.Roaster;
import coffee.catalog.service.CatalogException;
import jakarta.xml.bind.annotation.XmlElement;
import jakarta.xml.bind.annotation.XmlRootElement;

@XmlRootElement(name = "coffeeSort")
public class CoffeeSortRequest extends VersionedRequest {
    public String name;
    public String originRegion;
    public RoastLevel roastLevel;
    public BigDecimal price;
    // Проверяем исходное значение до округления JSON-числа или замены пустого XML-элемента нулём.
    @XmlElement(nillable = true)
    public String stock;
    public RoasterRef roaster;

    public static class RoasterRef {
        public BigDecimal id;

        Roaster toRoaster() {
            if (id == null || id.signum() <= 0) {
                throw new CatalogException("Выберите обжарщика.");
            }
            Roaster owner = new Roaster();
            try {
                owner.setId(id.longValueExact());
            } catch (ArithmeticException e) {
                throw new CatalogException("Некорректный идентификатор обжарщика.", e);
            }
            return owner;
        }
    }

    CoffeeSort toCoffeeSort(Long id, int validatedStock) {
        CoffeeSort sort = new CoffeeSort();
        sort.setId(id);
        sort.setName(name);
        sort.setOriginRegion(originRegion);
        sort.setRoastLevel(roastLevel);
        sort.setPrice(price);
        sort.setStock(validatedStock);
        if (roaster != null) {
            sort.setRoaster(roaster.toRoaster());
        }
        return sort;
    }
}
