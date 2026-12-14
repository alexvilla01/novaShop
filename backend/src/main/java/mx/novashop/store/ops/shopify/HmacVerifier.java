package mx.novashop.store.ops.shopify;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Verifica la firma de los webhooks de Shopify: HMAC-SHA256 del cuerpo crudo en base64 (research R-001). */
public final class HmacVerifier {

    private HmacVerifier() {
    }

    public static boolean valido(byte[] cuerpo, String firmaBase64, String secreto) {
        if (cuerpo == null || firmaBase64 == null || firmaBase64.isBlank()
            || secreto == null || secreto.isBlank()) {
            return false;
        }
        byte[] esperada = firmar(cuerpo, secreto);
        byte[] recibida;
        try {
            recibida = Base64.getDecoder().decode(firmaBase64.trim());
        } catch (IllegalArgumentException ex) {
            return false;
        }
        return MessageDigest.isEqual(esperada, recibida);
    }

    public static String firmaBase64(byte[] cuerpo, String secreto) {
        return Base64.getEncoder().encodeToString(firmar(cuerpo, secreto));
    }

    private static byte[] firmar(byte[] cuerpo, String secreto) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secreto.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return mac.doFinal(cuerpo);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("HmacSHA256 no disponible", ex);
        }
    }
}
