package coffee.catalog.web;

import coffee.catalog.model.Roaster;

public class RoasterForm {
    private Long id;
    private Long version;
    private String name;
    private String city;
    private String country;
    private Integer foundedYear;

    static RoasterForm from(Roaster roaster) {
        RoasterForm form = new RoasterForm();
        form.id = roaster.getId();
        form.version = roaster.getVersion();
        form.name = roaster.getName();
        form.city = roaster.getCity();
        form.country = roaster.getCountry();
        form.foundedYear = roaster.getFoundedYear();
        return form;
    }

    Roaster toRoaster() {
        Roaster roaster = new Roaster();
        roaster.setId(id);
        roaster.setName(name);
        roaster.setCity(city);
        roaster.setCountry(country);
        roaster.setFoundedYear(foundedYear);
        return roaster;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getVersion() {
        return version;
    }

    public void setVersion(Long version) {
        this.version = version;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getCity() {
        return city;
    }

    public void setCity(String city) {
        this.city = city;
    }

    public String getCountry() {
        return country;
    }

    public void setCountry(String country) {
        this.country = country;
    }

    public Integer getFoundedYear() {
        return foundedYear;
    }

    public void setFoundedYear(Integer foundedYear) {
        this.foundedYear = foundedYear;
    }
}
