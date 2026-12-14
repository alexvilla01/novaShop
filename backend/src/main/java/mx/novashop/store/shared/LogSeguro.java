package mx.novashop.store.shared;

/**
 * Prepara excepciones para el log sin datos personales (Ley 1581). Los mensajes de error de la base de
 * datos pueden copiar valores de la fila (Postgres: "Failing row contains (...)", "Key (...)=(...)"),
 * así que se registra la clase de cada causa y la traza, pero no sus mensajes.
 */
public final class LogSeguro {

    private LogSeguro() {
    }

    /** Copia de {@code ex} con la misma traza y cadena de causas, cuyos mensajes son solo el nombre de la clase. */
    public static Throwable sinMensajes(Throwable ex) {
        java.util.List<Throwable> cadena = new java.util.ArrayList<>();
        java.util.Set<Throwable> vistas = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (Throwable t = ex; t != null && vistas.add(t); t = t.getCause()) {
            cadena.add(t);
        }
        Throwable copia = null;
        for (int i = cadena.size() - 1; i >= 0; i--) {
            Throwable original = cadena.get(i);
            Throwable limpia = new Throwable(original.getClass().getName(), copia, false, true) {
                @Override
                public String toString() {
                    return getMessage();
                }
            };
            limpia.setStackTrace(original.getStackTrace());
            copia = limpia;
        }
        return copia;
    }
}
