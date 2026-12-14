package mx.novashop.store.ops.shopify;

import java.time.OffsetDateTime;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WebhookEntregaRepository extends JpaRepository<WebhookEntregaEntity, String> {

    /** Borra el cuerpo crudo de los avisos anteriores a {@code limite}; el id se conserva para la deduplicación. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update WebhookEntregaEntity w set w.payload = null where w.recibidoEn < :limite and w.payload is not null")
    int purgarPayloadAntesDe(@Param("limite") OffsetDateTime limite);
}
