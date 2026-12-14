package mx.novashop.store.ops.costos;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductoCostoRepository extends JpaRepository<ProductoCostoEntity, Long> {

    Optional<ProductoCostoEntity> findByClave(String clave);

    List<ProductoCostoEntity> findAllByOrderByNombreAsc();

    List<ProductoCostoEntity> findByCostoCopIsNullOrderByNombreAsc();
}
