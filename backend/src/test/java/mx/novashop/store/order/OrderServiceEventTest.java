package mx.novashop.store.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import mx.novashop.store.order.app.OrderAttribution;
import mx.novashop.store.order.app.OrderPlacedEvent;
import mx.novashop.store.order.app.OrderService;
import mx.novashop.store.order.domain.OrderEntity;
import mx.novashop.store.order.repo.OrderRepository;
import mx.novashop.store.product.domain.ProductEntity;
import mx.novashop.store.product.repo.ProductRepository;
import mx.novashop.store.wa.WaLinkGenerator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

/** La orden de la tienda propia publica OrderPlacedEvent con su atribución (US6). */
class OrderServiceEventTest {

    @Test
    @DisplayName("createOrder publica el evento con producto, precio y atribución")
    void publicaEvento() {
        ProductRepository productos = mock(ProductRepository.class);
        OrderRepository ordenes = mock(OrderRepository.class);
        WaLinkGenerator wa = mock(WaLinkGenerator.class);
        ApplicationEventPublisher eventos = mock(ApplicationEventPublisher.class);
        ProductEntity producto = mock(ProductEntity.class);
        when(producto.getId()).thenReturn(5L);
        when(producto.getSlug()).thenReturn("lampara");
        when(producto.getName()).thenReturn("Lámpara");
        when(producto.getPriceCents()).thenReturn(7_990_000);
        when(producto.getStock()).thenReturn(3);
        when(productos.findBySlugAndIsActiveTrue("lampara")).thenReturn(Optional.of(producto));
        when(ordenes.save(any(OrderEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        when(wa.buildLink(any(), any(), any())).thenReturn("https://wa.me/1");

        OrderAttribution atribucion = new OrderAttribution("facebook", null, "123", null, "456", null);
        new OrderService(productos, ordenes, wa, eventos).createOrder("lampara", atribucion);

        ArgumentCaptor<OrderPlacedEvent> captor = ArgumentCaptor.forClass(OrderPlacedEvent.class);
        verify(eventos).publishEvent(captor.capture());
        OrderPlacedEvent e = captor.getValue();
        assertThat(e.productId()).isEqualTo(5L);
        assertThat(e.productSlug()).isEqualTo("lampara");
        assertThat(e.unitPriceCents()).isEqualTo(7_990_000);
        assertThat(e.quantity()).isEqualTo(1);
        assertThat(e.attribution()).isEqualTo(atribucion);
    }
}
