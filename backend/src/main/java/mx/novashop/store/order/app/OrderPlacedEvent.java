package mx.novashop.store.order.app;

import java.time.OffsetDateTime;

/**
 * Se publica al crear una orden de la tienda propia. El panel de control la refleja como pedido del
 * canal "Tienda propia" (US6) sin que el módulo de órdenes dependa del panel.
 */
public record OrderPlacedEvent(
    Long orderId,
    Long productId,
    String productSlug,
    String productName,
    int unitPriceCents,
    int quantity,
    OffsetDateTime createdAt,
    OrderAttribution attribution
) {
}
