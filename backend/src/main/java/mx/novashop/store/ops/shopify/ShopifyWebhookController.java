package mx.novashop.store.ops.shopify;

import java.util.Map;
import mx.novashop.store.shared.PayloadTooLargeException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/**
 * Webhooks de pedidos de Shopify (contracts/api.md). Única ruta pública nueva: solo acepta cuerpos
 * con firma HMAC válida. Nunca registra datos del cliente en los logs (Ley 1581).
 */
@RestController
public class ShopifyWebhookController {

    static final int MAX_BYTES = 1_048_576;
    private static final Logger LOGGER = LoggerFactory.getLogger(ShopifyWebhookController.class);

    private final ShopifyWebhookService service;

    public ShopifyWebhookController(ShopifyWebhookService service) {
        this.service = service;
    }

    @PostMapping(value = "/api/webhooks/shopify/orders", consumes = MediaType.ALL_VALUE)
    ResponseEntity<?> recibir(
        @RequestBody byte[] cuerpo,
        @RequestHeader(value = "X-Shopify-Hmac-Sha256", required = false) String firma,
        @RequestHeader(value = "X-Shopify-Topic", required = false) String topic,
        @RequestHeader(value = "X-Shopify-Webhook-Id", required = false) String webhookId,
        @RequestHeader(value = "X-Shopify-Shop-Domain", required = false) String tienda
    ) {
        if (cuerpo.length > MAX_BYTES) {
            throw new PayloadTooLargeException("El cuerpo del webhook supera 1 MB.");
        }
        if (!service.autentico(cuerpo, firma, tienda)) {
            LOGGER.warn("Webhook de Shopify rechazado: firma o tienda inválida (topic={})", topic);
            ProblemDetail problema = ProblemDetail.forStatusAndDetail(
                HttpStatus.UNAUTHORIZED, "Firma inválida.");
            problema.setTitle("No autorizado");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(problema);
        }
        ShopifyWebhookService.Resultado resultado = service.procesar(webhookId, topic, cuerpo);
        LOGGER.info("Webhook de Shopify {} → {}", topic, resultado);
        return ResponseEntity.ok(Map.of("resultado", resultado.name()));
    }
}
