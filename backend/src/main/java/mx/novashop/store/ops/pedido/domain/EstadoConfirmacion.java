package mx.novashop.store.ops.pedido.domain;

/** Estados de la cola de confirmación por WhatsApp (data-model.md "Confirmación"). */
public enum EstadoConfirmacion {
    PENDIENTE,
    CONFIRMADO,
    NO_CONTESTA,
    SIN_CONFIRMAR,
    CANCELADO,
    /** Pago anticipado: no pasa por la cola. */
    NO_REQUIERE;

    /** Puede despacharse (FR-010). */
    public boolean listoParaDespacho() {
        return this == CONFIRMADO || this == NO_REQUIERE;
    }
}
