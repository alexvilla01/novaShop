package mx.novashop.store.ops.logistica;

import java.time.LocalDate;
import mx.novashop.store.ops.pedido.domain.EstadoLogistico;

/**
 * Fila normalizada de estado logístico, venga de un archivo de Dropi o de una futura API
 * ({@link LogisticsStatusSource}). {@code estado} es null si el texto de Dropi no tiene equivalencia;
 * {@code error} trae el motivo si la fila no se pudo interpretar.
 */
public record FilaLogistica(
    int fila,
    String numero,
    String guia,
    String estadoTexto,
    EstadoLogistico estado,
    Long fleteCop,
    Long fleteDevolucionCop,
    String telefono,
    LocalDate fecha,
    String error
) {
}
