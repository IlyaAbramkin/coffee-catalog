package coffee.catalog.model;

import java.math.BigDecimal;

public final class CatalogRules {
    private static final BigDecimal MAX_PRICE = new BigDecimal("99999999.99");

    private CatalogRules() {
    }

    public static boolean validText(String value) {
        return value != null && !value.isBlank() && value.length() <= 120;
    }

    public static boolean validFoundedYear(int year) {
        return year >= 1 && year <= 9999;
    }

    public static boolean validPrice(BigDecimal price) {
        return price != null && price.signum() >= 0 && price.compareTo(MAX_PRICE) <= 0
                && price.stripTrailingZeros().scale() <= 2;
    }
}
