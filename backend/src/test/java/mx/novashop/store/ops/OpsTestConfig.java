package mx.novashop.store.ops;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import mx.novashop.store.ops.pedido.app.ConfirmacionService;
import mx.novashop.store.ops.pedido.app.PedidoUpsertService;
import mx.novashop.store.ops.shared.OpsProperties;
import mx.novashop.store.ops.shopify.ShopifyOrderMapper;
import mx.novashop.store.ops.shopify.ShopifyWebhookService;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/** Beans del módulo ops para pruebas con JPA real (H2 + Flyway). */
@TestConfiguration
@Import({
    PedidoUpsertService.class,
    ConfirmacionService.class,
    ShopifyWebhookService.class,
    mx.novashop.store.ops.reporte.GastoConsulta.class,
    mx.novashop.store.ops.reporte.ReporteService.class,
    mx.novashop.store.ops.costos.CostoService.class,
    mx.novashop.store.ops.logistica.DropiImportService.class,
    mx.novashop.store.ops.ads.MetaSpendImportService.class,
    mx.novashop.store.ops.shopify.WebhookPurgeScheduler.class,
    mx.novashop.store.ops.revision.RevisionService.class
})
public class OpsTestConfig {

    public static final String SECRETO = "secreto-de-prueba";
    public static final String TIENDA = "novashop-co.myshopify.com";
    /** 10 dic 2026, 15:00 en Bogotá. */
    public static final Instant AHORA = Instant.parse("2026-12-10T20:00:00Z");

    @Bean
    Clock opsClock() {
        return Clock.fixed(AHORA, ZoneId.of("America/Bogota"));
    }

    @Bean
    OpsProperties opsProperties() {
        return new OpsProperties(
            "America/Bogota",
            new OpsProperties.Shopify(TIENDA, SECRETO, null, null, null),
            new OpsProperties.Confirm(3, 4));
    }

    @Bean
    ObjectMapper objectMapper() {
        return JsonMapper.builder().build();
    }

    @Bean
    ShopifyOrderMapper shopifyOrderMapper(OpsProperties props) {
        return new ShopifyOrderMapper(props.shopify().codGatewaysNormalizados());
    }

    public static String fixture(String nombre) {
        try (InputStream in = OpsTestConfig.class.getResourceAsStream("/fixtures/ops/" + nombre)) {
            if (in == null) {
                throw new IllegalStateException("Fixture no encontrado: " + nombre);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
