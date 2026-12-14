package mx.novashop.store.ops.pedido.app;

import java.time.LocalDate;

/**
 * Puerto para congelar costos al crear un pedido (FR-014). Lo implementa
 * {@code mx.novashop.store.ops.costos.CostoService}; {@link #SIN_COSTOS} deja todo en "pendiente".
 */
public interface CostoLookup {

    /** Costo de una línea: id de producto_costo y costo unitario vigente (null = pendiente). */
    record CostoLinea(Long productoCostoId, Long costoUnitarioCop) {
    }

    /**
     * Costo vigente para la clave (SKU/variante). Si la clave es nueva, la registra con costo
     * pendiente (FR-019) y guarda el nombre más reciente.
     */
    CostoLinea linea(String clave, String nombre);

    /** Comisión de recaudo para un total de pedido en la fecha dada. */
    long comision(long totalCop, LocalDate fecha);

    /** Flete de ida por defecto vigente en la fecha. */
    long fleteDefecto(LocalDate fecha);

    /** Flete de devolución por defecto vigente en la fecha. */
    long fleteDevolucionDefecto(LocalDate fecha);

    CostoLookup SIN_COSTOS = new CostoLookup() {
        @Override
        public CostoLinea linea(String clave, String nombre) {
            return new CostoLinea(null, null);
        }

        @Override
        public long comision(long totalCop, LocalDate fecha) {
            return 0L;
        }

        @Override
        public long fleteDefecto(LocalDate fecha) {
            return 0L;
        }

        @Override
        public long fleteDevolucionDefecto(LocalDate fecha) {
            return 0L;
        }
    };
}
