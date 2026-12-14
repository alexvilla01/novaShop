package mx.novashop.store.ops;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import mx.novashop.store.ops.ads.AnuncioMetaRepository;
import mx.novashop.store.ops.pedido.app.PedidoUpsert;
import mx.novashop.store.ops.pedido.app.PedidoUpsertService;
import mx.novashop.store.ops.pedido.domain.Canal;
import mx.novashop.store.ops.pedido.domain.EstadoConfirmacion;
import mx.novashop.store.ops.pedido.domain.EstadoLogistico;
import mx.novashop.store.ops.pedido.domain.PedidoEntity;
import mx.novashop.store.ops.pedido.repo.PedidoRepository;
import mx.novashop.store.ops.revision.Decision;
import mx.novashop.store.ops.revision.RevisionController;
import mx.novashop.store.ops.revision.RevisionService;
import mx.novashop.store.ops.revision.SugerenciaEntity;
import mx.novashop.store.ops.revision.TipoSugerencia;
import mx.novashop.store.shared.ApiExceptionHandler;
import mx.novashop.store.shared.ConflictException;
import mx.novashop.store.shared.InvalidRequestException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * Revisión diaria (FR-021, FR-022, research R-009). Hoy es 10 dic 2026 (OpsTestConfig); la ventana
 * por defecto de 3 días cubre del 7 al 9 de diciembre.
 */
@OpsJpaTest
public class RevisionServiceTest {

    private static final LocalDate HOY = LocalDate.of(2026, 12, 10);

    @Autowired
    private RevisionService service;

    @Autowired
    private PedidoUpsertService upsertService;

    @Autowired
    private PedidoRepository pedidoRepository;

    @Autowired
    private AnuncioMetaRepository anuncios;

    @Autowired
    private JdbcTemplate jdbc;

    private MockMvc mockMvc;

    @BeforeEach
    void escenario() {
        mockMvc = MockMvcBuilders
            .standaloneSetup(new RevisionController(service, anuncios))
            .setControllerAdvice(new ApiExceptionHandler())
            .build();

        gasto("A1", "Video que no vende", "2026-12-08", 100_000);
        gasto("A2", "Carrusel ganador", "2026-12-08", 60_000);
        gasto("A3", "Prueba nueva", "2026-12-09", 30_000);
        gasto("A4", "Estable", "2026-12-07", 100_000);
        gasto("A5", "Fuera de ventana", "2026-12-05", 90_000);

        pedido("1", "A1", "2026-12-08T10:00:00-05:00", 89_900, EstadoLogistico.ENTREGADO);
        pedido("2", "A2", "2026-12-08T10:00:00-05:00", 100_000, EstadoLogistico.ENTREGADO);
        pedido("3", "A2", "2026-12-08T11:00:00-05:00", 100_000, EstadoLogistico.EN_TRANSITO);
        pedido("4", "A2", "2026-12-09T11:00:00-05:00", 100_000, EstadoLogistico.SIN_DESPACHAR);
        pedido("5", "A4", "2026-12-07T10:00:00-05:00", 200_000, EstadoLogistico.ENTREGADO);
        // Historia: 4 entregados (1, 2, 5, 6) y 1 devuelto → tasa de entrega 80 %.
        pedido("6", null, "2026-12-01T10:00:00-05:00", 50_000, EstadoLogistico.ENTREGADO);
        pedido("7", null, "2026-12-01T11:00:00-05:00", 50_000, EstadoLogistico.DEVUELTO);
        pedidoRepository.flush();
    }

    private void gasto(String anuncio, String nombre, String fecha, long cop) {
        jdbc.update("MERGE INTO anuncio_meta (anuncio_id, nombre, campana_id, campana_nombre, actualizado_en) "
            + "KEY (anuncio_id) VALUES (?, ?, 'C1', 'Campaña 1', CURRENT_TIMESTAMP)", anuncio, nombre);
        jdbc.update("INSERT INTO gasto_diario (fecha, anuncio_id, gasto_cop) VALUES (?, ?, ?)",
            LocalDate.parse(fecha), anuncio, cop);
    }

    private void pedido(String id, String anuncio, String creadoEn, long total, EstadoLogistico estado) {
        PedidoUpsert.Atribucion atribucion = anuncio == null
            ? PedidoUpsert.Atribucion.VACIA
            : new PedidoUpsert.Atribucion("facebook", "paid", "C1", null, anuncio, null);
        upsertService.upsert(new PedidoUpsert(
            Canal.SHOPIFY, id, "#" + id, OffsetDateTime.parse(creadoEn), "Cliente", "3001112233", "Cali", "Valle",
            "Calle 1", total, true, false, atribucion,
            List.of(new PedidoUpsert.Linea("SKU-1", "Producto", 1, total))));
        PedidoEntity p = pedidoRepository.findByCanalAndExternoId(Canal.SHOPIFY, id).orElseThrow();
        p.setEstadoConfirmacion(EstadoConfirmacion.CONFIRMADO);
        p.setEstadoLogistico(estado);
    }

    private static Map<String, SugerenciaEntity> porAnuncio(RevisionService.Revision r) {
        return r.sugerencias().stream().collect(Collectors.toMap(SugerenciaEntity::getAnuncioId, Function.identity()));
    }

    private void umbrales(String roasMinimo, String roasEscalar, Long cpaMaximo, BigDecimal tasa) {
        service.actualizarUmbrales(new BigDecimal(roasMinimo), new BigDecimal(roasEscalar), cpaMaximo, 50_000L, 3,
            tasa, "laura");
    }

    @Test
    @DisplayName("Reglas: datos insuficientes, pausar, escalar con ROAS estimado y mantener")
    void reglas() {
        Map<String, SugerenciaEntity> s = porAnuncio(service.recalcular(HOY));

        assertThat(s).containsOnlyKeys("A1", "A2", "A3", "A4");

        assertThat(s.get("A1").getTipo()).isEqualTo(TipoSugerencia.PAUSAR);
        assertThat(s.get("A1").getRoasReal()).isEqualByComparingTo("0.90");
        assertThat(s.get("A1").getMotivo()).contains("$100.000").contains("mínimo 1,50");

        SugerenciaEntity a2 = s.get("A2");
        assertThat(a2.getTipo()).isEqualTo(TipoSugerencia.ESCALAR);
        assertThat(a2.getRoasReal()).as("real: solo el entregado").isEqualByComparingTo("1.67");
        assertThat(a2.getRoasEstimado()).as("100.000 + 200.000 × 80 %").isEqualByComparingTo("4.33");
        assertThat(a2.getPedidos()).isEqualTo(3);
        assertThat(a2.getEntregados()).isEqualTo(1);
        assertThat(a2.getEnCurso()).isEqualTo(1);
        assertThat(a2.getMotivo()).contains("2 pedidos sin entregar al 80 %");

        assertThat(s.get("A3").getTipo()).isEqualTo(TipoSugerencia.DATOS_INSUFICIENTES);
        assertThat(s.get("A3").getMotivo()).contains("$50.000");

        assertThat(s.get("A4").getTipo()).isEqualTo(TipoSugerencia.MANTENER);
        assertThat(s.get("A4").getCpaEntregadoCop()).isEqualTo(100_000L);
        assertThat(s.values()).allSatisfy(x -> assertThat(x.getDecision()).isEqualTo(Decision.PENDIENTE));
    }

    @Test
    @DisplayName("CPA máximo pausa; la tasa de entrega configurada reemplaza la histórica")
    void cpaYTasaConfigurada() {
        umbrales("1.5", "3", 90_000L, BigDecimal.ZERO);
        Map<String, SugerenciaEntity> s = porAnuncio(service.recalcular(HOY));

        assertThat(s.get("A4").getTipo()).isEqualTo(TipoSugerencia.PAUSAR);
        assertThat(s.get("A4").getMotivo()).contains("CPA estimado $100.000").contains("máximo $90.000");
        assertThat(s.get("A2").getRoasEstimado()).as("tasa 0 %: estimado = real").isEqualByComparingTo("1.67");
        assertThat(s.get("A2").getTipo()).as("CPA 60.000 bajo el máximo, ROAS entre umbrales").isEqualTo(TipoSugerencia.MANTENER);
    }

    @Test
    @DisplayName("Recalcular no pisa sugerencias decididas; decidir dos veces → 409")
    void decisiones() {
        Map<String, SugerenciaEntity> s = porAnuncio(service.recalcular(HOY));
        Long a1 = s.get("A1").getId();
        Long a2 = s.get("A2").getId();
        service.decidir(a1, "aceptada", "laura");

        umbrales("0.5", "5", null, null);
        Map<String, SugerenciaEntity> despues = porAnuncio(service.recalcular(HOY));

        assertThat(despues.get("A1").getTipo()).isEqualTo(TipoSugerencia.PAUSAR);
        assertThat(despues.get("A1").getDecision()).isEqualTo(Decision.ACEPTADA);
        assertThat(despues.get("A1").getDecididoPor()).isEqualTo("laura");
        assertThat(despues.get("A2").getTipo()).isEqualTo(TipoSugerencia.MANTENER);
        assertThat(despues.get("A2").getId()).isEqualTo(a2);

        assertThatThrownBy(() -> service.decidir(a1, "DESCARTADA", "laura")).isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> service.decidir(a2, "PENDIENTE", "laura")).isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> service.decidir(a2, "quizas", "laura")).isInstanceOf(InvalidRequestException.class);
    }

    @Test
    @DisplayName("API: revisión con nombres, decisión 409 repetida y umbrales inválidos → 400")
    void contrato() throws Exception {
        mockMvc.perform(post("/api/admin/ops/revision/recalcular"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.fecha").value("2026-12-10"))
            .andExpect(jsonPath("$.generadaEn").isNotEmpty())
            .andExpect(jsonPath("$.umbrales.roasMinimo").value(1.5))
            .andExpect(jsonPath("$.sugerencias.length()").value(4))
            .andExpect(jsonPath("$.sugerencias[0].tipo").value("PAUSAR"))
            .andExpect(jsonPath("$.sugerencias[0].anuncioNombre").value("Video que no vende"))
            .andExpect(jsonPath("$.sugerencias[0].campanaNombre").value("Campaña 1"));

        Long id = porAnuncio(service.consultar(HOY)).get("A1").getId();
        mockMvc.perform(post("/api/admin/ops/revision/sugerencias/" + id + "/decision")
                .contentType(MediaType.APPLICATION_JSON).content("{\"decision\":\"DESCARTADA\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.decision").value("DESCARTADA"));
        mockMvc.perform(post("/api/admin/ops/revision/sugerencias/" + id + "/decision")
                .contentType(MediaType.APPLICATION_JSON).content("{\"decision\":\"ACEPTADA\"}"))
            .andExpect(status().isConflict());
        mockMvc.perform(post("/api/admin/ops/revision/sugerencias/999999/decision")
                .contentType(MediaType.APPLICATION_JSON).content("{\"decision\":\"ACEPTADA\"}"))
            .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/admin/ops/revision").param("fecha", "2026-12-09"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.sugerencias.length()").value(0))
            .andExpect(jsonPath("$.generadaEn").doesNotExist());

        mockMvc.perform(put("/api/admin/ops/revision/umbrales").contentType(MediaType.APPLICATION_JSON)
                .content("{\"roasMinimo\":2,\"roasEscalar\":2,\"gastoMinimoCop\":50000,\"ventanaDias\":3}"))
            .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/admin/ops/revision/umbrales").contentType(MediaType.APPLICATION_JSON)
                .content("{\"roasMinimo\":1,\"roasEscalar\":2,\"gastoMinimoCop\":50000,\"ventanaDias\":0}"))
            .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/admin/ops/revision/umbrales").contentType(MediaType.APPLICATION_JSON)
                .content("{\"roasMinimo\":1,\"roasEscalar\":2,\"gastoMinimoCop\":50000,\"ventanaDias\":3,"
                    + "\"tasaEntregaEsperada\":120}"))
            .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/admin/ops/revision/umbrales").contentType(MediaType.APPLICATION_JSON)
                .content("{\"roasMinimo\":1.2,\"roasEscalar\":2.5,\"cpaMaximoCop\":40000,"
                    + "\"gastoMinimoCop\":30000,\"ventanaDias\":5,\"tasaEntregaEsperada\":70}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.roasEscalar").value(2.5))
            .andExpect(jsonPath("$.ventanaDias").value(5));
        mockMvc.perform(get("/api/admin/ops/revision/umbrales"))
            .andExpect(jsonPath("$.cpaMaximoCop").value(40000))
            .andExpect(jsonPath("$.tasaEntregaEsperada").value(70));
    }
}
