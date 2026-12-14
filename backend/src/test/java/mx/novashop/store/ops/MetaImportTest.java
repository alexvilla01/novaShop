package mx.novashop.store.ops;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import mx.novashop.store.ops.ads.AnuncioMetaRepository;
import mx.novashop.store.ops.ads.GastoDiarioRepository;
import mx.novashop.store.ops.ads.MetaSpendImportService;
import mx.novashop.store.ops.reporte.Agrupacion;
import mx.novashop.store.ops.reporte.ReporteService;
import mx.novashop.store.ops.shared.ResumenImportacion;
import mx.novashop.store.shared.InvalidRequestException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Importación del gasto diario por anuncio de Meta (FR-015, FR-016, research R-007). */
@OpsJpaTest
public class MetaImportTest {

    @Autowired
    private MetaSpendImportService service;

    @Autowired
    private GastoDiarioRepository gastos;

    @Autowired
    private AnuncioMetaRepository anuncios;

    @Autowired
    private ReporteService reporteService;

    private ResumenImportacion importar(String fixture) {
        return service.importar(fixture, OpsTestConfig.fixture(fixture).getBytes(StandardCharsets.UTF_8), "admin");
    }

    private long gastoTotal() {
        return gastos.findAll().stream().mapToLong(g -> g.getGastoCop()).sum();
    }

    @Test
    @DisplayName("Encabezados en español: guarda gasto, impresiones, clics y anuncios")
    void espanol() {
        ResumenImportacion r = importar("meta-ads-es.csv");

        assertThat(r.filasTotal()).isEqualTo(3);
        assertThat(r.filasOk()).isEqualTo(3);
        assertThat(r.filasError()).isZero();
        assertThat(gastos.count()).isEqualTo(3);
        assertThat(gastoTotal()).isEqualTo(190_000L);
        var g = gastos.findByFechaAndAnuncioId(LocalDate.parse("2026-12-01"), "A1").orElseThrow();
        assertThat(g.getImpresiones()).isEqualTo(12_000L);
        assertThat(g.getClics()).isEqualTo(300L);
        assertThat(g.getImportacionId()).isEqualTo(r.id());
        var a1 = anuncios.findById("A1").orElseThrow();
        assertThat(a1.getNombre()).isEqualTo("Video masajeador");
        assertThat(a1.getCampanaId()).isEqualTo("C1");
        assertThat(a1.getCampanaNombre()).isEqualTo("Masajeador frío");
    }

    @Test
    @DisplayName("Reimportar en inglés el mismo rango reemplaza (no suma) y actualiza el nombre por id")
    void reemplaza() {
        importar("meta-ads-es.csv");
        ResumenImportacion r = importar("meta-ads-en.csv");

        assertThat(r.filasOk()).isEqualTo(3);
        assertThat(gastos.count()).isEqualTo(3);
        assertThat(gastoTotal()).isEqualTo(210_000L);
        assertThat(anuncios.count()).isEqualTo(2);
        assertThat(anuncios.findById("A1").orElseThrow().getNombre()).isEqualTo("Video masajeador v2");

        var reporte = reporteService.generar(LocalDate.parse("2026-12-01"), LocalDate.parse("2026-12-02"),
            Agrupacion.ANUNCIO, null);
        assertThat(reporte.total().gastoCop()).isEqualTo(210_000L);
    }

    @Test
    @DisplayName("Importe en otra moneda → 400 y no guarda nada")
    void otraMoneda() {
        assertThatThrownBy(() -> importar("meta-ads-usd.csv"))
            .isInstanceOf(InvalidRequestException.class)
            .hasMessageContaining("USD");
        assertThat(gastos.count()).isZero();

        String conColumnaMoneda = "Ad ID,Day,Amount spent,Currency\nA1,2026-12-01,25.40,USD\n";
        assertThatThrownBy(() -> service.importar("x.csv", conColumnaMoneda.getBytes(StandardCharsets.UTF_8), "admin"))
            .isInstanceOf(InvalidRequestException.class)
            .hasMessageContaining("COP");
        assertThat(gastos.count()).isZero();
    }

    @Test
    @DisplayName("Encabezados irreconocibles → 400; filas sin anuncio se reportan sin detener la importación")
    void encabezadosYFilasIncompletas() {
        assertThatThrownBy(() -> service.importar("x.csv", "a,b\n1,2\n".getBytes(StandardCharsets.UTF_8), "admin"))
            .isInstanceOf(InvalidRequestException.class)
            .hasMessageContaining("Identificador del anuncio");

        String csv = "Ad ID,Day,Amount spent (COP)\nA9,2026-12-01,\"1,500\"\n,2026-12-01,99\nA9,fecha,10\n";
        ResumenImportacion r = service.importar("x.csv", csv.getBytes(StandardCharsets.UTF_8), "admin");
        assertThat(r.filasOk()).isEqualTo(1);
        assertThat(r.filasError()).isEqualTo(2);
        assertThat(gastoTotal()).isEqualTo(1_500L);
        assertThat(anuncios.findById("A9").orElseThrow().getNombre()).isEqualTo("A9");
    }
}
