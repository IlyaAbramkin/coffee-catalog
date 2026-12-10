package coffee.catalog.service;

import java.util.List;

import coffee.catalog.model.Roaster;
import coffee.catalog.repository.CoffeeSortRepository;
import coffee.catalog.repository.RoasterRepository;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class RoasterService {
    private static final String HAS_COFFEE_SORTS = "Сначала удалите или перенесите сорта кофе этого обжарщика.";
    private static final String FOREIGN_KEY_VIOLATION = "23503";
    private static final String COFFEE_SORT_ROASTER_FK = "coffee_sorts_roaster_id_fkey";

    private final RoasterRepository roasters;
    private final CoffeeSortRepository coffeeSorts;

    public RoasterService(RoasterRepository roasters, CoffeeSortRepository coffeeSorts) {
        this.roasters = roasters;
        this.coffeeSorts = coffeeSorts;
    }

    public List<Roaster> findAll() {
        return roasters.findAllByOrderByNameAscIdAsc();
    }

    public Roaster find(Long id) {
        return id == null ? null : roasters.findById(id).orElse(null);
    }

    @Transactional
    public void save(Roaster roaster, Long expectedVersion) {
        roaster.setName(requiredText(roaster.getName(), "name", "Название"));
        roaster.setCity(requiredText(roaster.getCity(), "city", "Город"));
        roaster.setCountry(requiredText(roaster.getCountry(), "country", "Страна"));

        if (roaster.getFoundedYear() < 1 || roaster.getFoundedYear() > 9999) {
            throw new CatalogFieldException("foundedYear", "Укажите год основания от 1 до 9999.");
        }
        if (roaster.getId() == null) {
            roasters.save(roaster);
            return;
        }

        if (expectedVersion == null) {
            throw new CatalogFieldException("version", "Версия записи отсутствует. Откройте форму редактирования заново.");
        }
        Roaster current = roasters.findById(roaster.getId())
                .orElseThrow(() -> new CatalogFieldException("id", "Обжарщик не найден."));
        if (current.getVersion() != expectedVersion) {
            throw new CatalogConflictException();
        }

        current.setName(roaster.getName());
        current.setCity(roaster.getCity());
        current.setCountry(roaster.getCountry());
        current.setFoundedYear(roaster.getFoundedYear());
        try {
            roasters.flush();
        } catch (OptimisticLockingFailureException e) {
            throw new CatalogConflictException(e);
        }
    }

    @Transactional
    public void delete(Long id) {
        Roaster roaster = find(id);
        if (roaster == null) {
            throw new CatalogException("Обжарщик не найден.");
        }
        if (coffeeSorts.existsByRoasterId(id)) {
            throw new CatalogException(HAS_COFFEE_SORTS);
        }
        try {
            roasters.delete(roaster);
            roasters.flush();
        } catch (DataIntegrityViolationException e) {
            if (e.getCause() instanceof ConstraintViolationException violation
                    && FOREIGN_KEY_VIOLATION.equals(violation.getSQLState())
                    && COFFEE_SORT_ROASTER_FK.equals(violation.getConstraintName())) {
                throw new CatalogException(HAS_COFFEE_SORTS, e);
            }
            throw e;
        }
    }

    private String requiredText(String value, String field, String label) {
        if (value == null || value.isBlank() || value.strip().length() > 120) {
            throw new CatalogFieldException(field, "В поле «" + label + "» нужно от 1 до 120 символов.");
        }
        return value.strip();
    }
}
