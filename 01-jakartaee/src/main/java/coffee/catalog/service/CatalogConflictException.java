package coffee.catalog.service;

public class CatalogConflictException extends CatalogException {
    public CatalogConflictException() {
        this(null);
    }

    public CatalogConflictException(Throwable cause) {
        super("Запись изменилась после открытия формы.", cause);
    }
}
