package coffee.catalog.api;

import java.util.List;

import coffee.catalog.model.CoffeeSort;
import jakarta.xml.bind.annotation.XmlAccessType;
import jakarta.xml.bind.annotation.XmlAccessorType;
import jakarta.xml.bind.annotation.XmlElement;
import jakarta.xml.bind.annotation.XmlRootElement;

@XmlRootElement(name = "coffeeSorts")
@XmlAccessorType(XmlAccessType.FIELD)
public class CoffeeSortList {
    @XmlElement(name = "coffeeSort")
    private List<CoffeeSort> coffeeSorts;

    public CoffeeSortList() {
    }

    public CoffeeSortList(List<CoffeeSort> coffeeSorts) {
        this.coffeeSorts = coffeeSorts;
    }

    public List<CoffeeSort> getCoffeeSorts() {
        return coffeeSorts;
    }
}
