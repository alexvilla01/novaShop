package mx.novashop.store.ops.shared;

import java.text.Normalizer;
import java.util.Locale;

/** Normaliza texto para comparaciones: sin tildes, minúsculas y espacios colapsados. */
public final class TextoNormalizado {

    private TextoNormalizado() {
    }

    public static String normalizar(String valor) {
        if (valor == null) {
            return "";
        }
        String sinTildes = Normalizer.normalize(valor, Normalizer.Form.NFD)
            .replaceAll("\\p{M}", "");
        return sinTildes.toLowerCase(Locale.ROOT).trim().replaceAll("\\s+", " ");
    }
}
