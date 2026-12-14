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
}
