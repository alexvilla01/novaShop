package mx.novashop.store;

import static org.assertj.core.api.Assertions.assertThat;

import mx.novashop.store.ops.costos.CostoService;
import mx.novashop.store.ops.pedido.app.CostoLookup;
import mx.novashop.store.ops.shared.OpsProperties;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Arranca el contexto completo de Spring (H2 + Flyway): detecta errores de cableado de beans y de
 * configuración que las pruebas por capas no ven, como constructores ambiguos.
 */
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:arranque;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "novashop.ops.dropi.columnas=numero=pedido shopify",
    "novashop.ops.dropi.estados=Entrega exitosa=ENTREGADO"
})
public class ArranqueAplicacionTest {

    @Autowired
    CostoLookup lookup;

    @Autowired
    OpsProperties props;

    @Test
    @org.junit.jupiter.api.DisplayName("El contexto arranca, usa CostoService como CostoLookup y lee la config de Dropi")
    void arranca() {
        assertThat(lookup).isInstanceOf(CostoService.class);
        assertThat(props.dropi().estados()).contains("Entrega exitosa");
    }

    @Autowired
    org.springframework.context.ApplicationEventPublisher eventos;

    @Autowired
    org.springframework.transaction.PlatformTransactionManager transacciones;

    @Autowired
    mx.novashop.store.ops.pedido.repo.PedidoRepository pedidos;

    @Test
    @org.junit.jupiter.api.DisplayName("Una orden de la tienda propia aparece como pedido del canal Tienda propia al confirmarse")
    void tiendaPropia() {
        var atribucion = new mx.novashop.store.order.app.OrderAttribution("facebook", "paid", "123", null, "456", "fb.1");
        new org.springframework.transaction.support.TransactionTemplate(transacciones).executeWithoutResult(t ->
            eventos.publishEvent(new mx.novashop.store.order.app.OrderPlacedEvent(990_001L, 5L, "lampara", "Lámpara",
                7_990_000, 1, java.time.OffsetDateTime.parse("2026-12-10T10:00:00-05:00"), atribucion)));

        var pedido = pedidos.findByCanalAndExternoId(mx.novashop.store.ops.pedido.domain.Canal.TIENDA_PROPIA, "990001")
            .orElseThrow();
        assertThat(pedido.getNumero()).isEqualTo("NS-990001");
        assertThat(pedido.getTotalCop()).isEqualTo(79_900L);
        assertThat(pedido.getEstadoConfirmacion())
            .isEqualTo(mx.novashop.store.ops.pedido.domain.EstadoConfirmacion.NO_REQUIERE);
        assertThat(pedido.getCampanaId()).isEqualTo("123");
        assertThat(pedido.getAnuncioId()).isEqualTo("456");
        assertThat(pedido.getFbclid()).isEqualTo("fb.1");
        assertThat(pedido.getFleteCop()).as("la tienda propia no usa fletes de Dropi").isNull();

        new org.springframework.transaction.support.TransactionTemplate(transacciones).executeWithoutResult(t ->
            eventos.publishEvent(new mx.novashop.store.order.app.OrderPlacedEvent(990_001L, 5L, "lampara", "Lámpara",
                7_990_000, 1, java.time.OffsetDateTime.parse("2026-12-10T10:00:00-05:00"), null)));
        assertThat(pedidos.findAll().stream()
            .filter(p -> p.getCanal() == mx.novashop.store.ops.pedido.domain.Canal.TIENDA_PROPIA).count())
            .as("idempotente por id de orden").isEqualTo(1);
    }
}
