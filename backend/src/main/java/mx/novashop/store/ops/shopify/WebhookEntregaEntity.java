package mx.novashop.store.ops.shopify;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;

/** Entrega de webhook ya procesada (dedupe de reintentos de Shopify, research R-001). */
@Entity
@Table(name = "webhook_entrega")
public class WebhookEntregaEntity {

    @Id
    @Column(name = "webhook_id", length = 80)
    private String webhookId;

    @Column(nullable = false, length = 40)
    private String topic;

    @Column(name = "recibido_en", nullable = false)
    private OffsetDateTime recibidoEn;

    @Column(length = 1_000_000)
    private String payload;

    public WebhookEntregaEntity() {
    }

    public WebhookEntregaEntity(String webhookId, String topic, OffsetDateTime recibidoEn, String payload) {
        this.webhookId = webhookId;
        this.topic = topic;
        this.recibidoEn = recibidoEn;
        this.payload = payload;
    }

    public String getWebhookId() {
        return webhookId;
    }

    public String getTopic() {
        return topic;
    }

    public OffsetDateTime getRecibidoEn() {
        return recibidoEn;
    }

    public String getPayload() {
        return payload;
    }
}
