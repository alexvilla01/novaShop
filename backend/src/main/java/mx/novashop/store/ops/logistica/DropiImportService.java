package mx.novashop.store.ops.logistica;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import mx.novashop.store.ops.pedido.domain.Canal;
import mx.novashop.store.ops.pedido.domain.EstadoLogistico;
import mx.novashop.store.ops.pedido.domain.PedidoEntity;
import mx.novashop.store.ops.pedido.repo.PedidoRepository;
import mx.novashop.store.ops.shared.ArchivoImportado;
import mx.novashop.store.ops.shared.ImportacionEntity;
import mx.novashop.store.ops.shared.ImportacionRepository;
import mx.novashop.store.ops.shared.OpsProperties;
import mx.novashop.store.ops.shared.ResumenImportacion;
import mx.novashop.store.ops.shared.ResumenImportacion.Problema;
import mx.novashop.store.ops.shared.TelefonoColombia;
import mx.novashop.store.ops.shared.TipoImportacion;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Aplica el estado logístico informado por Dropi a los pedidos (FR-011, FR-012, research R-006).
 * Cada fila fija el estado final (no suma): reimportar el mismo archivo da el mismo resultado.
 */
@Service
public class DropiImportService {

    /** Días de tolerancia al emparejar por teléfono + fecha. */
    static final int DIAS_TOLERANCIA = 2;

    private final PedidoRepository pedidoRepository;
    private final ImportacionRepository importacionRepository;
    private final LogisticsStatusSource fuente;
    private final Clock clock;
    private final ZoneId zona;

    public DropiImportService(
        PedidoRepository pedidoRepository,
        ImportacionRepository importacionRepository,
        OpsProperties props,
        Clock clock
    ) {
        this.pedidoRepository = pedidoRepository;
        this.importacionRepository = importacionRepository;
        this.fuente = new DropiCsvSource(new DropiColumnProfile(props.dropi()), new EstadoDropiMapper(props.dropi()));
        this.clock = clock;
        this.zona = props.zoneId();
    }

    @Transactional
    public ResumenImportacion importar(String nombreArchivo, byte[] contenido, String usuario) {
        ArchivoImportado archivo = ArchivoImportado.de(nombreArchivo, contenido);
        List<FilaLogistica> filas = fuente.leer(archivo.texto());
        OffsetDateTime ahora = OffsetDateTime.now(clock);

        int ok = 0;
        int sinCoincidencia = 0;
        int errores = 0;
        List<Problema> problemas = new ArrayList<>();
        for (FilaLogistica fila : filas) {
            String referencia = referencia(fila);
            if (fila.error() != null) {
                errores++;
                problemas.add(new Problema(fila.fila(), referencia, fila.error()));
                continue;
            }
            if (fila.estado() == null) {
                errores++;
                problemas.add(new Problema(fila.fila(), referencia,
                    "Estado de Dropi sin mapear: \"" + fila.estadoTexto() + "\""));
                continue;
            }
            Coincidencia c = emparejar(fila);
            if (c == null) {
                sinCoincidencia++;
                problemas.add(new Problema(fila.fila(), referencia, "Sin pedido que coincida en el panel"));
                continue;
            }
            PedidoEntity pedido = c.pedido();
            if (pedido.getEstadoLogistico().esFinal() && pedido.getEstadoLogistico() != fila.estado()) {
                errores++;
                problemas.add(new Problema(fila.fila(), pedido.getNumero(),
                    "El pedido ya está " + nombre(pedido.getEstadoLogistico()) + " y Dropi informa "
                        + nombre(fila.estado()) + "; no se cambia"));
                continue;
            }
            aplicar(pedido, fila, ahora);
            if (c.aproximada()) {
                pedido.setRevisionManual(true);
                problemas.add(new Problema(fila.fila(), pedido.getNumero(),
                    "Coincidencia aproximada por teléfono y fecha: revisar"));
            }
            ok++;
        }

        ImportacionEntity registro = new ImportacionEntity(TipoImportacion.DROPI, archivo.nombre(), archivo.sha256(),
            usuario, ahora);
        registro.resumen(filas.size(), ok, sinCoincidencia, errores, ResumenImportacion.detalle(problemas));
        ImportacionEntity guardado = importacionRepository.save(registro);
        return new ResumenImportacion(guardado.getId(), TipoImportacion.DROPI, filas.size(), ok, sinCoincidencia,
            errores, problemas.stream().limit(ResumenImportacion.MAX_PROBLEMAS).toList());
    }

    private void aplicar(PedidoEntity pedido, FilaLogistica fila, OffsetDateTime ahora) {
        pedido.setEstadoLogistico(fila.estado());
        if (fila.guia() != null) {
            pedido.setGuia(fila.guia().length() > 60 ? fila.guia().substring(0, 60) : fila.guia());
        }
        if (fila.fleteCop() != null) {
            pedido.setFleteCop(fila.fleteCop());
        }
        if (fila.fleteDevolucionCop() != null) {
            pedido.setFleteDevolucionCop(fila.fleteDevolucionCop());
        }
        pedido.setActualizadoEn(ahora);
    }

    private record Coincidencia(PedidoEntity pedido, boolean aproximada) {
    }

    /** Por número de pedido de Shopify; si no, por teléfono + fecha ±2 días (solo si hay uno). */
    private Coincidencia emparejar(FilaLogistica fila) {
        if (fila.numero() != null) {
            Optional<PedidoEntity> exacto = porNumero(fila.numero());
            if (exacto.isPresent()) {
                return new Coincidencia(exacto.get(), false);
            }
        }
        if (fila.telefono() == null || fila.fecha() == null) {
            return null;
        }
        Optional<String> telefono = TelefonoColombia.normalizar(fila.telefono());
        if (telefono.isEmpty()) {
            return null;
        }
        OffsetDateTime desde = fila.fecha().minusDays(DIAS_TOLERANCIA).atStartOfDay(zona).toOffsetDateTime();
        OffsetDateTime hasta = fila.fecha().plusDays(DIAS_TOLERANCIA + 1L).atStartOfDay(zona).toOffsetDateTime();
        List<PedidoEntity> candidatos = pedidoRepository.findPorTelefonoEntre(telefono.get(), desde, hasta);
        return candidatos.size() == 1 ? new Coincidencia(candidatos.get(0), true) : null;
    }

    private Optional<PedidoEntity> porNumero(String numero) {
        String limpio = numero.replace(" ", "");
        String conNumeral = limpio.startsWith("#") ? limpio : "#" + limpio;
        Optional<PedidoEntity> p = pedidoRepository.findFirstByCanalAndNumero(Canal.SHOPIFY, conNumeral);
        return p.isPresent() ? p : pedidoRepository.findFirstByCanalAndNumero(Canal.SHOPIFY, limpio);
    }

    /** Número de pedido o guía de la fila; nunca nombre ni teléfono. */
    private static String referencia(FilaLogistica fila) {
        if (fila.numero() != null) {
            return fila.numero();
        }
        if (fila.guia() != null) {
            return "Guía " + fila.guia();
        }
        return "—";
    }

    private static String nombre(EstadoLogistico estado) {
        return estado.name().toLowerCase(Locale.ROOT).replace('_', ' ');
    }
}
