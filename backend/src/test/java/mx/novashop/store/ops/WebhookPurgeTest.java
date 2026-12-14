package mx.novashop.store.ops;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.OffsetDateTime;
import mx.novashop.store.ops.shopify.WebhookEntregaEntity;
import mx.novashop.store.ops.shopify.WebhookEntregaRepository;
import mx.novashop.store.ops.shopify.WebhookPurgeScheduler;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Purga del cuerpo crudo de los webhooks con más de 30 días (T063, research R-010). */
@OpsJpaTest
public class WebhookPurgeTest {

    @Autowired
    private WebhookPurgeScheduler scheduler;

    @Autowired
    private WebhookEntregaRepository repository;

    @Test
    @DisplayName("Borra el payload de más de 30 días y conserva el id para seguir deduplicando")
    void purga() {
        // El reloj de prueba marca 2026-12-10T20:00Z: el límite es 2026-11-10T20:00Z.
        repository.save(new WebhookEntregaEntity("viejo", "orders/create",
            OffsetDateTime.parse("2026-11-01T10:00:00Z"), "{\"customer\":\"x\"}"));
        repository.save(new WebhookEntregaEntity("reciente", "orders/create",
            OffsetDateTime.parse("2026-11-20T10:00:00Z"), "{\"customer\":\"y\"}"));
        repository.flush();

        assertThat(scheduler.purgar()).isEqualTo(1);
        assertThat(scheduler.purgar()).as("idempotente").isZero();

        assertThat(repository.findById("viejo")).get().extracting(WebhookEntregaEntity::getPayload).isNull();
        assertThat(repository.findById("reciente")).get().extracting(WebhookEntregaEntity::getPayload).isNotNull();
    }
}
