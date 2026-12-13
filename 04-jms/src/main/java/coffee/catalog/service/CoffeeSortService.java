package coffee.catalog.service;

import java.math.BigDecimal;
import java.util.List;

import coffee.catalog.jms.CatalogChange;
import coffee.catalog.jms.ChangePublisher;
import coffee.catalog.model.CatalogRules;
import coffee.catalog.model.CoffeeSort;
import coffee.catalog.model.Roaster;
import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.OptimisticLockException;
import jakarta.persistence.PersistenceContext;

@Stateless
public class CoffeeSortService {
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

    public CoffeeSort save(CoffeeSort sort, Long expectedVersion) {
        sort.setName(requiredText(sort.getName(), "Название"));
        sort.setOriginRegion(requiredText(sort.getOriginRegion(), "Регион происхождения"));

        if (sort.getRoastLevel() == null) {
            throw new CatalogException("Выберите степень обжарки.");
        }
        BigDecimal price = sort.getPrice();
        if (!CatalogRules.validPrice(price)) {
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
            return sort;
        }

        CoffeeSort current = find(sort.getId());
        if (current == null) {
            throw new CatalogException("Сорт кофе не найден.");
        }
        if (expectedVersion == null || current.getVersion() != expectedVersion) {
            throw new CatalogConflictException();
        }
        if (sameValues(current, sort)) {
            return current;
        }

        int previousStock = current.getStock();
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
        changePublisher.publishCoffeeSort(CatalogChange.UPDATE, current, previousStock);
        return current;
    }

    public void delete(Long id) {
        CoffeeSort sort = entityManager.find(CoffeeSort.class, id, LockModeType.PESSIMISTIC_WRITE);
        if (sort == null) {
            throw new CatalogException("Сорт кофе не найден.");
        }
        entityManager.remove(sort);
        changePublisher.publishCoffeeSort(CatalogChange.DELETE, sort, sort.getStock());
    }

    private boolean sameValues(CoffeeSort current, CoffeeSort submitted) {
        return current.getName().equals(submitted.getName())
                && current.getOriginRegion().equals(submitted.getOriginRegion())
                && current.getRoastLevel() == submitted.getRoastLevel()
                && current.getPrice().compareTo(submitted.getPrice()) == 0
                && current.getStock() == submitted.getStock()
                && current.getRoaster().getId().equals(submitted.getRoaster().getId());
    }

    private String requiredText(String value, String field) {
        String text = value == null ? null : value.strip();
        if (!CatalogRules.validText(text)) {
            throw new CatalogException("В поле «" + field + "» нужно от 1 до 120 символов.");
        }
        return text;
    }
}
