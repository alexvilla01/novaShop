package mx.novashop.store.ops;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.List;
import mx.novashop.store.ops.pedido.app.ConfirmacionService;
import mx.novashop.store.ops.pedido.domain.Canal;
import mx.novashop.store.ops.pedido.domain.EstadoConfirmacion;
import mx.novashop.store.ops.pedido.domain.EventoConfirmacionEntity;
import mx.novashop.store.ops.pedido.domain.PedidoEntity;
import mx.novashop.store.ops.pedido.domain.ResultadoConfirmacion;
import mx.novashop.store.ops.pedido.repo.EventoConfirmacionRepository;
import mx.novashop.store.ops.pedido.repo.PedidoRepository;
import mx.novashop.store.ops.shopify.HmacVerifier;
import mx.novashop.store.ops.shopify.ShopifyWebhookController;
import mx.novashop.store.ops.shopify.ShopifyWebhookService;
import mx.novashop.store.shared.ApiExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** Contrato de POST /api/webhooks/shopify/orders (contracts/api.md) con JPA real. */
@OpsJpaTest
public class ShopifyWebhookContractTest {

    private static final String EXTERNO = "820982911946154508";

    @Autowired
    private ShopifyWebhookService webhookService;

    @Autowired
    private ConfirmacionService confirmacionService;

    @Autowired
    private PedidoRepository pedidoRepository;

    @Autowired
    private EventoConfirmacionRepository eventoRepository;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
            .standaloneSetup(new ShopifyWebhookController(webhookService))
            .setControllerAdvice(new ApiExceptionHandler())
            .build();
    }

    private ResultActions enviar(String json, String webhookId, String topic, String firma, String tienda)
        throws Exception {
        return mockMvc.perform(post("/api/webhooks/shopify/orders")
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.getBytes(StandardCharsets.UTF_8))
            .header("X-Shopify-Hmac-Sha256", firma)
            .header("X-Shopify-Topic", topic)
            .header("X-Shopify-Webhook-Id", webhookId)
            .header("X-Shopify-Shop-Domain", tienda));
    }

    private ResultActions enviarFirmado(String json, String webhookId, String topic) throws Exception {
        String firma = HmacVerifier.firmaBase64(json.getBytes(StandardCharsets.UTF_8), OpsTestConfig.SECRETO);
        return enviar(json, webhookId, topic, firma, OpsTestConfig.TIENDA);
    }

    private PedidoEntity pedido1001() {
        return pedidoRepository.findByCanalAndExternoId(Canal.SHOPIFY, EXTERNO).orElseThrow();
    }

    @Test
    @DisplayName("200 con firma válida: crea el pedido contra entrega con atribución y teléfono +57")
    void creaPedido() throws Exception {
        enviarFirmado(OpsTestConfig.fixture("shopify-order-cod.json"), "wh-1", "orders/create")
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.resultado").value("PROCESADO"));

        PedidoEntity p = pedido1001();
        assertThat(p.getNumero()).isEqualTo("#1001");
        assertThat(p.getTotalCop()).isEqualTo(159_800L);
        assertThat(p.isContraEntrega()).isTrue();
        assertThat(p.getEstadoConfirmacion()).isEqualTo(EstadoConfirmacion.PENDIENTE);
        assertThat(p.getClienteNombre()).isEqualTo("Laura Gómez");
        assertThat(p.getClienteTelefono()).isEqualTo("573001234567");
        assertThat(p.isRevisionManual()).isFalse();
        assertThat(p.getCiudad()).isEqualTo("Medellín");
        assertThat(p.getDireccion()).isEqualTo("Calle 45 # 12-34, Apto 501");
        assertThat(p.getUtmSource()).isEqualTo("facebook");
        assertThat(p.getCampanaId()).isEqualTo("120200000000001");
        assertThat(p.getConjuntoId()).isEqualTo("120200000000101");
        assertThat(p.getAnuncioId()).isEqualTo("120200000001001");
        assertThat(p.getFbclid()).isEqualTo("IwAR0abc123");
        assertThat(p.getLineas()).hasSize(2);
        assertThat(p.getLineas().get(0).getNombre()).isEqualTo("Masajeador cervical portátil - Negro");
        assertThat(p.getLineas().get(0).getPrecioUnitarioCop()).isEqualTo(89_900L);
    }

    @Test
    @DisplayName("401 con firma inválida: no crea el pedido")
    void firmaInvalida() throws Exception {
        enviar(OpsTestConfig.fixture("shopify-order-cod.json"), "wh-1", "orders/create",
            "ZmlybWEtZmFsc2E=", OpsTestConfig.TIENDA)
            .andExpect(status().isUnauthorized());
        assertThat(pedidoRepository.count()).isZero();
    }

    @Test
    @DisplayName("401 si la tienda de origen no es la configurada")
    void tiendaDistinta() throws Exception {
        String json = OpsTestConfig.fixture("shopify-order-cod.json");
        String firma = HmacVerifier.firmaBase64(json.getBytes(StandardCharsets.UTF_8), OpsTestConfig.SECRETO);
        enviar(json, "wh-1", "orders/create", firma, "otra-tienda.myshopify.com")
            .andExpect(status().isUnauthorized());
        assertThat(pedidoRepository.count()).isZero();
    }

    @Test
    @DisplayName("reintento con el mismo webhook id o con otro id del mismo pedido no duplica")
    void idempotente() throws Exception {
        String json = OpsTestConfig.fixture("shopify-order-cod.json");
        enviarFirmado(json, "wh-1", "orders/create").andExpect(status().isOk());
        enviarFirmado(json, "wh-1", "orders/create")
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.resultado").value("DUPLICADO"));
        enviarFirmado(json, "wh-2", "orders/updated").andExpect(status().isOk());
        assertThat(pedidoRepository.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("pago anticipado queda como NO_REQUIERE y no entra a la cola")
    void prepago() throws Exception {
        enviarFirmado(OpsTestConfig.fixture("shopify-order-prepaid.json"), "wh-3", "orders/create")
            .andExpect(status().isOk());
        PedidoEntity p = pedidoRepository.findAll().get(0);
        assertThat(p.isContraEntrega()).isFalse();
        assertThat(p.getEstadoConfirmacion()).isEqualTo(EstadoConfirmacion.NO_REQUIERE);
        assertThat(p.getClienteTelefono()).isEqualTo("573159876543");
        assertThat(confirmacionService.cola()).isEmpty();
    }

    @Test
    @DisplayName("si cambia la dirección de un pedido confirmado vuelve a PENDIENTE con evento REABIERTO")
    void edicionReabre() throws Exception {
        enviarFirmado(OpsTestConfig.fixture("shopify-order-cod.json"), "wh-1", "orders/create");
        Long id = pedido1001().getId();
        confirmacionService.registrar(id, "CONFIRMADO", null, null, "laura");

        enviarFirmado(OpsTestConfig.fixture("shopify-order-cod-edited.json"), "wh-4", "orders/updated")
            .andExpect(status().isOk());

        PedidoEntity p = pedido1001();
        assertThat(p.getEstadoConfirmacion()).isEqualTo(EstadoConfirmacion.PENDIENTE);
        assertThat(p.getDireccion()).startsWith("Avenida 33");
        List<EventoConfirmacionEntity> eventos = eventoRepository.findByPedidoIdOrderByCreadoEnAsc(id);
        assertThat(eventos).extracting(EventoConfirmacionEntity::getResultado)
            .containsExactly(ResultadoConfirmacion.CONFIRMADO, ResultadoConfirmacion.REABIERTO);
    }

    @Test
    @DisplayName("una actualización sin cambios no reabre un pedido confirmado")
    void actualizacionSinCambios() throws Exception {
        String json = OpsTestConfig.fixture("shopify-order-cod.json");
        enviarFirmado(json, "wh-1", "orders/create");
        confirmacionService.registrar(pedido1001().getId(), "CONFIRMADO", null, null, "laura");
        enviarFirmado(json, "wh-5", "orders/updated");
        assertThat(pedido1001().getEstadoConfirmacion()).isEqualTo(EstadoConfirmacion.CONFIRMADO);
    }

    @Test
    @DisplayName("orders/cancelled deja el pedido CANCELADO")
    void cancelado() throws Exception {
        enviarFirmado(OpsTestConfig.fixture("shopify-order-cod.json"), "wh-1", "orders/create");
        String cancelado = OpsTestConfig.fixture("shopify-order-cod.json")
            .replace("\"cancelled_at\": null", "\"cancelled_at\": \"2026-12-10T12:00:00-05:00\"");
        enviarFirmado(cancelado, "wh-6", "orders/cancelled").andExpect(status().isOk());
        assertThat(pedido1001().getEstadoConfirmacion()).isEqualTo(EstadoConfirmacion.CANCELADO);
    }

    @Test
    @DisplayName("413 si el cuerpo supera 1 MB")
    void demasiadoGrande() throws Exception {
        String enorme = "{\"x\":\"" + "a".repeat(1_100_000) + "\"}";
        enviarFirmado(enorme, "wh-7", "orders/create").andExpect(status().isPayloadTooLarge());
    }
}
