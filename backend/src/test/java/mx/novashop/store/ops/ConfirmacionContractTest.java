package mx.novashop.store.ops;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.OffsetDateTime;
import java.util.List;
import mx.novashop.store.ops.pedido.api.PedidoAdminController;
import mx.novashop.store.ops.pedido.app.ConfirmacionService;
import mx.novashop.store.ops.pedido.app.PedidoUpsert;
import mx.novashop.store.ops.pedido.app.PedidoUpsertService;
import mx.novashop.store.ops.pedido.domain.Canal;
import mx.novashop.store.ops.pedido.domain.EstadoConfirmacion;
import mx.novashop.store.ops.pedido.domain.PedidoEntity;
import mx.novashop.store.ops.pedido.repo.PedidoRepository;
import mx.novashop.store.shared.ApiExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** Contrato de /api/admin/ops/pedidos (cola, confirmación, WhatsApp, despacho) con JPA real. */
@OpsJpaTest
public class ConfirmacionContractTest {

    @Autowired
    private PedidoUpsertService upsertService;

    @Autowired
    private ConfirmacionService confirmacionService;

    @Autowired
    private PedidoRepository pedidoRepository;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
            .standaloneSetup(new PedidoAdminController(confirmacionService))
            .setControllerAdvice(new ApiExceptionHandler())
            .build();
    }

    private Long crear(String externo, String creadoEn, String telefono, boolean contraEntrega) {
        upsertService.upsert(new PedidoUpsert(
            Canal.SHOPIFY, externo, "#" + externo, OffsetDateTime.parse(creadoEn),
            "Cliente " + externo, telefono, "Cali", "Valle del Cauca", "Calle 1 # 2-3",
            79_900L, contraEntrega, false, PedidoUpsert.Atribucion.VACIA,
            List.of(new PedidoUpsert.Linea("SKU-1", "Masajeador", 1, 79_900L))));
        return pedidoRepository.findByCanalAndExternoId(Canal.SHOPIFY, externo).orElseThrow().getId();
    }

    private ResultActions registrar(Long id, String json) throws Exception {
        return mockMvc.perform(post("/api/admin/ops/pedidos/{id}/confirmacion", id)
            .requestAttr("adminUsername", "laura")
            .contentType(MediaType.APPLICATION_JSON)
            .content(json));
    }

    @Test
    @DisplayName("la cola lista pendientes del más antiguo al más reciente y excluye prepagados")
    void colaOrdenada() throws Exception {
        crear("1002", "2026-12-10T10:00:00-05:00", "3001112233", true);
        crear("1001", "2026-12-09T10:00:00-05:00", "3001112234", true);
        crear("1003", "2026-12-08T10:00:00-05:00", "3001112235", false);

        mockMvc.perform(get("/api/admin/ops/pedidos/cola"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(2))
            .andExpect(jsonPath("$[0].numero").value("#1001"))
            .andExpect(jsonPath("$[1].numero").value("#1002"))
            .andExpect(jsonPath("$[0].totalCop").value(79_900))
            .andExpect(jsonPath("$[0].lineas[0].nombre").value("Masajeador"));
    }

    @Test
    @DisplayName("confirmar registra el usuario de la sesión y saca el pedido de la cola")
    void confirmar() throws Exception {
        Long id = crear("1001", "2026-12-09T10:00:00-05:00", "3001112233", true);

        registrar(id, "{\"resultado\":\"CONFIRMADO\",\"nota\":\"Recibe en portería\"}")
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.resumen.estadoConfirmacion").value("CONFIRMADO"))
            .andExpect(jsonPath("$.eventos[0].usuario").value("laura"))
            .andExpect(jsonPath("$.eventos[0].nota").value("Recibe en portería"));

        assertThat(confirmacionService.cola()).isEmpty();
    }

    @Test
    @DisplayName("cancelar sin motivo es 400; con motivo queda CANCELADO")
    void cancelarExigeMotivo() throws Exception {
        Long id = crear("1001", "2026-12-09T10:00:00-05:00", "3001112233", true);

        registrar(id, "{\"resultado\":\"CANCELADO\"}")
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.title").value("Petición inválida"));

        registrar(id, "{\"resultado\":\"CANCELADO\",\"motivo\":\"DATOS_FALSOS\"}")
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.motivoCancelacion").value("DATOS_FALSOS"));
    }

    @Test
    @DisplayName("resultado inválido o REABIERTO es 400")
    void resultadoInvalido() throws Exception {
        Long id = crear("1001", "2026-12-09T10:00:00-05:00", "3001112233", true);
        registrar(id, "{\"resultado\":\"REABIERTO\"}").andExpect(status().isBadRequest());
        registrar(id, "{\"resultado\":\"QUIZAS\"}").andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("no contesta programa el reintento (+4 h) y al tercer intento queda SIN_CONFIRMAR")
    void noContesta() throws Exception {
        Long id = crear("1001", "2026-12-09T10:00:00-05:00", "3001112233", true);

        registrar(id, "{\"resultado\":\"NO_CONTESTA\"}")
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.resumen.estadoConfirmacion").value("NO_CONTESTA"))
            .andExpect(jsonPath("$.resumen.intentosContacto").value(1));
        PedidoEntity p = pedidoRepository.findById(id).orElseThrow();
        assertThat(p.getProximoReintento().toInstant()).isEqualTo(OpsTestConfig.AHORA.plusSeconds(4 * 3600));
        assertThat(confirmacionService.cola()).isEmpty();

        registrar(id, "{\"resultado\":\"NO_CONTESTA\"}").andExpect(status().isOk());
        registrar(id, "{\"resultado\":\"NO_CONTESTA\"}")
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.resumen.estadoConfirmacion").value("SIN_CONFIRMAR"));

        registrar(id, "{\"resultado\":\"CONFIRMADO\"}").andExpect(status().isConflict());
    }

    @Test
    @DisplayName("un no-contesta con reintento vencido vuelve a la cola")
    void reintentoVencido() {
        Long id = crear("1001", "2026-12-09T10:00:00-05:00", "3001112233", true);
        PedidoEntity p = pedidoRepository.findById(id).orElseThrow();
        p.setEstadoConfirmacion(EstadoConfirmacion.NO_CONTESTA);
        p.setIntentosContacto(1);
        p.setProximoReintento(OffsetDateTime.parse("2026-12-10T09:00:00-05:00"));
        assertThat(confirmacionService.cola()).extracting(PedidoEntity::getId).containsExactly(id);
    }

    @Test
    @DisplayName("WhatsApp: enlace wa.me/57… con mensaje prellenado; 409 si el teléfono no es válido")
    void whatsapp() throws Exception {
        Long ok = crear("1001", "2026-12-09T10:00:00-05:00", "300 111 2233", true);
        Long fijo = crear("1002", "2026-12-09T11:00:00-05:00", "4441234", true);

        mockMvc.perform(get("/api/admin/ops/pedidos/{id}/whatsapp", ok))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.url").value(startsWith("https://wa.me/573001112233?text=Hola%20Cliente")));

        mockMvc.perform(get("/api/admin/ops/pedidos/{id}/whatsapp", fijo))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.title").value("Teléfono no válido"));
        assertThat(pedidoRepository.findById(fijo).orElseThrow().isRevisionManual()).isTrue();
    }

    @Test
    @DisplayName("LISTO_DESPACHO devuelve confirmados y prepagados sin despachar")
    void listoDespacho() throws Exception {
        Long confirmado = crear("1001", "2026-12-09T10:00:00-05:00", "3001112233", true);
        crear("1002", "2026-12-09T11:00:00-05:00", "3001112234", true);
        crear("1003", "2026-12-09T12:00:00-05:00", "3001112235", false);
        registrar(confirmado, "{\"resultado\":\"CONFIRMADO\"}");

        mockMvc.perform(get("/api/admin/ops/pedidos").param("estadoConfirmacion", "LISTO_DESPACHO"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalElements").value(2))
            .andExpect(jsonPath("$.content[0].numero").value("#1003"))
            .andExpect(jsonPath("$.content[1].numero").value("#1001"));
    }

    @Test
    @DisplayName("despachar exige confirmación y no se retrocede desde ENTREGADO")
    void logistica() throws Exception {
        Long id = crear("1001", "2026-12-09T10:00:00-05:00", "3001112233", true);

        mockMvc.perform(patch("/api/admin/ops/pedidos/{id}/logistica", id)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"estadoLogistico\":\"DESPACHADO\"}"))
            .andExpect(status().isConflict());

        registrar(id, "{\"resultado\":\"CONFIRMADO\"}");
        mockMvc.perform(patch("/api/admin/ops/pedidos/{id}/logistica", id)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"estadoLogistico\":\"ENTREGADO\",\"guia\":\"GUIA-1\",\"fleteCop\":12000}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.resumen.estadoLogistico").value("ENTREGADO"))
            .andExpect(jsonPath("$.fleteCop").value(12000));

        mockMvc.perform(patch("/api/admin/ops/pedidos/{id}/logistica", id)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"estadoLogistico\":\"DEVUELTO\"}"))
            .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("404 para un pedido inexistente")
    void noExiste() throws Exception {
        mockMvc.perform(get("/api/admin/ops/pedidos/{id}", 999_999))
            .andExpect(status().isNotFound());
    }
}
