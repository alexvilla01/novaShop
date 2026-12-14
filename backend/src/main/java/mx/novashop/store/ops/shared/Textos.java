package mx.novashop.store.ops.shared;

/** Utilidades de texto para respetar las longitudes de columna del modelo. */
public final class Textos {

    private Textos() {
    }

    /** Devuelve null si está vacío; recorta espacios y trunca a {@code max} caracteres. */
    public static String limpio(String valor, int max) {
        if (valor == null) {
            return null;
        }
        String t = valor.trim();
        if (t.isEmpty()) {
            return null;
        }
        return t.length() > max ? t.substring(0, max) : t;
    }
}
