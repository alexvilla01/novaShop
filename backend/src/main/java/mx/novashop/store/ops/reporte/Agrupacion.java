package mx.novashop.store.ops.reporte;

import java.util.Locale;
import mx.novashop.store.shared.InvalidRequestException;

/** Dimensión por la que se agrupa el reporte de rentabilidad (FR-018). */
public enum Agrupacion {
    PRODUCTO,
    CAMPANA,
    ANUNCIO,
    CANAL;

    public static Agrupacion de(String valor) {
        if (valor == null || valor.isBlank()) {
            return ANUNCIO;
        }
        try {
            return valueOf(valor.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new InvalidRequestException("Agrupación no válida: usa producto, campana, anuncio o canal.");
        }
    }

    public String parametro() {
        return name().toLowerCase(Locale.ROOT);
    }
}
