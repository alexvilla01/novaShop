package mx.novashop.store.order.app;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Parámetros de campaña con los que llegó el visitante a la tienda propia (FR-005). Opcional; cada
 * campo se recorta a 255 caracteres y los campos desconocidos se ignoran (contracts/api.md).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record OrderAttribution(
    String utmSource,
    String utmMedium,
    String utmCampaign,
    String utmTerm,
    String utmContent,
    String fbclid
) {

    public static final int MAX = 255;

    public OrderAttribution {
        utmSource = limpio(utmSource);
        utmMedium = limpio(utmMedium);
        utmCampaign = limpio(utmCampaign);
        utmTerm = limpio(utmTerm);
        utmContent = limpio(utmContent);
        fbclid = limpio(fbclid);
    }

    public boolean vacia() {
        return utmSource == null && utmMedium == null && utmCampaign == null && utmTerm == null
            && utmContent == null && fbclid == null;
    }

    private static String limpio(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        String t = valor.trim();
        return t.length() > MAX ? t.substring(0, MAX) : t;
    }
}
