package coffee.catalog.api;

import java.util.List;

import coffee.catalog.model.Roaster;
import jakarta.xml.bind.annotation.XmlAccessType;
import jakarta.xml.bind.annotation.XmlAccessorType;
import jakarta.xml.bind.annotation.XmlElement;
import jakarta.xml.bind.annotation.XmlRootElement;

@XmlRootElement(name = "roasters")
@XmlAccessorType(XmlAccessType.FIELD)
public class RoasterList {
    @XmlElement(name = "roaster")
    private List<Roaster> roasters;

    public RoasterList() {
    }

    public RoasterList(List<Roaster> roasters) {
        this.roasters = roasters;
    }

    public List<Roaster> getRoasters() {
        return roasters;
    }
}
