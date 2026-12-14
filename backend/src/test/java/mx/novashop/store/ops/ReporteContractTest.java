package mx.novashop.store.ops;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.List;
import mx.novashop.store.admin.AdminSessionFilter;
import mx.novashop.store.admin.AdminSessionService;
import mx.novashop.store.ops.pedido.app.PedidoUpsert;
import mx.novashop.store.ops.pedido.app.PedidoUpsertService;
import mx.novashop.store.ops.pedido.domain.Canal;
import mx.novashop.store.ops.reporte.ReporteController;
import mx.novashop.store.ops.reporte.ReporteService;
import mx.novashop.store.shared.ApiExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** Contrato de GET /api/admin/ops/reporte y reporte.csv (contracts/api.md). */
@OpsJpaTest
public class ReporteContractTest {

    @Autowired
    private ReporteService reporteService;

    @Autowired
    private PedidoUpsertService upsertService;

    private MockMvc mockMvc;
    private Cookie sesion;

    @BeforeEach
    void setUp() {
        AdminSessionService sesiones = new AdminSessionService(
            "admin", new BCryptPasswordEncoder().encode("clave-de-prueba"), "secreto-de-sesion-de-prueba-0123456789");
        sesion = new Cookie(AdminSessionService.COOKIE_NAME, sesiones.login("admin", "clave-de-prueba").cookieValue());
        mockMvc = MockMvcBuilders
            .standaloneSetup(new ReporteController(reporteService))
            .setControllerAdvice(new ApiExceptionHandler())
            .addFilters(new AdminSessionFilter(sesiones))
            .build();

        upsertService.upsert(new PedidoUpsert(
            Canal.SHOPIFY, "1001", "#1001", OffsetDateTime.parse("2026-12-02T10:00:00-05:00"), "Laura",
            "3001112233", "Cali", "Valle", "Calle 1", 79_900L, true, false,
            new PedidoUpsert.Atribucion("facebook", "paid", "C1", null, "A1", null),
            List.of(new PedidoUpsert.Linea("SKU-1", "Masajeador; edición =especial", 1, 79_900L))));
    }

    @Test
    @DisplayName("200 con filas, total y advertencias")
    void reporte() throws Exception {
        mockMvc.perform(get("/api/admin/ops/reporte")
                .cookie(sesion)
                .param("desde", "2026-12-01").param("hasta", "2026-12-07").param("agrupar", "producto"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.agrupar").value("producto"))
            .andExpect(jsonPath("$.filas[0].clave").value("SKU-1"))
            .andExpect(jsonPath("$.filas[0].pedidos").value(1))
            .andExpect(jsonPath("$.total.pedidos").value(1))
            .andExpect(jsonPath("$.total.roasReal").doesNotExist())
            .andExpect(jsonPath("$.advertencias[0]").value("1 producto sin costo registrado: la utilidad puede estar sobreestimada"));
    }

    @Test
    @DisplayName("400 con rango invertido, mayor a 366 días, agrupación o canal desconocidos")
    void invalidos() throws Exception {
        mockMvc.perform(get("/api/admin/ops/reporte").cookie(sesion)
                .param("desde", "2026-12-07").param("hasta", "2026-12-01"))
            .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/admin/ops/reporte").cookie(sesion)
                .param("desde", "2025-01-01").param("hasta", "2026-12-01"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.detail").value("El rango máximo del reporte es de 366 días."));
        mockMvc.perform(get("/api/admin/ops/reporte").cookie(sesion)
                .param("desde", "2026-12-01").param("hasta", "2026-12-07").param("agrupar", "pais"))
            .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/admin/ops/reporte").cookie(sesion)
                .param("desde", "2026-12-01").param("hasta", "2026-12-07").param("canal", "TIKTOK"))
            .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/admin/ops/reporte").cookie(sesion).param("desde", "ayer").param("hasta", "hoy"))
            .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("CSV: BOM, separador ;, mismas columnas, fila de total y texto protegido")
    void csv() throws Exception {
        MvcResult r = mockMvc.perform(get("/api/admin/ops/reporte.csv")
                .cookie(sesion)
                .param("desde", "2026-12-01").param("hasta", "2026-12-07").param("agrupar", "producto"))
            .andExpect(status().isOk())
            .andExpect(header().string("Content-Type", "text/csv;charset=UTF-8"))
            .andExpect(header().string("Content-Disposition",
                "attachment; filename=\"rentabilidad-producto-2026-12-01-a-2026-12-07.csv\""))
            .andReturn();

        byte[] bytes = r.getResponse().getContentAsByteArray();
        assertThat(bytes[0]).isEqualTo((byte) 0xEF);
        assertThat(bytes[1]).isEqualTo((byte) 0xBB);
        assertThat(bytes[2]).isEqualTo((byte) 0xBF);
        String[] lineas = new String(bytes, StandardCharsets.UTF_8).substring(1).split("\r\n");
        assertThat(lineas).hasSize(3);
        assertThat(lineas[0]).isEqualTo("clave;nombre;pedidos;confirmados;tasa_confirmacion;entregados;devueltos;"
            + "en_curso;no_despachados;tasa_entrega;ingreso_entregado_cop;costo_cop;gasto_cop;utilidad_neta_cop;"
            + "roas_real;cpa_entregado_cop");
        assertThat(lineas[1]).startsWith("SKU-1;\"Masajeador; edición =especial\";1;0;0;0;0;0;1;;0;0;0;0;;");
        assertThat(lineas[2]).startsWith("total;Total;1;");
    }

    @Test
    @DisplayName("401 sin sesión admin")
    void sinSesion() throws Exception {
        mockMvc.perform(get("/api/admin/ops/reporte").param("desde", "2026-12-01").param("hasta", "2026-12-07"))
            .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/ops/reporte.csv").param("desde", "2026-12-01").param("hasta", "2026-12-07"))
            .andExpect(status().isUnauthorized());
    }
}
