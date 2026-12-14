package mx.novashop.store.ops;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

/**
 * Prueba JPA del módulo ops con H2 + Flyway (V1..V3). Usa un pool de conexiones en lugar de la
 * base embebida por defecto: H2 2.4 evalúa las restricciones CHECK de texto con la sesión que las
 * creó (la de Flyway), que sin pool se cierra y provoca "The database has been closed".
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@DataJpaTest
@TestPropertySource(properties = {
    "spring.test.database.replace=none",
    "spring.datasource.url=jdbc:h2:mem:ops;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa",
    "spring.datasource.password="
})
@Import(OpsTestConfig.class)
public @interface OpsJpaTest {
}
