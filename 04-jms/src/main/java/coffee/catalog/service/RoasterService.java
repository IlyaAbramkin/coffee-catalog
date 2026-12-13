package coffee.catalog.service;

import java.util.List;

import coffee.catalog.jms.CatalogChange;
import coffee.catalog.jms.ChangePublisher;
import coffee.catalog.model.CatalogRules;
import coffee.catalog.model.Roaster;
import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.OptimisticLockException;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.PersistenceException;
import org.postgresql.util.PSQLException;

@Stateless
public class RoasterService {
    private static final String HAS_COFFEE_SORTS = "Сначала удалите или перенесите сорта кофе этого обжарщика.";
    private static final String FOREIGN_KEY_VIOLATION = "23503";
    private static final String COFFEE_SORT_ROASTER_FK = "coffee_sorts_roaster_id_fkey";

    @PersistenceContext(unitName = "coffeeCatalog")
    private EntityManager entityManager;

    @EJB
    private ChangePublisher changePublisher;

    public List<Roaster> findAll() {
        return entityManager.createQuery(
                "SELECT r FROM Roaster r ORDER BY r.name, r.id", Roaster.class)
                .getResultList();
    }

    public Roaster find(Long id) {
        return entityManager.find(Roaster.class, id);
    }

    public Roaster save(Roaster roaster, Long expectedVersion) {
        roaster.setName(requiredText(roaster.getName(), "Название"));
        roaster.setCity(requiredText(roaster.getCity(), "Город"));
        roaster.setCountry(requiredText(roaster.getCountry(), "Страна"));

        if (!CatalogRules.validFoundedYear(roaster.getFoundedYear())) {
            throw new CatalogException("Укажите год основания от 1 до 9999.");
        }

        if (roaster.getId() == null) {
            entityManager.persist(roaster);
            entityManager.flush();
            changePublisher.publishRoaster(CatalogChange.INSERT, roaster);
            return roaster;
        }

        Roaster current = find(roaster.getId());
        if (current == null) {
            throw new CatalogException("Обжарщик не найден.");
        }
        if (expectedVersion == null || current.getVersion() != expectedVersion) {
            throw new CatalogConflictException();
        }
        if (sameValues(current, roaster)) {
            return current;
        }

        current.setName(roaster.getName());
        current.setCity(roaster.getCity());
        current.setCountry(roaster.getCountry());
        current.setFoundedYear(roaster.getFoundedYear());
        try {
            entityManager.flush();
        } catch (OptimisticLockException e) {
            throw new CatalogConflictException(e);
        }
        changePublisher.publishRoaster(CatalogChange.UPDATE, current);
        return current;
    }

    public void delete(Long id) {
        Roaster roaster = find(id);
        if (roaster == null) {
            throw new CatalogException("Обжарщик не найден.");
        }

        long coffeeCount = entityManager.createQuery(
                "SELECT COUNT(c) FROM CoffeeSort c WHERE c.roaster = :roaster", Long.class)
                .setParameter("roaster", roaster)
                .getSingleResult();
        if (coffeeCount > 0) {
            throw new CatalogException(HAS_COFFEE_SORTS);
        }

        try {
            entityManager.remove(roaster);
            entityManager.flush();
        } catch (PersistenceException e) {
            if (isCoffeeSortReferenceViolation(e)) {
                throw new CatalogException(HAS_COFFEE_SORTS, e);
            }
            throw e;
        }
        changePublisher.publishRoaster(CatalogChange.DELETE, roaster);
    }

    private boolean isCoffeeSortReferenceViolation(PersistenceException error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof PSQLException failure && FOREIGN_KEY_VIOLATION.equals(failure.getSQLState())
                    && failure.getServerErrorMessage() != null
                    && COFFEE_SORT_ROASTER_FK.equals(failure.getServerErrorMessage().getConstraint())) {
                return true;
            }
        }
        return false;
    }

    private boolean sameValues(Roaster current, Roaster submitted) {
        return current.getName().equals(submitted.getName())
                && current.getCity().equals(submitted.getCity())
                && current.getCountry().equals(submitted.getCountry())
                && current.getFoundedYear() == submitted.getFoundedYear();
    }

    private String requiredText(String value, String field) {
        String text = value == null ? null : value.strip();
        if (!CatalogRules.validText(text)) {
            throw new CatalogException("В поле «" + field + "» нужно от 1 до 120 символов.");
        }
        return text;
    }
}
