package coffee.catalog.web;

import java.math.BigDecimal;

import coffee.catalog.model.CoffeeSort;
import coffee.catalog.model.RoastLevel;

public class CoffeeSortForm {
    private Long id;
    private Long version;
    private String name;
    private String originRegion;
    private RoastLevel roastLevel;
    private BigDecimal price;
    private Integer stock;
    private Long roasterId;

    static CoffeeSortForm from(CoffeeSort sort) {
        CoffeeSortForm form = new CoffeeSortForm();
        form.id = sort.getId();
        form.version = sort.getVersion();
        form.name = sort.getName();
        form.originRegion = sort.getOriginRegion();
        form.roastLevel = sort.getRoastLevel();
        form.price = sort.getPrice();
        form.stock = sort.getStock();
        form.roasterId = sort.getRoaster().getId();
        return form;
    }

    CoffeeSort toCoffeeSort() {
        CoffeeSort sort = new CoffeeSort();
        sort.setId(id);
        sort.setName(name);
        sort.setOriginRegion(originRegion);
        sort.setRoastLevel(roastLevel);
        sort.setPrice(price);
        sort.setStock(stock);
        return sort;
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

    public String getOriginRegion() {
        return originRegion;
    }

    public void setOriginRegion(String originRegion) {
        this.originRegion = originRegion;
    }

    public RoastLevel getRoastLevel() {
        return roastLevel;
    }

    public void setRoastLevel(RoastLevel roastLevel) {
        this.roastLevel = roastLevel;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public void setPrice(BigDecimal price) {
        this.price = price;
    }

    public Integer getStock() {
        return stock;
    }

    public void setStock(Integer stock) {
        this.stock = stock;
    }

    public Long getRoasterId() {
        return roasterId;
    }

    public void setRoasterId(Long roasterId) {
        this.roasterId = roasterId;
    }
}
