package coffee.catalog.service;

public class CatalogConflictException extends CatalogException {
    public CatalogConflictException() {
        this(null);
    }

    public CatalogConflictException(Throwable cause) {
        super("Запись уже изменилась. Откройте актуальную запись и внесите изменения заново.", cause);
    }
}
