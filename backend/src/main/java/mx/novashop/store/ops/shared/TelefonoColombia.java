package mx.novashop.store.ops.shared;

import java.util.Optional;

/**
 * Normaliza celulares colombianos al formato internacional sin "+" (research R-005):
 * 10 dígitos que empiezan por 3 → "57" + número; 12 dígitos que empiezan por "573" → igual;
 * cualquier otro valor se considera inválido.
 */
public final class TelefonoColombia {

    private TelefonoColombia() {
    }

    public static Optional<String> normalizar(String telefono) {
        if (telefono == null) {
            return Optional.empty();
        }
        String digitos = telefono.replaceAll("\\D", "");
        if (digitos.length() == 10 && digitos.startsWith("3")) {
            return Optional.of("57" + digitos);
        }
        if (digitos.length() == 12 && digitos.startsWith("573")) {
            return Optional.of(digitos);
        }
        return Optional.empty();
    }
}
