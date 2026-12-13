package mx.novashop.store.ops.reporte;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import mx.novashop.store.ops.pedido.domain.Canal;
import mx.novashop.store.ops.pedido.domain.EstadoLogistico;
import mx.novashop.store.ops.pedido.domain.PedidoEntity;
import mx.novashop.store.ops.pedido.domain.PedidoLineaEntity;
import mx.novashop.store.ops.pedido.repo.PedidoRepository;
import mx.novashop.store.ops.reporte.GastoConsulta.AnuncioConocido;
import mx.novashop.store.ops.reporte.GastoConsulta.GastoAnuncio;
import mx.novashop.store.ops.reporte.Reporte.FilaReporte;
import mx.novashop.store.ops.shared.OpsProperties;
import mx.novashop.store.shared.InvalidRequestException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Rentabilidad real por producto, campaña, anuncio o canal (US2, FR-017 a FR-020).
 *
 * <p>Fórmulas (research R-008), por pedido creado en el rango (días en America/Bogota):
 * ingreso = total si está entregado; costo = proveedor × cantidad + flete + comisión si está
 * entregado, flete + flete de devolución si está devuelto, 0 en otro caso; los pedidos en curso
 * no suman ingreso ni costo. Por grupo: utilidad = ingreso − costo − gasto; ROAS real = ingreso ÷
 * gasto; CPA = gasto ÷ entregados; tasa de entrega = entregados ÷ (entregados + devueltos).
 *
 * <p>La agregación se hace en memoria sobre los pedidos del rango (como mucho unos miles), lo que
 * permite repartir montos por línea en la agrupación por producto sin perder pesos por redondeo.
 */
@Service
public class ReporteService {

    static final String SIN_ATRIBUCION = "sin-atribucion";
    static final String SIN_PEDIDOS = "sin-pedidos";
    static final int MAX_DIAS = 366;

    private final PedidoRepository pedidoRepository;
    private final GastoConsulta gastoConsulta;
    private final OpsProperties props;

    public ReporteService(PedidoRepository pedidoRepository, GastoConsulta gastoConsulta, OpsProperties props) {
        this.pedidoRepository = pedidoRepository;
        this.gastoConsulta = gastoConsulta;
        this.props = props;
    }

    @Transactional(readOnly = true)
    public Reporte generar(LocalDate desde, LocalDate hasta, Agrupacion agrupar, Canal canal) {
        validarRango(desde, hasta);
        OffsetDateTime inicio = desde.atStartOfDay(props.zoneId()).toOffsetDateTime();
        OffsetDateTime fin = hasta.plusDays(1).atStartOfDay(props.zoneId()).toOffsetDateTime();

        List<PedidoEntity> pedidos = pedidoRepository.findConLineasEntre(inicio, fin).stream()
            .filter(p -> canal == null || p.getCanal() == canal)
            .sorted(Comparator.comparing(PedidoEntity::getId))
            .toList();
        boolean conGasto = canal != Canal.TIENDA_PROPIA;
        List<GastoAnuncio> gastos = conGasto ? gastoConsulta.entre(desde, hasta) : List.of();
        Nombres nombres = new Nombres(gastoConsulta.anuncios());

        Map<String, Acumulado> grupos = new LinkedHashMap<>();
        Acumulado total = new Acumulado("total", "Total");
        for (PedidoEntity p : pedidos) {
            Montos m = Montos.de(p);
            total.sumarPedido(p, m.ingreso(), m.costo());
            if (agrupar == Agrupacion.PRODUCTO) {
                repartirPorProducto(grupos, p, m);
            } else {
                String clave = claveDe(agrupar, p);
                grupo(grupos, clave, nombres.de(agrupar, clave)).sumarPedido(p, m.ingreso(), m.costo());
            }
        }

        long gastoTotal = gastos.stream().mapToLong(GastoAnuncio::gastoCop).sum();
        total.gasto = gastoTotal;
        asignarGasto(grupos, agrupar, gastos, pedidos, nombres);

        List<FilaReporte> filas = grupos.values().stream()
            .sorted(Comparator
                .comparing((Acumulado a) -> a.clave.equals(SIN_ATRIBUCION) || a.clave.equals(SIN_PEDIDOS))
                .thenComparing(a -> -a.gasto)
                .thenComparing(a -> -a.pedidos.size())
                .thenComparing(a -> a.nombre))
            .map(Acumulado::fila)
            .toList();

        return new Reporte(desde, hasta, agrupar.parametro(), filas, total.fila(),
            advertencias(pedidos, gastos, desde, hasta, conGasto, total));
    }

    static void validarRango(LocalDate desde, LocalDate hasta) {
        if (desde == null || hasta == null) {
            throw new InvalidRequestException("Indica la fecha inicial y final del reporte.");
        }
        if (hasta.isBefore(desde)) {
            throw new InvalidRequestException("La fecha final no puede ser anterior a la inicial.");
        }
        if (ChronoUnit.DAYS.between(desde, hasta) + 1 > MAX_DIAS) {
            throw new InvalidRequestException("El rango máximo del reporte es de 366 días.");
        }
    }

    private static String claveDe(Agrupacion agrupar, PedidoEntity p) {
        return switch (agrupar) {
            case ANUNCIO -> p.getAnuncioId() != null ? p.getAnuncioId() : SIN_ATRIBUCION;
            case CAMPANA -> p.getCampanaId() != null ? p.getCampanaId() : SIN_ATRIBUCION;
            case CANAL -> p.getCanal().name();
            case PRODUCTO -> throw new IllegalStateException("producto se reparte por línea");
        };
    }

    private static Acumulado grupo(Map<String, Acumulado> grupos, String clave, String nombre) {
        return grupos.computeIfAbsent(clave, k -> new Acumulado(k, nombre));
    }

    /** Reparte ingreso y costos del pedido entre sus productos según el subtotal de cada línea. */
    private static void repartirPorProducto(Map<String, Acumulado> grupos, PedidoEntity p, Montos m) {
        List<PedidoLineaEntity> lineas = p.getLineas();
        if (lineas.isEmpty()) {
            grupo(grupos, "sin-productos", "Pedidos sin productos").sumarPedido(p, m.ingreso(), m.costo());
            return;
        }
        long[] pesos = lineas.stream().mapToLong(ReporteService::subtotal).toArray();
        long[] ingreso = repartir(m.ingreso(), pesos);
        long[] costoPedido = repartir(m.costoPedido(), pesos);
        for (int i = 0; i < lineas.size(); i++) {
            PedidoLineaEntity l = lineas.get(i);
            long costoLinea = costoPedido[i] + (m.cuentaProveedor() ? proveedor(l) : 0L);
            grupo(grupos, claveProducto(l), l.getNombre()).sumarPedido(p, ingreso[i], costoLinea);
        }
    }

    private void asignarGasto(
        Map<String, Acumulado> grupos,
        Agrupacion agrupar,
        List<GastoAnuncio> gastos,
        List<PedidoEntity> pedidos,
        Nombres nombres
    ) {
        if (gastos.isEmpty()) {
            return;
        }
        switch (agrupar) {
            case ANUNCIO -> gastos.forEach(g ->
                grupo(grupos, g.anuncioId(), nombres.de(Agrupacion.ANUNCIO, g.anuncioId())).gasto += g.gastoCop());
            case CAMPANA -> gastos.forEach(g -> {
                String clave = g.campanaId() != null ? g.campanaId() : SIN_ATRIBUCION;
                grupo(grupos, clave, nombres.de(Agrupacion.CAMPANA, clave)).gasto += g.gastoCop();
            });
            case CANAL -> grupo(grupos, Canal.SHOPIFY.name(), nombres.de(Agrupacion.CANAL, Canal.SHOPIFY.name())).gasto +=
                gastos.stream().mapToLong(GastoAnuncio::gastoCop).sum();
            case PRODUCTO -> asignarGastoPorProducto(grupos, gastos, pedidos);
        }
    }

    /**
     * El gasto de cada anuncio se reparte entre los productos de sus pedidos del rango (por
     * subtotal de línea). El gasto de anuncios sin pedidos queda en la fila "sin-pedidos".
     */
    private static void asignarGastoPorProducto(
        Map<String, Acumulado> grupos,
        List<GastoAnuncio> gastos,
        List<PedidoEntity> pedidos
    ) {
        Map<String, Long> gastoPorAnuncio = new LinkedHashMap<>();
        gastos.forEach(g -> gastoPorAnuncio.merge(g.anuncioId(), g.gastoCop(), Long::sum));

        Map<String, Map<String, Long>> pesoPorAnuncio = new HashMap<>();
        Map<String, String> nombreProducto = new HashMap<>();
        for (PedidoEntity p : pedidos) {
            if (p.getAnuncioId() == null) {
                continue;
            }
            for (PedidoLineaEntity l : p.getLineas()) {
                String clave = claveProducto(l);
                nombreProducto.putIfAbsent(clave, l.getNombre());
                pesoPorAnuncio.computeIfAbsent(p.getAnuncioId(), k -> new LinkedHashMap<>())
                    .merge(clave, subtotal(l), Long::sum);
            }
        }

        gastoPorAnuncio.forEach((anuncio, gasto) -> {
            Map<String, Long> pesos = pesoPorAnuncio.get(anuncio);
            if (pesos == null || pesos.isEmpty()) {
                grupo(grupos, SIN_PEDIDOS, "Anuncios sin pedidos en el rango").gasto += gasto;
                return;
            }
            List<String> claves = new ArrayList<>(pesos.keySet());
            long[] partes = repartir(gasto, claves.stream().mapToLong(pesos::get).toArray());
            for (int i = 0; i < claves.size(); i++) {
                grupo(grupos, claves.get(i), nombreProducto.get(claves.get(i))).gasto += partes[i];
            }
        });
    }

    private static List<String> advertencias(
        List<PedidoEntity> pedidos,
        List<GastoAnuncio> gastos,
        LocalDate desde,
        LocalDate hasta,
        boolean conGasto,
        Acumulado total
    ) {
        List<String> avisos = new ArrayList<>();

        Set<String> sinCosto = new TreeSet<>();
        pedidos.forEach(p -> p.getLineas().stream()
            .filter(l -> l.getCostoUnitarioCop() == null)
            .forEach(l -> sinCosto.add(claveProducto(l))));
        if (!sinCosto.isEmpty()) {
            avisos.add(sinCosto.size() == 1
                ? "1 producto sin costo registrado: la utilidad puede estar sobreestimada"
                : sinCosto.size() + " productos sin costo registrado: la utilidad puede estar sobreestimada");
        }

        if (conGasto) {
            if (gastos.isEmpty()) {
                avisos.add("Sin gasto publicitario cargado en el rango");
            } else {
                Set<LocalDate> conCarga = new HashSet<>();
                gastos.forEach(g -> conCarga.add(g.fecha()));
                List<LocalDate> faltan = desde.datesUntil(hasta.plusDays(1))
                    .filter(d -> !conCarga.contains(d))
                    .toList();
                if (faltan.size() == 1) {
                    avisos.add("Sin gasto cargado para " + faltan.get(0));
                } else if (faltan.size() > 1 && faltan.size() <= 5) {
                    avisos.add("Sin gasto cargado para " + String.join(", ", faltan.stream().map(LocalDate::toString).toList()));
                } else if (faltan.size() > 5) {
                    avisos.add("Sin gasto cargado para " + faltan.size() + " días del rango");
                }
            }
        }

        if (total.enCurso > 0) {
            avisos.add(total.enCurso == 1
                ? "1 pedido en curso: aún no suma ingreso ni costo"
                : total.enCurso + " pedidos en curso: aún no suman ingreso ni costo");
        }
        return avisos;
    }

    static String claveProducto(PedidoLineaEntity l) {
        return l.getSku() != null && !l.getSku().isBlank() ? l.getSku() : l.getNombre();
    }

    private static long subtotal(PedidoLineaEntity l) {
        return l.getPrecioUnitarioCop() * l.getCantidad();
    }

    private static long proveedor(PedidoLineaEntity l) {
        return l.getCostoUnitarioCop() == null ? 0L : l.getCostoUnitarioCop() * l.getCantidad();
    }

    /**
     * Reparte {@code monto} en proporción a {@code pesos} sin perder pesos por redondeo: la última
     * parte se lleva el residuo. Con pesos todos en cero reparte en partes iguales.
     */
    public static long[] repartir(long monto, long[] pesos) {
        long[] partes = new long[pesos.length];
        if (pesos.length == 0) {
            return partes;
        }
        long suma = 0;
        for (long w : pesos) {
            suma += w;
        }
        long asignado = 0;
        for (int i = 0; i < pesos.length - 1; i++) {
            partes[i] = suma == 0
                ? monto / pesos.length
                : Math.round((double) monto * pesos[i] / suma);
            asignado += partes[i];
        }
        partes[pesos.length - 1] = monto - asignado;
        return partes;
    }

    /** Montos del pedido según su estado logístico (R-008). */
    private record Montos(long ingreso, long costoPedido, boolean cuentaProveedor, long proveedor) {

        static Montos de(PedidoEntity p) {
            long flete = valor(p.getFleteCop());
            return switch (p.getEstadoLogistico()) {
                case ENTREGADO -> new Montos(p.getTotalCop(), flete + valor(p.getComisionCop()), true,
                    p.getLineas().stream().mapToLong(ReporteService::proveedor).sum());
                case DEVUELTO -> new Montos(0L, flete + valor(p.getFleteDevolucionCop()), false, 0L);
                default -> new Montos(0L, 0L, false, 0L);
            };
        }

        long costo() {
            return costoPedido + proveedor;
        }

        private static long valor(Long v) {
            return v == null ? 0L : v;
        }
    }

    /** Nombres legibles por clave, a partir de los anuncios conocidos de Meta. */
    private static final class Nombres {

        private final Map<String, String> anuncios = new HashMap<>();
        private final Map<String, String> campanas = new HashMap<>();

        Nombres(List<AnuncioConocido> conocidos) {
            for (AnuncioConocido a : conocidos) {
                anuncios.put(a.anuncioId(), a.nombre());
                if (a.campanaId() != null && a.campanaNombre() != null) {
                    campanas.putIfAbsent(a.campanaId(), a.campanaNombre());
                }
            }
        }

        String de(Agrupacion agrupar, String clave) {
            if (SIN_ATRIBUCION.equals(clave)) {
                return "Sin atribución";
            }
            return switch (agrupar) {
                case ANUNCIO -> anuncios.getOrDefault(clave, "Anuncio " + clave);
                case CAMPANA -> campanas.getOrDefault(clave, "Campaña " + clave);
                case CANAL -> Canal.TIENDA_PROPIA.name().equals(clave) ? "Tienda propia" : "Shopify (dropshipping)";
                case PRODUCTO -> clave;
            };
        }
    }

    /** Acumulador de un grupo; cada pedido cuenta una sola vez en sus contadores. */
    private static final class Acumulado {

        final String clave;
        final String nombre;
        final Set<Long> pedidos = new HashSet<>();
        int confirmados;
        int entregados;
        int devueltos;
        int enCurso;
        int noDespachados;
        long ingreso;
        long costo;
        long gasto;

        Acumulado(String clave, String nombre) {
            this.clave = clave;
            this.nombre = nombre;
        }

        void sumarPedido(PedidoEntity p, long ingresoParte, long costoParte) {
            ingreso += ingresoParte;
            costo += costoParte;
            if (!pedidos.add(p.getId())) {
                return;
            }
            if (p.getEstadoConfirmacion().listoParaDespacho()) {
                confirmados++;
            }
            EstadoLogistico e = p.getEstadoLogistico();
            if (e == EstadoLogistico.ENTREGADO) {
                entregados++;
            } else if (e == EstadoLogistico.DEVUELTO) {
                devueltos++;
            } else if (e.enCurso()) {
                enCurso++;
            } else {
                noDespachados++;
            }
        }

        FilaReporte fila() {
            int n = pedidos.size();
            long utilidad = ingreso - costo - gasto;
            return new FilaReporte(
                clave,
                nombre,
                n,
                confirmados,
                n == 0 ? null : redondear((double) confirmados / n, 4),
                entregados,
                devueltos,
                enCurso,
                noDespachados,
                entregados + devueltos == 0 ? null : redondear((double) entregados / (entregados + devueltos), 4),
                ingreso,
                costo,
                gasto,
                utilidad,
                gasto == 0 ? null : redondear((double) ingreso / gasto, 2),
                entregados == 0 ? null : Math.round((double) gasto / entregados));
        }

        private static double redondear(double v, int decimales) {
            double f = Math.pow(10, decimales);
            return Math.round(v * f) / f;
        }
    }
}
