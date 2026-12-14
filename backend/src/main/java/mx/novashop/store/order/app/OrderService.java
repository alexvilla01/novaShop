package mx.novashop.store.order.app;

import mx.novashop.store.order.domain.OrderEntity;
import mx.novashop.store.order.repo.OrderRepository;
import mx.novashop.store.product.domain.ProductEntity;
import mx.novashop.store.product.repo.ProductRepository;
import mx.novashop.store.shared.ProductUnavailableException;
import mx.novashop.store.shared.ResourceNotFoundException;
import mx.novashop.store.wa.WaLinkGenerator;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Regla central del embudo (FR-005/FR-006/FR-007): validar disponibilidad,
 * persistir la orden preliminar con snapshot del precio vigente y devolver
 * el deep link de WhatsApp en una única llamada atómica.
 */
@Service
public class OrderService {

    public record OrderCreated(Long orderId, String whatsappUrl) {
    }

    private static final String NO_DISPONIBLE =
        "Este producto no está disponible en este momento.";
    private static final String NO_ENCONTRADO =
        "El producto que buscas no existe o ya no está disponible.";

    private final ProductRepository productRepository;
    private final OrderRepository orderRepository;
    private final WaLinkGenerator waLinkGenerator;
    private final ApplicationEventPublisher events;

    public OrderService(
        ProductRepository productRepository,
        OrderRepository orderRepository,
        WaLinkGenerator waLinkGenerator,
        ApplicationEventPublisher events
    ) {
        this.productRepository = productRepository;
        this.orderRepository = orderRepository;
        this.waLinkGenerator = waLinkGenerator;
        this.events = events;
    }

    /**
     * Crea la orden y publica {@link OrderPlacedEvent} con la atribución de campaña (US6); el panel
     * de control la procesa cuando la transacción se confirma.
     */
    @Transactional
    public OrderCreated createOrder(String productSlug, OrderAttribution attribution) {
        ProductEntity product = productRepository
            .findBySlugAndIsActiveTrue(productSlug)
            .orElseThrow(() -> new ResourceNotFoundException(NO_ENCONTRADO));
        if (product.getStock() == null || product.getStock() <= 0) {
            throw new ProductUnavailableException(NO_DISPONIBLE);
        }

        OrderEntity order = new OrderEntity();
        order.setProduct(product);
        order.setProductName(product.getName());
        order.setUnitPriceCents(product.getPriceCents());
        order.setQuantity(1);
        OrderEntity saved = orderRepository.save(order);
        events.publishEvent(new OrderPlacedEvent(saved.getId(), product.getId(), product.getSlug(),
            product.getName(), product.getPriceCents(), saved.getQuantity(), saved.getCreatedAt(), attribution));

        String whatsappUrl = waLinkGenerator.buildLink(
            product.getName(), product.getPriceCents(), product.getSlug());
        return new OrderCreated(saved.getId(), whatsappUrl);
    }
}
