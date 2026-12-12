package coffee.catalog.api;

import java.math.BigDecimal;

import coffee.catalog.model.Roaster;
import jakarta.xml.bind.annotation.XmlRootElement;

@XmlRootElement(name = "roaster")
public class RoasterRequest {
    public BigDecimal version;
    public String name;
    public String city;
    public String country;
    public BigDecimal foundedYear;

    Roaster toRoaster(Long id) {
        Roaster roaster = new Roaster();
        roaster.setId(id);
        if (id != null) {
            roaster.setVersion(RequestNumbers.version(version));
        }
        roaster.setName(name);
        roaster.setCity(city);
        roaster.setCountry(country);
        roaster.setFoundedYear(RequestNumbers.requiredInt(foundedYear,
                "Введите год основания целым числом от 1 до 9999."));
        return roaster;
    }
}
