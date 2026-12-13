package coffee.catalog.api;

import java.math.BigDecimal;

import coffee.catalog.model.Roaster;
import coffee.catalog.service.CatalogException;
import jakarta.xml.bind.annotation.XmlRootElement;

@XmlRootElement(name = "roaster")
public class RoasterRequest extends VersionedRequest {
    public String name;
    public String city;
    public String country;
    public BigDecimal foundedYear;

    Roaster toRoaster(Long id) {
        Roaster roaster = new Roaster();
        roaster.setId(id);
        roaster.setName(name);
        roaster.setCity(city);
        roaster.setCountry(country);
        if (foundedYear == null) {
            throw new CatalogException("Укажите год основания.");
        }
        try {
            roaster.setFoundedYear(foundedYear.intValueExact());
        } catch (ArithmeticException e) {
            throw new CatalogException("Введите год основания целым числом от 1 до 9999.", e);
        }
        return roaster;
    }
}
