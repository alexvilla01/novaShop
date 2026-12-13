package mx.novashop.store.ops.shopify;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import mx.novashop.store.ops.OpsTestConfig;
import mx.novashop.store.ops.pedido.app.PedidoUpsert;
import mx.novashop.store.ops.shared.OpsProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

public class ShopifyOrderMapperTest {

    private final ObjectMapper json = JsonMapper.builder().build();
    private final ShopifyOrderMapper mapper = new ShopifyOrderMapper(
        new OpsProperties.Shopify(null, null, null, null, null).codGatewaysNormalizados());

    private JsonNode fixture(String nombre) {
        return json.readTree(OpsTestConfig.fixture(nombre));
    }

    @Test
    @DisplayName("extrae utm_* y fbclid de landing_site")
    void atribucion() {
        PedidoUpsert p = mapper.map(fixture("shopify-order-cod.json"));
        assertThat(p.atribucion().utmSource()).isEqualTo("facebook");
        assertThat(p.atribucion().utmMedium()).isEqualTo("paid");
        assertThat(p.atribucion().campanaId()).isEqualTo("120200000000001");
        assertThat(p.atribucion().conjuntoId()).isEqualTo("120200000000101");
        assertThat(p.atribucion().anuncioId()).isEqualTo("120200000001001");
        assertThat(p.atribucion().fbclid()).isEqualTo("IwAR0abc123");
    }

    @Test
    @DisplayName("sin parámetros en la URL de llegada la atribución queda vacía")
    void sinAtribucion() {
        PedidoUpsert p = mapper.map(fixture("shopify-order-prepaid.json"));
        assertThat(p.atribucion()).isEqualTo(PedidoUpsert.Atribucion.VACIA);
    }

    @Test
    @DisplayName("contra entrega por nombre de pasarela sin importar mayúsculas ni tildes")
    void contraEntregaPorPasarela() {
        JsonNode cod = json.readTree("{\"payment_gateway_names\":[\"PAGO CONTRA ENTREGA\"]}");
        JsonNode cod2 = json.readTree("{\"payment_gateway_names\":[\"Cash on Delivery (COD)\"]}");
        JsonNode prepago = json.readTree("{\"payment_gateway_names\":[\"Mercado Pago\"],\"financial_status\":\"pending\"}");
        assertThat(mapper.esContraEntrega(cod)).isTrue();
        assertThat(mapper.esContraEntrega(cod2)).isTrue();
        assertThat(mapper.esContraEntrega(prepago)).isFalse();
    }

    @Test
    @DisplayName("sin pasarela y con estado pending se trata como contra entrega")
    void pendingSinPasarela() {
        JsonNode pending = json.readTree("{\"payment_gateway_names\":[],\"financial_status\":\"pending\"}");
        assertThat(mapper.esContraEntrega(pending)).isTrue();
    }

    @Test
    @DisplayName("montos con decimales se redondean a pesos enteros")
    void pesos() {
        assertThat(ShopifyOrderMapper.pesos("79900.00")).isEqualTo(79_900L);
        assertThat(ShopifyOrderMapper.pesos("79900.50")).isEqualTo(79_901L);
    }

    @Test
    @DisplayName("teléfono desde la dirección de envío o, si falta, desde el cliente")
    void telefono() {
        assertThat(mapper.map(fixture("shopify-order-cod.json")).telefonoOriginal()).isEqualTo("300 123 4567");
        assertThat(mapper.map(fixture("shopify-order-prepaid.json")).telefonoOriginal()).isEqualTo("+57 315 987 6543");
    }

    @Test
    @DisplayName("líneas con SKU como clave de costo y nombre con variante")
    void lineas() {
        List<PedidoUpsert.Linea> lineas = mapper.map(fixture("shopify-order-cod.json")).lineas();
        assertThat(lineas).hasSize(2);
        assertThat(lineas.get(0).clave()).isEqualTo("MASAJ-CERV-01");
        assertThat(lineas.get(0).nombre()).isEqualTo("Masajeador cervical portátil - Negro");
        assertThat(lineas.get(1).nombre()).isEqualTo("Cojín lumbar");
    }
}
