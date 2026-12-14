package mx.novashop.store.ops;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import mx.novashop.store.ops.costos.CostoService;
import mx.novashop.store.ops.costos.CostosController;
import mx.novashop.store.ops.costos.ProductoCostoRepository;
import mx.novashop.store.ops.pedido.app.PedidoUpsert;
import mx.novashop.store.ops.pedido.app.PedidoUpsertService;
import mx.novashop.store.ops.pedido.domain.Canal;
import mx.novashop.store.ops.pedido.domain.PedidoEntity;
import mx.novashop.store.ops.pedido.repo.PedidoRepository;
import mx.novashop.store.shared.ApiExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.json.JsonMapper;

/** Contrato de /api/admin/ops/costos y congelamiento de costos (FR-013, FR-014, FR-019). */
@OpsJpaTest
public class CostosContractTest {

    @Autowired
    private CostoService costoService;

    @Autowired
    private PedidoUpsertService upsertService;

    @Autowired
    private PedidoRepository pedidoRepository;

    @Autowired
    private ProductoCostoRepository productoCostoRepository;

    @Autowired
    private Clock clock;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
            .standaloneSetup(new CostosController(costoService, clock))
            .setControllerAdvice(new ApiExceptionHandler())
            .build();
    }

    private PedidoEntity pedido(String externo, String creadoEn, long total) {
        upsertService.upsert(new PedidoUpsert(
            Canal.SHOPIFY, externo, "#" + externo, OffsetDateTime.parse(creadoEn), "Cliente",
            "3001112233", "Cali", "Valle", "Calle 1", total, true, false, PedidoUpsert.Atribucion.VACIA,
            List.of(new PedidoUpsert.Linea("SKU-N", "Lámpara nueva", 1, total))));
        pedidoRepository.flush();
        return pedidoRepository.findByCanalAndExternoId(Canal.SHOPIFY, externo).orElseThrow();
    }

    private Long costoLinea(String externo) {
        PedidoEntity p = pedidoRepository.findByCanalAndExternoId(Canal.SHOPIFY, externo).orElseThrow();
        return p.getLineas().get(0).getCostoUnitarioCop();
    }

    private void putCosto(long id, String cuerpo, int estado) throws Exception {
        mockMvc.perform(put("/api/admin/ops/costos/productos/" + id)
                .contentType(MediaType.APPLICATION_JSON).content(cuerpo))
            .andExpect(status().is(estado));
    }

    @Test
    @DisplayName("Clave nueva crea producto_costo con costo pendiente; el costo solo afecta pedidos nuevos")
    void costoCongelado() throws Exception {
        pedido("P1", "2026-12-02T10:00:00-05:00", 80_000);
        var producto = productoCostoRepository.findByClave("SKU-N").orElseThrow();
        assertThat(producto.getCostoCop()).isNull();
        assertThat(producto.getNombre()).isEqualTo("Lámpara nueva");

        mockMvc.perform(get("/api/admin/ops/costos/productos").param("pendientes", "true"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].clave").value("SKU-N"))
            .andExpect(jsonPath("$[0].costoCop").doesNotExist());

        putCosto(producto.getId(), "{\"costoCop\":30000}", 200);
        assertThat(costoLinea("P1")).as("línea pendiente toma el primer costo").isEqualTo(30_000L);

        pedido("P2", "2026-12-03T10:00:00-05:00", 80_000);
        assertThat(costoLinea("P2")).isEqualTo(30_000L);

        putCosto(producto.getId(), "{\"costoCop\":35000}", 200);
        pedido("P3", "2026-12-04T10:00:00-05:00", 80_000);
        assertThat(costoLinea("P1")).isEqualTo(30_000L);
        assertThat(costoLinea("P2")).isEqualTo(30_000L);
        assertThat(costoLinea("P3")).isEqualTo(35_000L);

        mockMvc.perform(get("/api/admin/ops/costos/productos").param("pendientes", "true"))
            .andExpect(jsonPath("$.length()").value(0));
        putCosto(producto.getId(), "{\"costoCop\":-1}", 400);
        putCosto(producto.getId(), "{}", 400);
        putCosto(999_999L, "{\"costoCop\":1}", 404);
    }

    @Test
    @DisplayName("Parámetros: fecha repetida o comisión fuera de 0–100 → 400; los nuevos pedidos congelan comisión y fletes")
    void parametros() throws Exception {
        mockMvc.perform(post("/api/admin/ops/costos/parametros").contentType(MediaType.APPLICATION_JSON)
                .content(parametros("2000-01-01", "3.5")))
            .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/admin/ops/costos/parametros").contentType(MediaType.APPLICATION_JSON)
                .content(parametros("2026-12-05", "100.5")))
            .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/admin/ops/costos/parametros").contentType(MediaType.APPLICATION_JSON)
                .content(parametros("2026-12-05", "-1")))
            .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/admin/ops/costos/parametros").contentType(MediaType.APPLICATION_JSON)
                .content("{\"vigenteDesde\":\"2026-12-05\"}"))
            .andExpect(status().isBadRequest());

        PedidoEntity antes = pedido("P1", "2026-12-04T10:00:00-05:00", 100_000);

        mockMvc.perform(post("/api/admin/ops/costos/parametros").contentType(MediaType.APPLICATION_JSON)
                .content(parametros("2026-12-05", "3.5")))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.vigenteDesde").value("2026-12-05"));
        mockMvc.perform(post("/api/admin/ops/costos/parametros").contentType(MediaType.APPLICATION_JSON)
                .content(parametros("2026-12-05", "4")))
            .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/admin/ops/costos/parametros"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.vigentes.vigenteDesde").value("2026-12-05"))
            .andExpect(jsonPath("$.vigentes.fleteDefectoCop").value(12000))
            .andExpect(jsonPath("$.historial.length()").value(2));

        PedidoEntity despues = pedido("P2", "2026-12-06T10:00:00-05:00", 100_000);
        PedidoEntity minimo = pedido("P3", "2026-12-06T11:00:00-05:00", 20_000);
        assertThat(antes.getComisionCop()).isZero();
        assertThat(antes.getFleteCop()).isZero();
        assertThat(despues.getComisionCop()).isEqualTo(3_500L);
        assertThat(despues.getFleteCop()).isEqualTo(12_000L);
        assertThat(despues.getFleteDevolucionCop()).isEqualTo(9_000L);
        assertThat(minimo.getComisionCop()).as("comisión mínima").isEqualTo(2_000L);
    }

    private static String parametros(String fecha, String pct) {
        return JsonMapper.builder().build().writeValueAsString(java.util.Map.of(
            "vigenteDesde", fecha,
            "comisionRecaudoPct", new java.math.BigDecimal(pct),
            "comisionMinimaCop", 2000,
            "fleteDefectoCop", 12000,
            "fleteDevolucionDefectoCop", 9000));
    }
}
