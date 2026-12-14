package mx.novashop.store.ops.shared;

import java.util.List;

/**
 * Resultado de una importación (contracts/api.md). {@code referencia} es el número de pedido, la
 * guía o el id de anuncio: nunca nombres ni teléfonos (Ley 1581).
 */
public record ResumenImportacion(
    Long id,
    TipoImportacion tipo,
    int filasTotal,
    int filasOk,
    int filasSinCoincidencia,
    int filasError,
    List<Problema> problemas
) {

    /** Máximo de problemas devueltos en la respuesta; el resto se cuenta en los totales. */
    public static final int MAX_PROBLEMAS = 500;

    public record Problema(int fila, String referencia, String motivo) {
    }

    /** Texto plano para la columna {@code importacion.detalle}: una línea por problema. */
    public static String detalle(List<Problema> problemas) {
        StringBuilder sb = new StringBuilder();
        for (Problema p : problemas) {
            String linea = "Fila " + p.fila() + " · " + p.referencia() + " · " + p.motivo() + "\n";
            if (sb.length() + linea.length() > ImportacionEntity.MAX_DETALLE) {
                break;
            }
            sb.append(linea);
        }
        return sb.toString();
    }
}
