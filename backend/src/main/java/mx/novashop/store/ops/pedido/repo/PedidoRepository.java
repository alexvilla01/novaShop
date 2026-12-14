package mx.novashop.store.ops.pedido.repo;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import mx.novashop.store.ops.pedido.domain.Canal;
import mx.novashop.store.ops.pedido.domain.EstadoConfirmacion;
import mx.novashop.store.ops.pedido.domain.EstadoLogistico;
import mx.novashop.store.ops.pedido.domain.PedidoEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PedidoRepository extends JpaRepository<PedidoEntity, Long> {

    Optional<PedidoEntity> findByCanalAndExternoId(Canal canal, String externoId);

    /** Cola de confirmación: pendientes y "no contesta" cuyo reintento ya venció, por antigüedad. */
    @Query("""
        select p from PedidoEntity p
        where p.estadoConfirmacion = mx.novashop.store.ops.pedido.domain.EstadoConfirmacion.PENDIENTE
           or (p.estadoConfirmacion = mx.novashop.store.ops.pedido.domain.EstadoConfirmacion.NO_CONTESTA
               and p.proximoReintento <= :ahora)
        order by p.creadoEn asc
        """)
    List<PedidoEntity> findCola(@Param("ahora") OffsetDateTime ahora);

    @Query("""
        select p from PedidoEntity p
        where (:canal is null or p.canal = :canal)
          and p.estadoConfirmacion in :estadosConfirmacion
          and p.estadoLogistico in :estadosLogisticos
          and p.creadoEn >= :desde
          and p.creadoEn < :hasta
          and (:q is null
               or lower(p.numero) like :q
               or lower(p.clienteNombre) like :q
               or p.clienteTelefono like :q)
        order by p.creadoEn desc
        """)
    Page<PedidoEntity> buscar(
        @Param("canal") Canal canal,
        @Param("estadosConfirmacion") List<EstadoConfirmacion> estadosConfirmacion,
        @Param("estadosLogisticos") List<EstadoLogistico> estadosLogisticos,
        @Param("desde") OffsetDateTime desde,
        @Param("hasta") OffsetDateTime hasta,
        @Param("q") String q,
        Pageable pageable
    );

    /** Pedidos de un rango (para el reporte), con sus líneas. */
    @Query("""
        select distinct p from PedidoEntity p
        left join fetch p.lineas
        where p.creadoEn >= :desde and p.creadoEn < :hasta
        """)
    List<PedidoEntity> findConLineasEntre(
        @Param("desde") OffsetDateTime desde,
        @Param("hasta") OffsetDateTime hasta
    );

    Optional<PedidoEntity> findFirstByCanalAndNumero(Canal canal, String numero);

    /** Respaldo de la importación de Dropi: pedidos de un teléfono normalizado en un rango. */
    @Query("""
        select p from PedidoEntity p
        where p.clienteTelefono = :telefono and p.creadoEn >= :desde and p.creadoEn < :hasta
        """)
    List<PedidoEntity> findPorTelefonoEntre(
        @Param("telefono") String telefono,
        @Param("desde") OffsetDateTime desde,
        @Param("hasta") OffsetDateTime hasta
    );

    /** Completa el costo de las líneas que estaban "Costo pendiente" para un producto. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
        update PedidoLineaEntity l set l.costoUnitarioCop = :costo
        where l.productoCostoId = :productoCostoId and l.costoUnitarioCop is null
        """)
    int completarCostoPendiente(@Param("productoCostoId") Long productoCostoId, @Param("costo") Long costo);
}
