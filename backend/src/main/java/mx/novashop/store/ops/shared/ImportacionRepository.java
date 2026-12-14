package mx.novashop.store.ops.shared;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ImportacionRepository extends JpaRepository<ImportacionEntity, Long> {

    Page<ImportacionEntity> findByTipoOrderByCreadoEnDescIdDesc(String tipo, Pageable pageable);

    Page<ImportacionEntity> findAllByOrderByCreadoEnDescIdDesc(Pageable pageable);
}
