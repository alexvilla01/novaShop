package mx.novashop.store.ops.shared;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** Extrae los parámetros de query de una URL absoluta o relativa (atribución, research R-003). */
public final class UrlParams {

    private UrlParams() {
    }

    public static Map<String, String> de(String url) {
        Map<String, String> params = new HashMap<>();
        if (url == null) {
            return params;
        }
        int inicio = url.indexOf('?');
        if (inicio < 0) {
            return params;
        }
        String query = url.substring(inicio + 1);
        int hash = query.indexOf('#');
        if (hash >= 0) {
            query = query.substring(0, hash);
        }
        for (String par : query.split("&")) {
            if (par.isEmpty()) {
                continue;
            }
            int igual = par.indexOf('=');
            String clave = igual < 0 ? par : par.substring(0, igual);
            String valor = igual < 0 ? "" : par.substring(igual + 1);
            try {
                params.putIfAbsent(
                    URLDecoder.decode(clave, StandardCharsets.UTF_8).toLowerCase(java.util.Locale.ROOT),
                    URLDecoder.decode(valor, StandardCharsets.UTF_8));
            } catch (IllegalArgumentException ex) {
                // parámetro mal codificado: se ignora
            }
        }
        return params;
    }
}
