package coffee.catalog.api;

import java.math.BigDecimal;

import coffee.catalog.model.CoffeeSort;
import coffee.catalog.model.RoastLevel;
import coffee.catalog.model.Roaster;
import jakarta.xml.bind.annotation.XmlRootElement;

@XmlRootElement(name = "coffeeSort")
public class CoffeeSortRequest {
    public BigDecimal version;
    public String name;
    public String originRegion;
    public RoastLevel roastLevel;
    public BigDecimal price;
    public BigDecimal stock;
    public RoasterRef roaster;

    public static class RoasterRef {
        public BigDecimal id;
    }

    CoffeeSort toCoffeeSort(Long id) {
        CoffeeSort sort = new CoffeeSort();
        sort.setId(id);
        if (id != null) {
            sort.setVersion(RequestNumbers.version(version));
        }
        sort.setName(name);
        sort.setOriginRegion(originRegion);
        sort.setRoastLevel(roastLevel);
        sort.setPrice(price);
        sort.setStock(RequestNumbers.requiredInt(stock, "Введите остаток целым числом от 0 до 2147483647."));
        if (roaster != null) {
            Roaster owner = new Roaster();
            owner.setId(RequestNumbers.roasterId(roaster.id));
            sort.setRoaster(owner);
        }
        return sort;
    }
}
