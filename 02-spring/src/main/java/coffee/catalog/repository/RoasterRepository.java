package coffee.catalog.repository;

import java.util.List;

import coffee.catalog.model.Roaster;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoasterRepository extends JpaRepository<Roaster, Long> {
    List<Roaster> findAllByOrderByNameAscIdAsc();
}
