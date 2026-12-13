package mx.novashop.store.ops.shopify;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.OffsetDateTime;
import mx.novashop.store.ops.pedido.app.PedidoUpsertService;
import mx.novashop.store.ops.shared.OpsProperties;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Procesa un webhook de pedido ya autenticado: dedupe por X-Shopify-Webhook-Id y upsert del pedido
 * en la misma transacción (research R-001).
 */
@Service
public class ShopifyWebhookService {

    public enum Resultado { PROCESADO, DUPLICADO, IGNORADO }

    private final WebhookEntregaRepository entregaRepository;
    private final ShopifyOrderMapper mapper;
    private final PedidoUpsertService upsertService;
    private final ObjectMapper objectMapper;
    private final OpsProperties props;
    private final Clock clock;

    public ShopifyWebhookService(
        WebhookEntregaRepository entregaRepository,
        ShopifyOrderMapper mapper,
        PedidoUpsertService upsertService,
        ObjectMapper objectMapper,
        OpsProperties props,
        Clock clock
    ) {
        this.entregaRepository = entregaRepository;
        this.mapper = mapper;
        this.upsertService = upsertService;
        this.objectMapper = objectMapper;
        this.props = props;
        this.clock = clock;
    }

    /** Valida firma y tienda de origen. */
    public boolean autentico(byte[] cuerpo, String firma, String tienda) {
        OpsProperties.Shopify cfg = props.shopify();
        if (!cfg.webhookConfigurado()) {
            return false;
        }
        boolean tiendaOk = cfg.store() == null || cfg.store().isBlank()
            || cfg.store().equalsIgnoreCase(tienda == null ? "" : tienda.trim());
        return tiendaOk && HmacVerifier.valido(cuerpo, firma, cfg.webhookSecret());
    }

    @Transactional
    public Resultado procesar(String webhookId, String topic, byte[] cuerpo) {
        if (topic == null || !topic.startsWith("orders/")) {
            return Resultado.IGNORADO;
        }
        if (webhookId != null && entregaRepository.existsById(webhookId)) {
            return Resultado.DUPLICADO;
        }
        String json = new String(cuerpo, StandardCharsets.UTF_8);
        JsonNode order = objectMapper.readTree(json);
        upsertService.upsert(mapper.map(order));
        if (webhookId != null) {
            entregaRepository.save(new WebhookEntregaEntity(
                webhookId.length() > 80 ? webhookId.substring(0, 80) : webhookId,
                topic.length() > 40 ? topic.substring(0, 40) : topic,
                OffsetDateTime.now(clock),
                json));
        }
        return Resultado.PROCESADO;
    }
}
