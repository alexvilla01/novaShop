package mx.novashop.store.ops.pedido.app;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import mx.novashop.store.ops.pedido.domain.Canal;
import mx.novashop.store.ops.pedido.domain.EstadoConfirmacion;
import mx.novashop.store.ops.pedido.domain.EstadoLogistico;
import mx.novashop.store.ops.pedido.domain.EventoConfirmacionEntity;
import mx.novashop.store.ops.pedido.domain.MotivoCancelacion;
import mx.novashop.store.ops.pedido.domain.PedidoEntity;
import mx.novashop.store.ops.pedido.domain.PedidoLineaEntity;
import mx.novashop.store.ops.pedido.domain.ResultadoConfirmacion;
import mx.novashop.store.ops.pedido.repo.EventoConfirmacionRepository;
import mx.novashop.store.ops.pedido.repo.PedidoRepository;
import mx.novashop.store.ops.shared.TelefonoColombia;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Upsert idempotente de pedidos por (canal, externo_id) (FR-003). Fija el estado inicial de
 * confirmación, reabre pedidos editados en origen y congela costos al crear (FR-014).
 */
@Service
public class PedidoUpsertService {

    /** Usuario con el que se registran los eventos originados por el sistema de origen. */
    public static final String USUARIO_SISTEMA = "sistema";

    public enum Resultado { NUEVO, ACTUALIZADO }

    private final PedidoRepository pedidoRepository;
    private final EventoConfirmacionRepository eventoRepository;
    private final CostoLookup costoLookup;
    private final Clock clock;

    public PedidoUpsertService(
        PedidoRepository pedidoRepository,
        EventoConfirmacionRepository eventoRepository,
        CostoLookup costoLookup,
        Clock clock
    ) {
        this.pedidoRepository = pedidoRepository;
        this.eventoRepository = eventoRepository;
        this.costoLookup = costoLookup;
        this.clock = clock;
    }

    @Transactional
    public Resultado upsert(PedidoUpsert datos) {
        OffsetDateTime ahora = OffsetDateTime.now(clock);
        Optional<PedidoEntity> existente =
            pedidoRepository.findByCanalAndExternoId(datos.canal(), datos.externoId());
        if (existente.isEmpty()) {
            crear(datos, ahora);
            return Resultado.NUEVO;
        }
        actualizar(existente.get(), datos, ahora);
        return Resultado.ACTUALIZADO;
    }

    private void crear(PedidoUpsert datos, OffsetDateTime ahora) {
        PedidoEntity pedido = new PedidoEntity();
        pedido.setCanal(datos.canal());
        pedido.setExternoId(datos.externoId());
        pedido.setCreadoEn(datos.creadoEn());
        pedido.setContraEntrega(datos.contraEntrega());
        copiarDatos(pedido, datos);
        pedido.setEstadoLogistico(EstadoLogistico.SIN_DESPACHAR);
        pedido.setIntentosContacto(0);
        pedido.setEstadoConfirmacion(datos.contraEntrega()
            ? EstadoConfirmacion.PENDIENTE
            : EstadoConfirmacion.NO_REQUIERE);

        LocalDate fecha = datos.creadoEn().atZoneSameInstant(clock.getZone()).toLocalDate();
        pedido.setComisionCop(datos.contraEntrega() ? costoLookup.comision(datos.totalCop(), fecha) : 0L);
        if (datos.canal() == Canal.SHOPIFY) {
            pedido.setFleteCop(costoLookup.fleteDefecto(fecha));
            pedido.setFleteDevolucionCop(costoLookup.fleteDevolucionDefecto(fecha));
        }
        pedido.reemplazarLineas(lineasConCosto(datos.lineas()));
        pedido.setActualizadoEn(ahora);

        if (datos.canceladoEnOrigen()) {
            pedido.cancelar(MotivoCancelacion.OTRO);
        }
        PedidoEntity guardado = pedidoRepository.save(pedido);
        if (datos.canceladoEnOrigen()) {
            registrarEvento(guardado, ResultadoConfirmacion.CANCELADO, MotivoCancelacion.OTRO,
                "Cancelado en el origen", ahora);
        }
    }

    private void actualizar(PedidoEntity pedido, PedidoUpsert datos, OffsetDateTime ahora) {
        boolean cambioMaterial = !Objects.equals(pedido.getDireccion(), datos.direccion())
            || !Objects.equals(pedido.getCiudad(), datos.ciudad())
            || !mismasLineas(pedido.getLineas(), datos.lineas());

        copiarDatos(pedido, datos);
        if (!mismasLineas(pedido.getLineas(), datos.lineas())) {
            pedido.reemplazarLineas(lineasConCosto(datos.lineas()));
        }
        pedido.setActualizadoEn(ahora);

        if (datos.canceladoEnOrigen()) {
            if (pedido.getEstadoConfirmacion() != EstadoConfirmacion.CANCELADO) {
                pedido.cancelar(MotivoCancelacion.OTRO);
                registrarEvento(pedido, ResultadoConfirmacion.CANCELADO, MotivoCancelacion.OTRO,
                    "Cancelado en el origen", ahora);
            }
            return;
        }
        boolean reabrible = pedido.getEstadoConfirmacion() == EstadoConfirmacion.CONFIRMADO
            || pedido.getEstadoConfirmacion() == EstadoConfirmacion.NO_CONTESTA;
        if (cambioMaterial && reabrible && pedido.getEstadoLogistico() == EstadoLogistico.SIN_DESPACHAR) {
            pedido.reabrir();
            registrarEvento(pedido, ResultadoConfirmacion.REABIERTO, null,
                "El pedido cambió en el origen (productos o dirección)", ahora);
        }
    }

    /** Campos que siempre reflejan el último dato del origen. */
    private void copiarDatos(PedidoEntity pedido, PedidoUpsert datos) {
        pedido.setNumero(datos.numero());
        pedido.setClienteNombre(datos.clienteNombre());
        pedido.setTelefonoOriginal(datos.telefonoOriginal());
        Optional<String> telefono = TelefonoColombia.normalizar(datos.telefonoOriginal());
        pedido.setClienteTelefono(telefono.orElse(null));
        pedido.setRevisionManual(datos.contraEntrega() && telefono.isEmpty());
        pedido.setCiudad(datos.ciudad());
        pedido.setDepartamento(datos.departamento());
        pedido.setDireccion(datos.direccion());
        pedido.setTotalCop(datos.totalCop());
        PedidoUpsert.Atribucion a = datos.atribucion() == null
            ? PedidoUpsert.Atribucion.VACIA
            : datos.atribucion();
        pedido.setUtmSource(a.utmSource());
        pedido.setUtmMedium(a.utmMedium());
        pedido.setCampanaId(a.campanaId());
        pedido.setConjuntoId(a.conjuntoId());
        pedido.setAnuncioId(a.anuncioId());
        pedido.setFbclid(a.fbclid());
    }

    private List<PedidoLineaEntity> lineasConCosto(List<PedidoUpsert.Linea> lineas) {
        return lineas.stream().map(l -> {
            PedidoLineaEntity linea = new PedidoLineaEntity(l.clave(), l.nombre(), l.cantidad(), l.precioUnitarioCop());
            if (l.clave() != null) {
                CostoLookup.CostoLinea costo = costoLookup.linea(l.clave(), l.nombre());
                linea.setCostoUnitarioCop(costo.costoUnitarioCop());
                linea.setProductoCostoId(costo.productoCostoId());
            }
            return linea;
        }).toList();
    }

    private static boolean mismasLineas(List<PedidoLineaEntity> actuales, List<PedidoUpsert.Linea> nuevas) {
        if (actuales.size() != nuevas.size()) {
            return false;
        }
        for (int i = 0; i < actuales.size(); i++) {
            PedidoLineaEntity a = actuales.get(i);
            PedidoUpsert.Linea n = nuevas.get(i);
            if (!Objects.equals(a.getSku(), n.clave())
                || a.getCantidad() != n.cantidad()
                || a.getPrecioUnitarioCop() != n.precioUnitarioCop()) {
                return false;
            }
        }
        return true;
    }

    private void registrarEvento(
        PedidoEntity pedido,
        ResultadoConfirmacion resultado,
        MotivoCancelacion motivo,
        String nota,
        OffsetDateTime ahora
    ) {
        eventoRepository.save(new EventoConfirmacionEntity(
            pedido.getId(), resultado, motivo, nota, USUARIO_SISTEMA, ahora));
    }
}
