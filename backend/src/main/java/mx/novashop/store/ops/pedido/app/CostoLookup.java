package mx.novashop.store.ops.pedido.app;

import java.time.LocalDate;
import java.util.Optional;

/**
 * Puerto para congelar costos al crear un pedido (FR-014). La implementación completa llega con
 * la historia US4 (costos); mientras tanto {@link #SIN_COSTOS} deja los costos en "pendiente".
 */
public interface CostoLookup {

    /** Costo de proveedor por unidad para la clave (SKU/variante). */
    Optional<Long> costoUnitario(String clave);

    /** Id de producto_costo para la clave, si existe. */
    Optional<Long> productoCostoId(String clave);

    /** Comisión de recaudo para un total de pedido en la fecha dada. */
    long comision(long totalCop, LocalDate fecha);

    /** Flete de ida por defecto vigente en la fecha. */
    long fleteDefecto(LocalDate fecha);

    /** Flete de devolución por defecto vigente en la fecha. */
    long fleteDevolucionDefecto(LocalDate fecha);

    CostoLookup SIN_COSTOS = new CostoLookup() {
        @Override
        public Optional<Long> costoUnitario(String clave) {
            return Optional.empty();
        }

        @Override
        public Optional<Long> productoCostoId(String clave) {
            return Optional.empty();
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
