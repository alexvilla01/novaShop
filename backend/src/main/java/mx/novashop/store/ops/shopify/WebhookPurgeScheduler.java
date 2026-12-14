package mx.novashop.store.ops.shopify;

import java.time.Clock;
import java.time.OffsetDateTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Purga diaria del cuerpo crudo de los webhooks de Shopify con más de 30 días (research R-010, Ley 1581):
 * contiene nombre, teléfono y dirección del cliente y solo se guarda para depuración.
 */
@Component
public class WebhookPurgeScheduler {

    static final int DIAS_RETENCION = 30;

    private static final Logger log = LoggerFactory.getLogger(WebhookPurgeScheduler.class);

    private final WebhookEntregaRepository repository;
    private final Clock clock;

    public WebhookPurgeScheduler(WebhookEntregaRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Scheduled(cron = "0 30 3 * * *", zone = "America/Bogota")
    @Transactional
    public int purgar() {
        int purgados = repository.purgarPayloadAntesDe(OffsetDateTime.now(clock).minusDays(DIAS_RETENCION));
        if (purgados > 0) {
            log.info("Purgado el cuerpo de {} webhooks de Shopify con más de {} días", purgados, DIAS_RETENCION);
        }
        return purgados;
    }
}
