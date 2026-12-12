package coffee.catalog.api;

import java.math.BigDecimal;

import coffee.catalog.service.CatalogException;

final class RequestNumbers {
    private RequestNumbers() {
    }

    static int requiredInt(BigDecimal value, String message) {
        if (value == null) {
            throw new CatalogException(message);
        }
        try {
            return value.intValueExact();
        } catch (ArithmeticException e) {
            throw new CatalogException(message, e);
        }
    }

    static Long version(BigDecimal value) {
        return longValue(value, 0, "Некорректная версия записи.");
    }

    static Long roasterId(BigDecimal value) {
        return longValue(value, 1, "Некорректный идентификатор обжарщика.");
    }

    private static Long longValue(BigDecimal value, long minimum, String message) {
        if (value == null) {
            return null;
        }
        try {
            long number = value.longValueExact();
            if (number < minimum) {
                throw new CatalogException(message);
            }
            return number;
        } catch (ArithmeticException e) {
            throw new CatalogException(message, e);
        }
    }
}
