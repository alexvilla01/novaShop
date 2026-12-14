package mx.novashop.store.ops.pedido.app;

import java.time.OffsetDateTime;
import java.util.List;
import mx.novashop.store.ops.pedido.domain.Canal;

/** Datos normalizados de un pedido entrante (Shopify o tienda propia) para el upsert idempotente. */
public record PedidoUpsert(
    Canal canal,
    String externoId,
    String numero,
    OffsetDateTime creadoEn,
    String clienteNombre,
    String telefonoOriginal,
    String ciudad,
    String departamento,
    String direccion,
    long totalCop,
    boolean contraEntrega,
    boolean canceladoEnOrigen,
    Atribucion atribucion,
    List<Linea> lineas
) {

    public record Atribucion(
        String utmSource,
        String utmMedium,
        String campanaId,
        String conjuntoId,
        String anuncioId,
        String fbclid
    ) {

        public static final Atribucion VACIA = new Atribucion(null, null, null, null, null, null);
    }

    /** Línea; {@code clave} identifica el producto para su costo (SKU o variante). */
    public record Linea(String clave, String nombre, int cantidad, long precioUnitarioCop) {
    }
}
