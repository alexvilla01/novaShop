package mx.novashop.store.ops.shared;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import mx.novashop.store.shared.InvalidRequestException;
import mx.novashop.store.shared.PayloadTooLargeException;

/** Archivo subido para importar: valida tamaño y formato, decodifica el texto y calcula su hash. */
public record ArchivoImportado(String nombre, String texto, String sha256) {

    public static final long MAX_BYTES = 10L * 1024 * 1024;
    private static final Charset WINDOWS_1252 = Charset.forName("windows-1252");

    public static ArchivoImportado de(String nombre, byte[] contenido) {
        if (contenido == null || contenido.length == 0) {
            throw new InvalidRequestException("El archivo está vacío.");
        }
        if (contenido.length > MAX_BYTES) {
            throw new PayloadTooLargeException("El archivo supera el máximo de 10 MB.");
        }
        if (contenido.length > 1 && contenido[0] == 'P' && contenido[1] == 'K') {
            throw new InvalidRequestException(
                "El archivo parece ser de Excel (.xlsx). Ábrelo y guárdalo como CSV antes de importarlo.");
        }
        String limpio = Textos.limpio(nombre, 200);
        return new ArchivoImportado(limpio == null ? "archivo.csv" : limpio, decodificar(contenido), sha256(contenido));
    }

    /** UTF-8 si es válido; si no, Windows-1252 (exportaciones de Excel en español). */
    private static String decodificar(byte[] contenido) {
        try {
            return StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(contenido))
                .toString();
        } catch (CharacterCodingException ex) {
            return new String(contenido, WINDOWS_1252);
        }
    }

    private static String sha256(byte[] contenido) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(contenido));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
