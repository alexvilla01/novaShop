package mx.novashop.store.ops.pedido.repo;

import java.util.List;
import mx.novashop.store.ops.pedido.domain.EventoConfirmacionEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EventoConfirmacionRepository extends JpaRepository<EventoConfirmacionEntity, Long> {

    List<EventoConfirmacionEntity> findByPedidoIdOrderByCreadoEnAsc(Long pedidoId);
}
