package coffee.catalog.service;

import java.math.BigDecimal;
import java.util.List;

import coffee.catalog.jms.CatalogChange;
import coffee.catalog.jms.ChangePublisher;
import coffee.catalog.model.CoffeeSort;
import coffee.catalog.model.Roaster;
import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;

@Stateless
public class CoffeeSortService {
    private static final BigDecimal MAX_PRICE = new BigDecimal("99999999.99");

    @PersistenceContext(unitName = "coffeeCatalog")
    private EntityManager entityManager;

    @EJB
    private ChangePublisher changePublisher;

    public List<CoffeeSort> findAll() {
        return entityManager.createQuery(
                "SELECT c FROM CoffeeSort c JOIN FETCH c.roaster ORDER BY c.name, c.id",
                CoffeeSort.class)
                .getResultList();
    }

    public CoffeeSort find(Long id) {
        return entityManager.find(CoffeeSort.class, id);
    }

    public void save(CoffeeSort sort) {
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
        sort.setRoaster(roaster);

        if (sort.getId() == null) {
            entityManager.persist(sort);
            entityManager.flush();
            changePublisher.publishCoffeeSort(CatalogChange.INSERT, sort, null);
        } else {
            CoffeeSort previous = entityManager.find(CoffeeSort.class, sort.getId(), LockModeType.PESSIMISTIC_WRITE);
            if (previous == null) {
                throw new CatalogException("Сорт кофе не найден.");
            }
            int previousStock = previous.getStock();
            entityManager.merge(sort);
            changePublisher.publishCoffeeSort(CatalogChange.UPDATE, sort, previousStock);
        }
    }

    public void delete(Long id) {
        CoffeeSort sort = entityManager.find(CoffeeSort.class, id, LockModeType.PESSIMISTIC_WRITE);
        if (sort == null) {
            throw new CatalogException("Сорт кофе не найден.");
        }
        entityManager.remove(sort);
        changePublisher.publishCoffeeSort(CatalogChange.DELETE, sort, sort.getStock());
    }

    private String requiredText(String value, String field) {
        if (value == null || value.isBlank() || value.strip().length() > 120) {
            throw new CatalogException("В поле «" + field + "» нужно от 1 до 120 символов.");
        }
        return value.strip();
    }
}
