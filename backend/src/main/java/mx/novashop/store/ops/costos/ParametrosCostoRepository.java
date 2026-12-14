package mx.novashop.store.ops.costos;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ParametrosCostoRepository extends JpaRepository<ParametrosCostoEntity, Long> {

    /** Fila vigente en la fecha: la de mayor vigente_desde ≤ fecha. */
    Optional<ParametrosCostoEntity> findFirstByVigenteDesdeLessThanEqualOrderByVigenteDesdeDesc(LocalDate fecha);

    boolean existsByVigenteDesde(LocalDate vigenteDesde);

    List<ParametrosCostoEntity> findAllByOrderByVigenteDesdeDesc();
}
