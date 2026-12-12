package coffee.catalog.model;

public enum RoastLevel {
    LIGHT("Светлая"),
    MEDIUM("Средняя"),
    DARK("Тёмная");

    private final String label;

    RoastLevel(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
