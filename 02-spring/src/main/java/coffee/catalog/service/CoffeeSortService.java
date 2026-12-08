package coffee.catalog.service;

import java.math.BigDecimal;
import java.util.List;

import coffee.catalog.model.CoffeeSort;
import coffee.catalog.model.Roaster;
import coffee.catalog.repository.CoffeeSortRepository;
import coffee.catalog.repository.RoasterRepository;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class CoffeeSortService {
    private static final BigDecimal MAX_PRICE = new BigDecimal("99999999.99");

    private final CoffeeSortRepository coffeeSorts;
    private final RoasterRepository roasters;

    public CoffeeSortService(CoffeeSortRepository coffeeSorts, RoasterRepository roasters) {
        this.coffeeSorts = coffeeSorts;
        this.roasters = roasters;
    }

    public List<CoffeeSort> findAll() {
        return coffeeSorts.findAllByOrderByNameAscIdAsc();
    }

    public CoffeeSort find(Long id) {
        return id == null ? null : coffeeSorts.findById(id).orElse(null);
    }

    @Transactional
    public void save(CoffeeSort sort, Long roasterId, Long expectedVersion) {
        sort.setName(requiredText(sort.getName(), "name", "Название"));
        sort.setOriginRegion(requiredText(sort.getOriginRegion(), "originRegion", "Регион происхождения"));

        if (sort.getRoastLevel() == null) {
            throw new CatalogFieldException("roastLevel", "Выберите степень обжарки.");
        }
        BigDecimal price = sort.getPrice();
        if (price == null || price.signum() < 0 || price.compareTo(MAX_PRICE) > 0
                || price.stripTrailingZeros().scale() > 2) {
            throw new CatalogFieldException("price", "Укажите цену от 0 до 99999999.99 с точностью до копейки.");
        }
        if (sort.getStock() < 0) {
            throw new CatalogFieldException("stock", "Остаток на складе должен быть неотрицательным.");
        }

        if (roasterId == null) {
            throw new CatalogFieldException("roasterId", "Выберите обжарщика.");
        }
        Roaster roaster = roasters.findById(roasterId)
                .orElseThrow(() -> new CatalogFieldException("roasterId", "Обжарщик не найден."));
        if (sort.getId() == null) {
            sort.setRoaster(roaster);
            coffeeSorts.save(sort);
            return;
        }

        if (expectedVersion == null) {
            throw new CatalogFieldException("version", "Версия записи отсутствует. Откройте форму редактирования заново.");
        }
        CoffeeSort current = coffeeSorts.findById(sort.getId())
                .orElseThrow(() -> new CatalogFieldException("id", "Сорт кофе не найден."));
        if (current.getVersion() != expectedVersion) {
            throw new CatalogConflictException();
        }

        current.setName(sort.getName());
        current.setOriginRegion(sort.getOriginRegion());
        current.setRoastLevel(sort.getRoastLevel());
        current.setPrice(price);
        current.setStock(sort.getStock());
        current.setRoaster(roaster);
        try {
            coffeeSorts.flush();
        } catch (OptimisticLockingFailureException e) {
            throw new CatalogConflictException(e);
        }
    }

    @Transactional
    public void delete(Long id) {
        CoffeeSort sort = find(id);
        if (sort == null) {
            throw new CatalogException("Сорт кофе не найден.");
        }
        coffeeSorts.delete(sort);
    }

    private String requiredText(String value, String field, String label) {
        if (value == null || value.isBlank() || value.strip().length() > 120) {
            throw new CatalogFieldException(field, "В поле «" + label + "» нужно от 1 до 120 символов.");
        }
        return value.strip();
    }
}
