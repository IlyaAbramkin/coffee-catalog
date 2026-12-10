package coffee.catalog.repository;

import java.util.List;

import coffee.catalog.model.CoffeeSort;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CoffeeSortRepository extends JpaRepository<CoffeeSort, Long> {
    @EntityGraph(attributePaths = "roaster")
    List<CoffeeSort> findAllByOrderByNameAscIdAsc();

    boolean existsByRoasterId(Long roasterId);
}
