package mx.novashop.store.ops.pedido.app;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import mx.novashop.store.ops.pedido.domain.Canal;
import mx.novashop.store.ops.pedido.domain.EstadoConfirmacion;
import mx.novashop.store.ops.pedido.domain.EstadoLogistico;
import mx.novashop.store.ops.pedido.domain.EventoConfirmacionEntity;
import mx.novashop.store.ops.pedido.domain.MotivoCancelacion;
import mx.novashop.store.ops.pedido.domain.PedidoEntity;
import mx.novashop.store.ops.pedido.domain.ResultadoConfirmacion;
import mx.novashop.store.ops.pedido.repo.EventoConfirmacionRepository;
import mx.novashop.store.ops.pedido.repo.PedidoRepository;
import mx.novashop.store.ops.shared.OpsProperties;
import mx.novashop.store.ops.shared.Textos;
import mx.novashop.store.shared.ConflictException;
import mx.novashop.store.shared.InvalidRequestException;
import mx.novashop.store.shared.ResourceNotFoundException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Cola de confirmación, consultas y cambios de estado de pedidos (US1, FR-006 a FR-010). */
@Service
public class ConfirmacionService {

    public static final String LISTO_DESPACHO = "LISTO_DESPACHO";
    private static final String NO_ENCONTRADO = "El pedido no existe.";
    private static final OffsetDateTime DESDE_SIEMPRE = OffsetDateTime.parse("2000-01-01T00:00:00Z");
    private static final OffsetDateTime HASTA_SIEMPRE = OffsetDateTime.parse("2100-01-01T00:00:00Z");

    private final PedidoRepository pedidoRepository;
    private final EventoConfirmacionRepository eventoRepository;
    private final OpsProperties props;
    private final Clock clock;

    public ConfirmacionService(
        PedidoRepository pedidoRepository,
        EventoConfirmacionRepository eventoRepository,
        OpsProperties props,
        Clock clock
    ) {
        this.pedidoRepository = pedidoRepository;
        this.eventoRepository = eventoRepository;
        this.props = props;
        this.clock = clock;
    }

    /** Filtros del listado; todos opcionales. */
    public record Filtro(
        String estadoConfirmacion,
        String estadoLogistico,
        String canal,
        LocalDate desde,
        LocalDate hasta,
        String q
    ) {
    }

    public record Detalle(PedidoEntity pedido, List<EventoConfirmacionEntity> eventos) {
    }

    @Transactional(readOnly = true)
    public List<PedidoEntity> cola() {
        List<PedidoEntity> cola = pedidoRepository.findCola(OffsetDateTime.now(clock));
        cola.forEach(p -> p.getLineas().size());
        return cola;
    }

    @Transactional(readOnly = true)
    public Page<PedidoEntity> buscar(Filtro f, int page, int size) {
        List<EstadoConfirmacion> confirmacion;
        List<EstadoLogistico> logistica;
        if (LISTO_DESPACHO.equalsIgnoreCase(blank(f.estadoConfirmacion()))) {
            confirmacion = List.of(EstadoConfirmacion.CONFIRMADO, EstadoConfirmacion.NO_REQUIERE);
            logistica = List.of(EstadoLogistico.SIN_DESPACHAR);
        } else {
            confirmacion = blank(f.estadoConfirmacion()) == null
                ? Arrays.asList(EstadoConfirmacion.values())
                : List.of(enumValor(EstadoConfirmacion.class, f.estadoConfirmacion(), "estado de confirmación"));
            logistica = blank(f.estadoLogistico()) == null
                ? Arrays.asList(EstadoLogistico.values())
                : List.of(enumValor(EstadoLogistico.class, f.estadoLogistico(), "estado logístico"));
        }
        if (LISTO_DESPACHO.equalsIgnoreCase(blank(f.estadoConfirmacion())) && blank(f.estadoLogistico()) != null) {
            logistica = List.of(enumValor(EstadoLogistico.class, f.estadoLogistico(), "estado logístico"));
        }
        Canal canal = blank(f.canal()) == null ? null : enumValor(Canal.class, f.canal(), "canal");
        ZoneId zona = clock.getZone();
        OffsetDateTime desde = f.desde() == null ? DESDE_SIEMPRE : f.desde().atStartOfDay(zona).toOffsetDateTime();
        OffsetDateTime hasta = f.hasta() == null
            ? HASTA_SIEMPRE
            : f.hasta().plusDays(1).atStartOfDay(zona).toOffsetDateTime();
        if (!desde.isBefore(hasta)) {
            throw new InvalidRequestException("El rango de fechas no es válido.");
        }
        String q = blank(f.q()) == null ? null : "%" + f.q().trim().toLowerCase(Locale.ROOT) + "%";
        Page<PedidoEntity> resultado = pedidoRepository.buscar(
            canal, confirmacion, logistica, desde, hasta, q,
            PageRequest.of(Math.max(0, page), Math.min(200, Math.max(1, size))));
        resultado.forEach(p -> p.getLineas().size());
        return resultado;
    }

    @Transactional(readOnly = true)
    public Detalle detalle(Long id) {
        PedidoEntity pedido = buscarPedido(id);
        pedido.getLineas().size();
        return new Detalle(pedido, eventoRepository.findByPedidoIdOrderByCreadoEnAsc(id));
    }

    @Transactional(readOnly = true)
    public String whatsappUrl(Long id) {
        PedidoEntity pedido = buscarPedido(id);
        pedido.getLineas().size();
        return WhatsappConfirmacionLink.url(pedido).orElseThrow(() -> new ConflictException(
            "Teléfono no válido",
            "El teléfono del cliente no es un celular colombiano válido. Revisa el pedido en Shopify."));
    }

    @Transactional
    public Detalle registrar(Long id, String resultadoTexto, String motivoTexto, String nota, String usuario) {
        PedidoEntity pedido = buscarPedido(id);
        ResultadoConfirmacion resultado = blank(resultadoTexto) == null
            ? null
            : enumValor(ResultadoConfirmacion.class, resultadoTexto, "resultado");
        if (resultado == null || resultado == ResultadoConfirmacion.REABIERTO) {
            throw new InvalidRequestException("El resultado debe ser CONFIRMADO, NO_CONTESTA o CANCELADO.");
        }
        MotivoCancelacion motivo = blank(motivoTexto) == null
            ? null
            : enumValor(MotivoCancelacion.class, motivoTexto, "motivo");
        if (resultado == ResultadoConfirmacion.CANCELADO && motivo == null) {
            throw new InvalidRequestException("Para cancelar un pedido elige el motivo.");
        }
        if (!pedido.admiteConfirmacion()) {
            throw new ConflictException("Pedido no editable",
                "Este pedido ya no admite cambios de confirmación (despachado, cancelado o sin confirmar).");
        }
        OffsetDateTime ahora = OffsetDateTime.now(clock);
        switch (resultado) {
            case CONFIRMADO -> pedido.confirmar();
            case NO_CONTESTA -> pedido.noContesta(
                ahora, props.confirm().maxIntentos(), props.confirm().reintentoHoras());
            case CANCELADO -> pedido.cancelar(motivo);
            default -> throw new InvalidRequestException("Resultado no admitido.");
        }
        pedido.setActualizadoEn(ahora);
        eventoRepository.save(new EventoConfirmacionEntity(
            pedido.getId(),
            resultado,
            resultado == ResultadoConfirmacion.CANCELADO ? motivo : null,
            Textos.limpio(nota, 500),
            usuario == null ? "admin" : Textos.limpio(usuario, 60),
            ahora));
        pedido.getLineas().size();
        return new Detalle(pedido, eventoRepository.findByPedidoIdOrderByCreadoEnAsc(id));
    }

    /** Ajuste manual puntual del estado logístico (no retrocede desde entregado/devuelto). */
    @Transactional
    public Detalle ajustarLogistica(Long id, String estadoTexto, String guia, Long flete, Long fleteDevolucion) {
        PedidoEntity pedido = buscarPedido(id);
        if (blank(estadoTexto) == null) {
            throw new InvalidRequestException("Indica el estado logístico.");
        }
        EstadoLogistico nuevo = enumValor(EstadoLogistico.class, estadoTexto, "estado logístico");
        if (pedido.getEstadoLogistico().esFinal() && nuevo != pedido.getEstadoLogistico()) {
            throw new ConflictException("Estado final",
                "El pedido ya está " + pedido.getEstadoLogistico().name().toLowerCase(Locale.ROOT)
                    + " y no puede cambiar de estado.");
        }
        if (nuevo != EstadoLogistico.SIN_DESPACHAR && !pedido.getEstadoConfirmacion().listoParaDespacho()) {
            throw new ConflictException("Pedido sin confirmar",
                "Solo se despachan pedidos confirmados o pagados por adelantado.");
        }
        if ((flete != null && flete < 0) || (fleteDevolucion != null && fleteDevolucion < 0)) {
            throw new InvalidRequestException("Los fletes no pueden ser negativos.");
        }
        pedido.setEstadoLogistico(nuevo);
        if (guia != null) {
            pedido.setGuia(Textos.limpio(guia, 60));
        }
        if (flete != null) {
            pedido.setFleteCop(flete);
        }
        if (fleteDevolucion != null) {
            pedido.setFleteDevolucionCop(fleteDevolucion);
        }
        pedido.setActualizadoEn(OffsetDateTime.now(clock));
        pedido.getLineas().size();
        return new Detalle(pedido, eventoRepository.findByPedidoIdOrderByCreadoEnAsc(id));
    }

    private PedidoEntity buscarPedido(Long id) {
        return pedidoRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException(NO_ENCONTRADO));
    }

    private static String blank(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static <E extends Enum<E>> E enumValor(Class<E> tipo, String valor, String campo) {
        try {
            return Enum.valueOf(tipo, valor.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new InvalidRequestException("Valor no válido para " + campo + ".");
        }
    }
}
