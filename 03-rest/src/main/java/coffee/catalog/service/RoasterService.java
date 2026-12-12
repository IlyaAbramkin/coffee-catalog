package coffee.catalog.service;

import java.util.List;

import coffee.catalog.model.Roaster;
import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

@Stateless
public class RoasterService {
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

    public void save(Roaster roaster) {
        roaster.setName(requiredText(roaster.getName(), "Название"));
        roaster.setCity(requiredText(roaster.getCity(), "Город"));
        roaster.setCountry(requiredText(roaster.getCountry(), "Страна"));

        if (roaster.getFoundedYear() < 1 || roaster.getFoundedYear() > 9999) {
            throw new CatalogException("Укажите год основания от 1 до 9999.");
        }

        if (roaster.getId() == null) {
            entityManager.persist(roaster);
        } else {
            if (find(roaster.getId()) == null) {
                throw new CatalogException("Обжарщик не найден.");
            }
            entityManager.merge(roaster);
        }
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
            throw new CatalogException("Сначала удалите или перенесите сорта кофе этого обжарщика.");
        }

        entityManager.remove(roaster);
    }

    private String requiredText(String value, String field) {
        if (value == null || value.isBlank() || value.strip().length() > 120) {
            throw new CatalogException("В поле «" + field + "» нужно от 1 до 120 символов.");
        }
        return value.strip();
    }
}
