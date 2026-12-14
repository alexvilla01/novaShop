package mx.novashop.store.ops.revision;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SugerenciaRepository extends JpaRepository<SugerenciaEntity, Long> {

    List<SugerenciaEntity> findByFecha(LocalDate fecha);

    Optional<SugerenciaEntity> findByFechaAndAnuncioId(LocalDate fecha, String anuncioId);
}
