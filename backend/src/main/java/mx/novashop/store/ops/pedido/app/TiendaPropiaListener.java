package mx.novashop.store.ops.pedido.app;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import mx.novashop.store.order.app.OrderAttribution;
import mx.novashop.store.order.app.OrderPlacedEvent;
import mx.novashop.store.ops.pedido.domain.Canal;
import mx.novashop.store.ops.shared.Textos;
import mx.novashop.store.shared.LogSeguro;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Refleja cada orden de la tienda propia como pedido del canal "Tienda propia" (US6). Corre después
 * de confirmar la orden, en su propia transacción: si falla, la compra del cliente no se ve afectada.
 */
@Component
public class TiendaPropiaListener {

    private static final Logger log = LoggerFactory.getLogger(TiendaPropiaListener.class);

    /** La tienda propia cierra por WhatsApp: no hay nombre del cliente al crear la orden. */
    static final String CLIENTE = "Cliente WhatsApp";

    private final PedidoUpsertService upsertService;
    private final Clock clock;
    private final TransactionTemplate nuevaTransaccion;

    public TiendaPropiaListener(PedidoUpsertService upsertService, Clock clock,
                                PlatformTransactionManager transacciones) {
        this.upsertService = upsertService;
        this.clock = clock;
        this.nuevaTransaccion = new TransactionTemplate(transacciones);
        this.nuevaTransaccion.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @TransactionalEventListener
    public void alCrearOrden(OrderPlacedEvent evento) {
        try {
            nuevaTransaccion.executeWithoutResult(estado -> upsertService.upsert(pedido(evento, clock)));
        } catch (RuntimeException ex) {
            log.error("No se pudo reflejar la orden {} de la tienda propia en el panel", evento.orderId(),
                LogSeguro.sinMensajes(ex));
        }
    }

    /** Los montos de la tienda propia están en centavos hasta la feature 004; el panel usa pesos. */
    static PedidoUpsert pedido(OrderPlacedEvent e, Clock clock) {
        long unitarioCop = Math.round(e.unitPriceCents() / 100.0);
        int cantidad = Math.max(e.quantity(), 1);
        OrderAttribution a = e.attribution();
        PedidoUpsert.Atribucion atribucion = a == null || a.vacia()
            ? PedidoUpsert.Atribucion.VACIA
            : new PedidoUpsert.Atribucion(
                Textos.limpio(a.utmSource(), 80),
                Textos.limpio(a.utmMedium(), 80),
                Textos.limpio(a.utmCampaign(), 40),
                Textos.limpio(a.utmTerm(), 40),
                Textos.limpio(a.utmContent(), 40),
                Textos.limpio(a.fbclid(), 255));
        String clave = Textos.limpio("tienda:" + e.productSlug(), 60);
        return new PedidoUpsert(
            Canal.TIENDA_PROPIA,
            String.valueOf(e.orderId()),
            "NS-" + e.orderId(),
            e.createdAt() == null ? OffsetDateTime.now(clock) : e.createdAt(),
            CLIENTE,
            null, null, null, null,
            unitarioCop * cantidad,
            false,
            false,
            atribucion,
            List.of(new PedidoUpsert.Linea(clave, Textos.limpio(e.productName(), 200), cantidad, unitarioCop)));
    }
}
