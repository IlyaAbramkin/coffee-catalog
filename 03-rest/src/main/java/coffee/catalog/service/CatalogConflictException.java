package coffee.catalog.service;

public class CatalogConflictException extends CatalogException {
    public CatalogConflictException() {
        this(null);
    }

    public CatalogConflictException(Throwable cause) {
        super("Запись уже изменена. Загрузите актуальную версию и повторите изменения.", cause);
    }
}
