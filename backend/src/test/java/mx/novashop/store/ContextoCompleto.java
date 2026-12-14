package mx.novashop.store;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Contexto completo de Spring con H2 + Flyway. Las pruebas que lo usan comparten la misma configuración,
 * así que Spring arranca el contexto una sola vez para todas.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:arranque;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "novashop.ops.dropi.columnas=numero=pedido shopify",
    "novashop.ops.dropi.estados=Entrega exitosa=ENTREGADO"
})
public @interface ContextoCompleto {
}
