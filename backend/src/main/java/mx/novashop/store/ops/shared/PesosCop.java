package mx.novashop.store.ops.shared;

/** Formato es-CO de pesos colombianos sin decimales: 159800 → "$159.800". */
public final class PesosCop {

    private PesosCop() {
    }

    public static String formato(long pesos) {
        String signo = pesos < 0 ? "-" : "";
        String digitos = Long.toString(Math.abs(pesos));
        StringBuilder sb = new StringBuilder();
        int cuenta = 0;
        for (int i = digitos.length() - 1; i >= 0; i--) {
            sb.append(digitos.charAt(i));
            if (++cuenta % 3 == 0 && i > 0) {
                sb.append('.');
            }
        }
        return signo + "$" + sb.reverse();
    }
}
