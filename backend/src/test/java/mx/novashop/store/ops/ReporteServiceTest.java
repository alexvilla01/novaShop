package mx.novashop.store.ops;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import mx.novashop.store.ops.pedido.app.PedidoUpsert;
import mx.novashop.store.ops.pedido.app.PedidoUpsertService;
import mx.novashop.store.ops.pedido.domain.Canal;
import mx.novashop.store.ops.pedido.domain.EstadoConfirmacion;
import mx.novashop.store.ops.pedido.domain.EstadoLogistico;
import mx.novashop.store.ops.pedido.domain.PedidoEntity;
import mx.novashop.store.ops.pedido.domain.PedidoLineaEntity;
import mx.novashop.store.ops.pedido.repo.PedidoRepository;
import mx.novashop.store.ops.reporte.Agrupacion;
import mx.novashop.store.ops.reporte.Reporte;
import mx.novashop.store.ops.reporte.Reporte.FilaReporte;
import mx.novashop.store.ops.reporte.ReporteService;
import mx.novashop.store.shared.InvalidRequestException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Fórmulas del reporte (research R-008) sobre un escenario fijo del 1 al 7 de diciembre de 2026:
 *
 * <pre>
 * P1 anuncio A1  Masajeador 1×89.900 (costo 30.000)  ENTREGADO  flete 12.000 comisión 3.000
 * P2 anuncio A1  Masajeador 2×89.900 (costo 30.000)  DEVUELTO   flete 12.000 devolución 10.000
 * P3 anuncio A2  Cojín 1×69.900 (sin costo)           EN_TRANSITO
 * P4 sin anuncio Masajeador + Cojín = 159.800         ENTREGADO  flete 15.000 comisión 5.000
 * P7 sin anuncio Otro 1×50.000 (sin costo)            CANCELADO, creado 7 dic 23:30 en Bogotá
 * P6 creado 30 nov 23:50 en Bogotá (1 dic en UTC): fuera del rango
 * Gasto: A1 100.000 (1 dic) + 50.000 (2 dic); A2 40.000 (1 dic); A3 30.000 (3 dic, sin pedidos)
 * </pre>
 */
@OpsJpaTest
public class ReporteServiceTest {

    private static final LocalDate DESDE = LocalDate.parse("2026-12-01");
    private static final LocalDate HASTA = LocalDate.parse("2026-12-07");
    private static final String MASAJ = "MASAJ-CERV-01";
    private static final String COJIN = "COJIN-LUMB-01";

    @Autowired
    private PedidoUpsertService upsertService;

    @Autowired
    private PedidoRepository pedidoRepository;

    @Autowired
    private ReporteService reporteService;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void escenario() {
        anuncio("A1", "Video masajeador", "C1", "Masajeador frío");
        anuncio("A2", "Carrusel cojín", "C1", "Masajeador frío");
        anuncio("A3", "Sin ventas", "C2", "Prueba");
        gasto("2026-12-01", "A1", 100_000);
        gasto("2026-12-02", "A1", 50_000);
        gasto("2026-12-01", "A2", 40_000);
        gasto("2026-12-03", "A3", 30_000);

        pedido("P1", "2026-12-02T10:00:00-05:00", "C1", "A1", 89_900,
            List.of(linea(MASAJ, "Masajeador", 1, 89_900)), EstadoLogistico.ENTREGADO, 12_000L, null, 3_000L,
            Map.of(MASAJ, 30_000L));
        pedido("P2", "2026-12-03T10:00:00-05:00", "C1", "A1", 179_800,
            List.of(linea(MASAJ, "Masajeador", 2, 89_900)), EstadoLogistico.DEVUELTO, 12_000L, 10_000L, 6_000L,
            Map.of(MASAJ, 30_000L));
        pedido("P3", "2026-12-04T10:00:00-05:00", "C1", "A2", 69_900,
            List.of(linea(COJIN, "Cojín", 1, 69_900)), EstadoLogistico.EN_TRANSITO, 12_000L, null, 2_000L,
            Map.of());
        pedido("P4", "2026-12-05T10:00:00-05:00", null, null, 159_800,
            List.of(linea(MASAJ, "Masajeador", 1, 89_900), linea(COJIN, "Cojín", 1, 69_900)),
            EstadoLogistico.ENTREGADO, 15_000L, null, 5_000L, Map.of(MASAJ, 30_000L));
        pedido("P6", "2026-12-01T04:50:00Z", null, "A1", 89_900,
            List.of(linea(MASAJ, "Masajeador", 1, 89_900)), EstadoLogistico.ENTREGADO, 0L, null, 0L,
            Map.of(MASAJ, 30_000L));
        PedidoEntity p7 = pedido("P7", "2026-12-08T04:30:00Z", null, null, 50_000,
            List.of(linea("OTRO-1", "Otro", 1, 50_000)), EstadoLogistico.SIN_DESPACHAR, null, null, 0L, Map.of());
        p7.setEstadoConfirmacion(EstadoConfirmacion.CANCELADO);
        pedidoRepository.flush();
    }

    private void anuncio(String id, String nombre, String campana, String campanaNombre) {
        jdbc.update("INSERT INTO anuncio_meta (anuncio_id, nombre, campana_id, campana_nombre, actualizado_en) "
            + "VALUES (?, ?, ?, ?, CURRENT_TIMESTAMP)", id, nombre, campana, campanaNombre);
    }

    private void gasto(String fecha, String anuncio, long cop) {
        jdbc.update("INSERT INTO gasto_diario (fecha, anuncio_id, gasto_cop) VALUES (?, ?, ?)",
            LocalDate.parse(fecha), anuncio, cop);
    }

    private static PedidoUpsert.Linea linea(String sku, String nombre, int cantidad, long precio) {
        return new PedidoUpsert.Linea(sku, nombre, cantidad, precio);
    }

    private PedidoEntity pedido(
        String externo, String creadoEn, String campana, String anuncio, long total,
        List<PedidoUpsert.Linea> lineas, EstadoLogistico estado, Long flete, Long fleteDevolucion, Long comision,
        Map<String, Long> costos
    ) {
        PedidoUpsert.Atribucion atribucion = anuncio == null && campana == null
            ? PedidoUpsert.Atribucion.VACIA
            : new PedidoUpsert.Atribucion("facebook", "paid", campana, null, anuncio, null);
        upsertService.upsert(new PedidoUpsert(
            Canal.SHOPIFY, externo, "#" + externo, OffsetDateTime.parse(creadoEn), "Cliente " + externo,
            "3001112233", "Medellín", "Antioquia", "Calle 1 # 2-3", total, true, false, atribucion, lineas));
        PedidoEntity p = pedidoRepository.findByCanalAndExternoId(Canal.SHOPIFY, externo).orElseThrow();
        p.setEstadoConfirmacion(EstadoConfirmacion.CONFIRMADO);
        p.setEstadoLogistico(estado);
        p.setFleteCop(flete);
        p.setFleteDevolucionCop(fleteDevolucion);
        p.setComisionCop(comision);
        for (PedidoLineaEntity l : p.getLineas()) {
            l.setCostoUnitarioCop(costos.get(l.getSku()));
        }
        return p;
    }

    private Reporte reporte(Agrupacion agrupacion) {
        return reporteService.generar(DESDE, HASTA, agrupacion, null);
    }

    private static Map<String, FilaReporte> porClave(Reporte r) {
        return r.filas().stream().collect(Collectors.toMap(FilaReporte::clave, Function.identity()));
    }

    @Test
    @DisplayName("total: solo pedidos del rango en hora de Bogotá; ingreso solo entregados; utilidad = ingreso − costo − gasto")
    void total() {
        FilaReporte t = reporte(Agrupacion.ANUNCIO).total();
        assertThat(t.pedidos()).isEqualTo(5);
        assertThat(t.confirmados()).isEqualTo(4);
        assertThat(t.tasaConfirmacion()).isEqualTo(0.8);
        assertThat(t.entregados()).isEqualTo(2);
        assertThat(t.devueltos()).isEqualTo(1);
        assertThat(t.enCurso()).isEqualTo(1);
        assertThat(t.noDespachados()).isEqualTo(1);
        assertThat(t.tasaEntrega()).isEqualTo(0.6667);
        assertThat(t.ingresoEntregadoCop()).isEqualTo(249_700);
        assertThat(t.costoCop()).isEqualTo(45_000 + 22_000 + 50_000);
        assertThat(t.gastoCop()).isEqualTo(220_000);
        assertThat(t.utilidadNetaCop()).isEqualTo(249_700 - 117_000 - 220_000);
        assertThat(t.cpaEntregadoCop()).isEqualTo(110_000);
    }

    @Test
    @DisplayName("por anuncio: ROAS y CPA por grupo, anuncio con gasto sin pedidos y fila sin-atribucion al final")
    void porAnuncio() {
        Reporte r = reporte(Agrupacion.ANUNCIO);
        Map<String, FilaReporte> filas = porClave(r);

        FilaReporte a1 = filas.get("A1");
        assertThat(a1.nombre()).isEqualTo("Video masajeador");
        assertThat(a1.pedidos()).isEqualTo(2);
        assertThat(a1.tasaEntrega()).isEqualTo(0.5);
        assertThat(a1.ingresoEntregadoCop()).isEqualTo(89_900);
        assertThat(a1.costoCop()).isEqualTo(45_000 + 22_000);
        assertThat(a1.gastoCop()).isEqualTo(150_000);
        assertThat(a1.utilidadNetaCop()).isEqualTo(89_900 - 67_000 - 150_000);
        assertThat(a1.roasReal()).isEqualTo(0.6);
        assertThat(a1.cpaEntregadoCop()).isEqualTo(150_000);

        FilaReporte a2 = filas.get("A2");
        assertThat(a2.enCurso()).isEqualTo(1);
        assertThat(a2.ingresoEntregadoCop()).isZero();
        assertThat(a2.costoCop()).isZero();
        assertThat(a2.roasReal()).isEqualTo(0.0);
        assertThat(a2.cpaEntregadoCop()).isNull();
        assertThat(a2.tasaEntrega()).isNull();

        FilaReporte a3 = filas.get("A3");
        assertThat(a3.pedidos()).isZero();
        assertThat(a3.tasaConfirmacion()).isNull();
        assertThat(a3.utilidadNetaCop()).isEqualTo(-30_000);

        FilaReporte sin = filas.get("sin-atribucion");
        assertThat(sin.nombre()).isEqualTo("Sin atribución");
        assertThat(sin.pedidos()).isEqualTo(2);
        assertThat(sin.gastoCop()).isZero();
        assertThat(sin.roasReal()).isNull();
        assertThat(sin.utilidadNetaCop()).isEqualTo(159_800 - 50_000);
        assertThat(r.filas().get(r.filas().size() - 1).clave()).isEqualTo("sin-atribucion");
    }

    @Test
    @DisplayName("por producto: reparte el pedido de dos productos por subtotal y el gasto por los pedidos de cada anuncio")
    void porProducto() {
        Map<String, FilaReporte> filas = porClave(reporte(Agrupacion.PRODUCTO));

        FilaReporte masaj = filas.get(MASAJ);
        assertThat(masaj.pedidos()).isEqualTo(3);
        assertThat(masaj.ingresoEntregadoCop()).isEqualTo(89_900 + 89_900);
        assertThat(masaj.costoCop()).isEqualTo(45_000 + 22_000 + 30_000 + 11_252);
        assertThat(masaj.gastoCop()).isEqualTo(150_000);

        FilaReporte cojin = filas.get(COJIN);
        assertThat(cojin.pedidos()).isEqualTo(2);
        assertThat(cojin.ingresoEntregadoCop()).isEqualTo(69_900);
        assertThat(cojin.costoCop()).isEqualTo(20_000 - 11_252);
        assertThat(cojin.gastoCop()).isEqualTo(40_000);

        assertThat(filas.get("sin-pedidos").gastoCop()).isEqualTo(30_000);
    }

    @Test
    @DisplayName("por campaña: nombres desde Meta y gasto de todos sus anuncios")
    void porCampana() {
        Map<String, FilaReporte> filas = porClave(reporte(Agrupacion.CAMPANA));
        assertThat(filas.get("C1").nombre()).isEqualTo("Masajeador frío");
        assertThat(filas.get("C1").pedidos()).isEqualTo(3);
        assertThat(filas.get("C1").gastoCop()).isEqualTo(190_000);
        assertThat(filas.get("C2").nombre()).isEqualTo("Prueba");
        assertThat(filas.get("C2").gastoCop()).isEqualTo(30_000);
    }

    @ParameterizedTest
    @EnumSource(Agrupacion.class)
    @DisplayName("las filas de cualquier agrupación suman el total en dinero")
    void sumasIgualAlTotal(Agrupacion agrupacion) {
        Reporte r = reporte(agrupacion);
        FilaReporte t = r.total();
        assertThat(r.filas().stream().mapToLong(FilaReporte::ingresoEntregadoCop).sum()).isEqualTo(t.ingresoEntregadoCop());
        assertThat(r.filas().stream().mapToLong(FilaReporte::costoCop).sum()).isEqualTo(t.costoCop());
        assertThat(r.filas().stream().mapToLong(FilaReporte::gastoCop).sum()).isEqualTo(t.gastoCop());
        assertThat(r.filas().stream().mapToLong(FilaReporte::utilidadNetaCop).sum()).isEqualTo(t.utilidadNetaCop());
        assertThat(t).isEqualTo(reporte(Agrupacion.ANUNCIO).total());
    }

    @Test
    @DisplayName("advertencias: productos sin costo, días sin gasto y pedidos en curso")
    void advertencias() {
        assertThat(reporte(Agrupacion.ANUNCIO).advertencias()).containsExactly(
            "2 productos sin costo registrado: la utilidad puede estar sobreestimada",
            "Sin gasto cargado para 2026-12-04, 2026-12-05, 2026-12-06, 2026-12-07",
            "1 pedido en curso: aún no suma ingreso ni costo");
    }

    @Test
    @DisplayName("canal tienda propia: sin gasto publicitario ni advertencias de gasto")
    void canalTiendaPropia() {
        Reporte r = reporteService.generar(DESDE, HASTA, Agrupacion.CANAL, Canal.TIENDA_PROPIA);
        assertThat(r.filas()).isEmpty();
        assertThat(r.total().gastoCop()).isZero();
        assertThat(r.advertencias()).noneMatch(a -> a.contains("gasto"));
    }

    @Test
    @DisplayName("rango inválido o mayor a 366 días es 400")
    void rangoInvalido() {
        assertThatThrownBy(() -> reporteService.generar(HASTA, DESDE, Agrupacion.ANUNCIO, null))
            .isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> reporteService.generar(DESDE, DESDE.plusDays(366), Agrupacion.ANUNCIO, null))
            .isInstanceOf(InvalidRequestException.class);
        assertThat(reporteService.generar(DESDE, DESDE.plusDays(365), Agrupacion.ANUNCIO, null)).isNotNull();
    }

    @Test
    @DisplayName("el reparto no pierde pesos por redondeo")
    void repartoExacto() {
        long[] partes = ReporteService.repartir(100, new long[] { 1, 1, 1 });
        assertThat(Arrays.stream(partes).sum()).isEqualTo(100);
        assertThat(partes).containsExactly(33, 33, 34);
    }
}
