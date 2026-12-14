package mx.novashop.store.ops.revision;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import mx.novashop.store.ops.pedido.domain.PedidoEntity;
import mx.novashop.store.ops.pedido.repo.PedidoRepository;
import mx.novashop.store.ops.reporte.Agrupacion;
import mx.novashop.store.ops.reporte.Reporte;
import mx.novashop.store.ops.reporte.Reporte.FilaReporte;
import mx.novashop.store.ops.reporte.ReporteService;
import mx.novashop.store.ops.shared.OpsProperties;
import mx.novashop.store.ops.shared.PesosCop;
import mx.novashop.store.ops.shared.Textos;
import mx.novashop.store.shared.ConflictException;
import mx.novashop.store.shared.InvalidRequestException;
import mx.novashop.store.shared.ResourceNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Revisión diaria (FR-021, FR-022, research R-009): para cada anuncio con gasto en los últimos
 * {@code ventanaDias} días completos sugiere Pausar, Mantener, Escalar o Datos insuficientes.
 * Solo son sugerencias: el panel nunca pausa ni modifica anuncios en Meta (FR-023).
 *
 * <p>Como la entrega tarda días, la regla usa el ROAS <em>estimado</em>: al ingreso entregado suma
 * el valor de los pedidos confirmados aún sin entregar por la tasa de entrega esperada. El ROAS real
 * se guarda aparte.
 */
@Service
public class RevisionService {

    /** Días de historia para la tasa de entrega cuando no está configurada. */
    static final int DIAS_HISTORICO = 30;

    private final ReporteService reporteService;
    private final PedidoRepository pedidoRepository;
    private final SugerenciaRepository sugerencias;
    private final UmbralRevisionRepository umbrales;
    private final Clock clock;
    private final ZoneId zona;

    public RevisionService(
        ReporteService reporteService,
        PedidoRepository pedidoRepository,
        SugerenciaRepository sugerencias,
        UmbralRevisionRepository umbrales,
        OpsProperties props,
        Clock clock
    ) {
        this.reporteService = reporteService;
        this.pedidoRepository = pedidoRepository;
        this.sugerencias = sugerencias;
        this.umbrales = umbrales;
        this.clock = clock;
        this.zona = props.zoneId();
    }

    public record Revision(LocalDate fecha, OffsetDateTime generadaEn, UmbralRevisionEntity umbrales,
                           List<SugerenciaEntity> sugerencias) {
    }

    @Transactional(readOnly = true)
    public Revision consultar(LocalDate fecha) {
        LocalDate dia = fecha == null ? LocalDate.now(clock.withZone(zona)) : fecha;
        List<SugerenciaEntity> lista = ordenar(sugerencias.findByFecha(dia));
        OffsetDateTime generada = lista.stream()
            .map(SugerenciaEntity::getGeneradaEn)
            .filter(java.util.Objects::nonNull)
            .max(Comparator.naturalOrder())
            .orElse(null);
        return new Revision(dia, generada, umbrales(), lista);
    }

    /** Calcula la revisión de hoy. Las sugerencias ya decididas no se tocan. */
    @Transactional
    public Revision recalcular() {
        return recalcular(LocalDate.now(clock.withZone(zona)));
    }

    @Transactional
    public Revision recalcular(LocalDate fecha) {
        UmbralRevisionEntity u = umbrales();
        OffsetDateTime ahora = OffsetDateTime.now(clock);
        LocalDate desde = fecha.minusDays(u.getVentanaDias());
        LocalDate hasta = fecha.minusDays(1);
        Reporte reporte = reporteService.generar(desde, hasta, Agrupacion.ANUNCIO, null);
        Map<String, Pendiente> pendientes = pendientesPorAnuncio(desde, hasta);
        Double tasa = tasaEntrega(u, fecha);

        for (FilaReporte fila : reporte.filas()) {
            if (fila.gastoCop() <= 0 || fila.clave().startsWith("sin-")) {
                continue;
            }
            SugerenciaEntity s = sugerencias.findByFechaAndAnuncioId(fecha, fila.clave())
                .orElseGet(() -> new SugerenciaEntity(fecha, fila.clave()));
            if (s.getDecision() != Decision.PENDIENTE) {
                continue;
            }
            s.aplicar(calcular(fila, pendientes.getOrDefault(fila.clave(), Pendiente.CERO), tasa, u), ahora);
            sugerencias.save(s);
        }
        sugerencias.flush();
        return consultar(fecha);
    }

    /** Pedidos confirmados (o pagados) que aún no se entregan ni devuelven. */
    record Pendiente(int pedidos, long valorCop) {
        static final Pendiente CERO = new Pendiente(0, 0L);
    }

    private Map<String, Pendiente> pendientesPorAnuncio(LocalDate desde, LocalDate hasta) {
        OffsetDateTime inicio = desde.atStartOfDay(zona).toOffsetDateTime();
        OffsetDateTime fin = hasta.plusDays(1).atStartOfDay(zona).toOffsetDateTime();
        Map<String, Pendiente> mapa = new HashMap<>();
        for (PedidoEntity p : pedidoRepository.findConLineasEntre(inicio, fin)) {
            if (p.getAnuncioId() == null || !p.getEstadoConfirmacion().listoParaDespacho()
                || p.getEstadoLogistico().esFinal()) {
                continue;
            }
            mapa.merge(p.getAnuncioId(), new Pendiente(1, p.getTotalCop()),
                (a, b) -> new Pendiente(a.pedidos() + b.pedidos(), a.valorCop() + b.valorCop()));
        }
        return mapa;
    }

    /** Tasa de entrega 0–1: la configurada o la de los últimos 30 días; null si no hay historia. */
    private Double tasaEntrega(UmbralRevisionEntity u, LocalDate fecha) {
        if (u.getTasaEntregaEsperada() != null) {
            return u.getTasaEntregaEsperada().doubleValue() / 100.0;
        }
        Reporte historia = reporteService.generar(fecha.minusDays(DIAS_HISTORICO), fecha.minusDays(1),
            Agrupacion.CANAL, null);
        return historia.total().tasaEntrega();
    }

    SugerenciaEntity.Calculo calcular(FilaReporte f, Pendiente pendiente, Double tasa, UmbralRevisionEntity u) {
        long gasto = f.gastoCop();
        double tasaUsada = tasa == null ? 0.0 : tasa;
        double ingresoEstimado = f.ingresoEntregadoCop() + pendiente.valorCop() * tasaUsada;
        double entregadosEstimados = f.entregados() + pendiente.pedidos() * tasaUsada;
        BigDecimal roasReal = escala(f.roasReal());
        BigDecimal roasEstimado = escala(ingresoEstimado / gasto);
        Long cpaEstimado = entregadosEstimados > 0 ? Math.round(gasto / entregadosEstimados) : null;

        TipoSugerencia tipo;
        String razon;
        String dias = u.getVentanaDias() == 1 ? "el último día" : "los últimos " + u.getVentanaDias() + " días";
        String base = PesosCop.formato(gasto) + " de gasto en " + dias;
        String cifras = "ROAS estimado " + decimal(roasEstimado) + " (real " + decimal(roasReal) + ")";
        if (gasto < u.getGastoMinimoCop()) {
            tipo = TipoSugerencia.DATOS_INSUFICIENTES;
            razon = base + ", por debajo del mínimo de " + PesosCop.formato(u.getGastoMinimoCop())
                + " para juzgar. " + cifras + ".";
        } else if (roasEstimado.compareTo(u.getRoasMinimo()) < 0) {
            tipo = TipoSugerencia.PAUSAR;
            razon = cifras + " por debajo del mínimo " + decimal(u.getRoasMinimo()) + " con " + base + ".";
        } else if (u.getCpaMaximoCop() != null && (cpaEstimado == null || cpaEstimado > u.getCpaMaximoCop())) {
            tipo = TipoSugerencia.PAUSAR;
            razon = "CPA estimado " + (cpaEstimado == null ? "sin entregas" : PesosCop.formato(cpaEstimado))
                + " por encima del máximo " + PesosCop.formato(u.getCpaMaximoCop()) + " con " + base + ".";
        } else if (roasEstimado.compareTo(u.getRoasEscalar()) >= 0) {
            tipo = TipoSugerencia.ESCALAR;
            razon = cifras + " igual o superior a " + decimal(u.getRoasEscalar()) + " con " + base + ".";
        } else {
            tipo = TipoSugerencia.MANTENER;
            razon = cifras + " entre " + decimal(u.getRoasMinimo()) + " y " + decimal(u.getRoasEscalar())
                + " con " + base + ".";
        }
        if (pendiente.pedidos() > 0) {
            razon += tasa == null
                ? " " + pendiente.pedidos() + " pedidos sin entregar no cuentan: aún no hay historial de entregas."
                : " Incluye " + pendiente.pedidos() + " pedidos sin entregar al " + Math.round(tasaUsada * 100)
                    + " % de entrega esperada.";
        }
        return new SugerenciaEntity.Calculo(tipo, gasto, f.pedidos(), f.confirmados(), f.entregados(),
            f.devueltos(), f.enCurso(), f.ingresoEntregadoCop(), roasReal, roasEstimado, f.cpaEntregadoCop(), razon);
    }

    @Transactional
    public SugerenciaEntity decidir(Long id, String decisionTexto, String usuario) {
        Decision decision;
        try {
            decision = Decision.valueOf(decisionTexto == null ? "" : decisionTexto.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            decision = null;
        }
        if (decision == null || decision == Decision.PENDIENTE) {
            throw new InvalidRequestException("La decisión debe ser ACEPTADA o DESCARTADA.");
        }
        SugerenciaEntity s = sugerencias.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("La sugerencia no existe."));
        if (s.getDecision() != Decision.PENDIENTE) {
            throw new ConflictException("Sugerencia ya decidida",
                "Esta sugerencia ya fue " + s.getDecision().name().toLowerCase(Locale.ROOT) + ".");
        }
        String quien = Textos.limpio(usuario, 60);
        s.decidir(decision, quien == null ? "admin" : quien, OffsetDateTime.now(clock));
        return s;
    }

    @Transactional(readOnly = true)
    public UmbralRevisionEntity umbrales() {
        return umbrales.findById(UmbralRevisionEntity.ID)
            .orElseThrow(() -> new IllegalStateException("Falta la fila de umbrales de revisión"));
    }

    @Transactional
    public UmbralRevisionEntity actualizarUmbrales(BigDecimal roasMinimo, BigDecimal roasEscalar, Long cpaMaximoCop,
                                                   Long gastoMinimoCop, Integer ventanaDias,
                                                   BigDecimal tasaEntregaEsperada, String usuario) {
        if (roasMinimo == null || roasEscalar == null || gastoMinimoCop == null || ventanaDias == null) {
            throw new InvalidRequestException("Completa ROAS mínimo, ROAS para escalar, gasto mínimo y días de ventana.");
        }
        if (roasMinimo.signum() < 0 || roasMinimo.compareTo(BigDecimal.valueOf(9999)) > 0) {
            throw new InvalidRequestException("El ROAS mínimo debe estar entre 0 y 9999.");
        }
        if (roasEscalar.compareTo(roasMinimo) <= 0 || roasEscalar.compareTo(BigDecimal.valueOf(9999)) > 0) {
            throw new InvalidRequestException("El ROAS para escalar debe ser mayor que el ROAS mínimo.");
        }
        if (gastoMinimoCop < 0 || (cpaMaximoCop != null && cpaMaximoCop < 0)) {
            throw new InvalidRequestException("Los montos no pueden ser negativos.");
        }
        if (ventanaDias < 1 || ventanaDias > 30) {
            throw new InvalidRequestException("La ventana debe estar entre 1 y 30 días.");
        }
        if (tasaEntregaEsperada != null
            && (tasaEntregaEsperada.signum() < 0 || tasaEntregaEsperada.compareTo(BigDecimal.valueOf(100)) > 0)) {
            throw new InvalidRequestException("La tasa de entrega esperada debe estar entre 0 y 100 %.");
        }
        UmbralRevisionEntity u = umbrales();
        String quien = Textos.limpio(usuario, 60);
        u.actualizar(roasMinimo.setScale(2, RoundingMode.HALF_UP), roasEscalar.setScale(2, RoundingMode.HALF_UP),
            cpaMaximoCop, gastoMinimoCop, ventanaDias,
            tasaEntregaEsperada == null ? null : tasaEntregaEsperada.setScale(2, RoundingMode.HALF_UP),
            quien == null ? "admin" : quien, OffsetDateTime.now(clock));
        return u;
    }

    private static List<SugerenciaEntity> ordenar(List<SugerenciaEntity> lista) {
        return lista.stream()
            .sorted(Comparator.comparingInt((SugerenciaEntity s) -> prioridad(s.getTipo()))
                .thenComparing(SugerenciaEntity::getGastoCop, Comparator.reverseOrder()))
            .toList();
    }

    /** Orden de presentación: primero lo que pide acción. */
    private static int prioridad(TipoSugerencia tipo) {
        return switch (tipo) {
            case PAUSAR -> 0;
            case ESCALAR -> 1;
            case MANTENER -> 2;
            case DATOS_INSUFICIENTES -> 3;
        };
    }

    private static BigDecimal escala(Double valor) {
        return valor == null || valor.isNaN() || valor.isInfinite()
            ? null
            : BigDecimal.valueOf(valor).setScale(2, RoundingMode.HALF_UP);
    }

    private static String decimal(BigDecimal valor) {
        return valor == null ? "—" : valor.setScale(2, RoundingMode.HALF_UP).toPlainString().replace('.', ',');
    }
}
