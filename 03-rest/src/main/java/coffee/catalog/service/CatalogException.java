package coffee.catalog.service;

import jakarta.ejb.ApplicationException;

@ApplicationException(rollback = true)
public class CatalogException extends RuntimeException {
    public CatalogException(String message) {
        super(message);
    }

    public CatalogException(String message, Throwable cause) {
        super(message, cause);
    }
}
