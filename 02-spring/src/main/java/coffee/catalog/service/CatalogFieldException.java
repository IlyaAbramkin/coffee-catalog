package coffee.catalog.service;

public class CatalogFieldException extends CatalogException {
    private final String field;

    public CatalogFieldException(String field, String message) {
        super(message);
        this.field = field;
    }

    public String getField() {
        return field;
    }
}
