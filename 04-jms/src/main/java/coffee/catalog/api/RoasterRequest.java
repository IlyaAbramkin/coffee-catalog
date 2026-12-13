package coffee.catalog.api;

import coffee.catalog.model.Roaster;
import jakarta.xml.bind.annotation.XmlRootElement;

@XmlRootElement(name = "roaster")
public class RoasterRequest extends VersionedRequest {
    public String name;
    public String city;
    public String country;
    public int foundedYear;

    Roaster toRoaster(Long id) {
        Roaster roaster = new Roaster();
        roaster.setId(id);
        roaster.setName(name);
        roaster.setCity(city);
        roaster.setCountry(country);
        roaster.setFoundedYear(foundedYear);
        return roaster;
    }
}
