package mx.novashop.store.ops.pedido.domain;

/** Estado de entrega informado por Dropi (data-model.md "Logística"). */
public enum EstadoLogistico {
    SIN_DESPACHAR,
    DESPACHADO,
    EN_TRANSITO,
    NOVEDAD,
    ENTREGADO,
    DEVUELTO;

    public boolean esFinal() {
        return this == ENTREGADO || this == DEVUELTO;
    }

    public boolean enCurso() {
        return this == DESPACHADO || this == EN_TRANSITO || this == NOVEDAD;
    }
}
