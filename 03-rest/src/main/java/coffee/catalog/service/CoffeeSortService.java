package coffee.catalog.service;

import java.math.BigDecimal;
import java.util.List;

import coffee.catalog.model.CoffeeSort;
import coffee.catalog.model.Roaster;
import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.OptimisticLockException;
import jakarta.persistence.PersistenceContext;

@Stateless
public class CoffeeSortService {
    private static final BigDecimal MAX_PRICE = new BigDecimal("99999999.99");

    @PersistenceContext(unitName = "coffeeCatalog")
    private EntityManager entityManager;

    public List<CoffeeSort> findAll() {
        return entityManager.createQuery(
                "SELECT c FROM CoffeeSort c JOIN FETCH c.roaster ORDER BY c.name, c.id",
                CoffeeSort.class)
                .getResultList();
    }

    public CoffeeSort find(Long id) {
        return entityManager.find(CoffeeSort.class, id);
    }

    public CoffeeSort save(CoffeeSort sort) {
        sort.setName(requiredText(sort.getName(), "Название"));
        sort.setOriginRegion(requiredText(sort.getOriginRegion(), "Регион происхождения"));

        if (sort.getRoastLevel() == null) {
            throw new CatalogException("Выберите степень обжарки.");
        }
        BigDecimal price = sort.getPrice();
        if (price == null || price.signum() < 0 || price.compareTo(MAX_PRICE) > 0
                || price.stripTrailingZeros().scale() > 2) {
            throw new CatalogException("Укажите цену от 0 до 99999999.99 с точностью до копейки.");
        }
        if (sort.getStock() < 0) {
            throw new CatalogException("Остаток на складе должен быть неотрицательным.");
        }

        if (sort.getRoaster() == null || sort.getRoaster().getId() == null) {
            throw new CatalogException("Выберите обжарщика.");
        }
        Roaster roaster = entityManager.find(Roaster.class, sort.getRoaster().getId());
        if (roaster == null) {
            throw new CatalogException("Обжарщик не найден.");
        }
        if (sort.getId() == null) {
            sort.setRoaster(roaster);
            entityManager.persist(sort);
            entityManager.flush();
            return sort;
        }

        if (sort.getVersion() == null) {
            throw new CatalogException("Передайте версию записи для редактирования.");
        }
        CoffeeSort current = find(sort.getId());
        if (current == null) {
            throw new CatalogException("Сорт кофе не найден.");
        }
        if (!sort.getVersion().equals(current.getVersion())) {
            throw new CatalogConflictException();
        }

        current.setName(sort.getName());
        current.setOriginRegion(sort.getOriginRegion());
        current.setRoastLevel(sort.getRoastLevel());
        current.setPrice(price);
        current.setStock(sort.getStock());
        current.setRoaster(roaster);
        try {
            entityManager.flush();
        } catch (OptimisticLockException e) {
            throw new CatalogConflictException(e);
        }
        return current;
    }

    public void delete(Long id) {
        CoffeeSort sort = find(id);
        if (sort == null) {
            throw new CatalogException("Сорт кофе не найден.");
        }
        entityManager.remove(sort);
    }

    private String requiredText(String value, String field) {
        if (value == null || value.isBlank() || value.strip().length() > 120) {
            throw new CatalogException("В поле «" + field + "» нужно от 1 до 120 символов.");
        }
        return value.strip();
    }
}
