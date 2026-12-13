package coffee.catalog.api;

import java.math.BigDecimal;

import coffee.catalog.model.CoffeeSort;
import coffee.catalog.model.RoastLevel;
import coffee.catalog.model.Roaster;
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
    public Roaster roaster;

    CoffeeSort toCoffeeSort(Long id, int validatedStock) {
        CoffeeSort sort = new CoffeeSort();
        sort.setId(id);
        sort.setName(name);
        sort.setOriginRegion(originRegion);
        sort.setRoastLevel(roastLevel);
        sort.setPrice(price);
        sort.setStock(validatedStock);
        sort.setRoaster(roaster);
        return sort;
    }
}
