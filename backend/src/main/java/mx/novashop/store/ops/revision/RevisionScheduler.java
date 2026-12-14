package mx.novashop.store.ops.revision;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Calcula la revisión diaria a las 6:00 de Bogotá, antes de que empiece el día (research R-009). */
@Component
public class RevisionScheduler {

    private static final Logger log = LoggerFactory.getLogger(RevisionScheduler.class);

    private final RevisionService service;

    public RevisionScheduler(RevisionService service) {
        this.service = service;
    }

    @Scheduled(cron = "0 0 6 * * *", zone = "America/Bogota")
    public void ejecutar() {
        try {
            RevisionService.Revision r = service.recalcular();
            log.info("Revisión diaria {}: {} sugerencias", r.fecha(), r.sugerencias().size());
        } catch (RuntimeException ex) {
            log.error("No se pudo calcular la revisión diaria", mx.novashop.store.shared.LogSeguro.sinMensajes(ex));
        }
    }
}
