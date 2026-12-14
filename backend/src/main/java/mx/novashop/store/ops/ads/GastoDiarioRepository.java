package mx.novashop.store.ops.ads;

import java.time.LocalDate;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GastoDiarioRepository extends JpaRepository<GastoDiarioEntity, Long> {

    Optional<GastoDiarioEntity> findByFechaAndAnuncioId(LocalDate fecha, String anuncioId);
}
