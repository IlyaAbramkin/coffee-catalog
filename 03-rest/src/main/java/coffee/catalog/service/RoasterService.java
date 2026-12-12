package coffee.catalog.service;

import java.sql.SQLException;
import java.util.List;

import coffee.catalog.model.Roaster;
import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.OptimisticLockException;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.PersistenceException;

@Stateless
public class RoasterService {
    private static final String HAS_COFFEE_SORTS = "Сначала удалите или перенесите сорта кофе этого обжарщика.";
    private static final String FOREIGN_KEY_VIOLATION = "23503";

    @PersistenceContext(unitName = "coffeeCatalog")
    private EntityManager entityManager;

    public List<Roaster> findAll() {
        return entityManager.createQuery(
                "SELECT r FROM Roaster r ORDER BY r.name, r.id", Roaster.class)
                .getResultList();
    }

    public Roaster find(Long id) {
        return entityManager.find(Roaster.class, id);
    }

    public Roaster save(Roaster roaster) {
        roaster.setName(requiredText(roaster.getName(), "Название"));
        roaster.setCity(requiredText(roaster.getCity(), "Город"));
        roaster.setCountry(requiredText(roaster.getCountry(), "Страна"));

        if (roaster.getFoundedYear() < 1 || roaster.getFoundedYear() > 9999) {
            throw new CatalogException("Укажите год основания от 1 до 9999.");
        }

        if (roaster.getId() == null) {
            entityManager.persist(roaster);
            entityManager.flush();
            return roaster;
        }

        if (roaster.getVersion() == null) {
            throw new CatalogException("Передайте версию записи для редактирования.");
        }
        Roaster current = find(roaster.getId());
        if (current == null) {
            throw new CatalogException("Обжарщик не найден.");
        }
        if (!roaster.getVersion().equals(current.getVersion())) {
            throw new CatalogConflictException();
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
        } catch (OptimisticLockException e) {
            throw new CatalogConflictException(e);
        } catch (PersistenceException e) {
            for (Throwable cause = e; cause != null; cause = cause.getCause()) {
                if (cause instanceof SQLException failure && FOREIGN_KEY_VIOLATION.equals(failure.getSQLState())) {
                    throw new CatalogException(HAS_COFFEE_SORTS, e);
                }
            }
            throw e;
        }
    }

    private String requiredText(String value, String field) {
        if (value == null || value.isBlank() || value.strip().length() > 120) {
            throw new CatalogException("В поле «" + field + "» нужно от 1 до 120 символов.");
        }
        return value.strip();
    }
}
