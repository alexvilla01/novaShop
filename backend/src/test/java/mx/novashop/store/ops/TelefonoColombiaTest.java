package mx.novashop.store.ops;

import static org.assertj.core.api.Assertions.assertThat;

import mx.novashop.store.ops.shared.TelefonoColombia;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

public class TelefonoColombiaTest {

    @Test
    @DisplayName("celular de 10 dígitos con espacios recibe el indicativo 57")
    void celularConEspacios() {
        assertThat(TelefonoColombia.normalizar("300 123 4567")).contains("573001234567");
    }

    @Test
    @DisplayName("celular con +57 y guiones se conserva")
    void conIndicativo() {
        assertThat(TelefonoColombia.normalizar("+57 315-987-6543")).contains("573159876543");
    }

    @Test
    @DisplayName("fijo de 7 dígitos es inválido")
    void fijo() {
        assertThat(TelefonoColombia.normalizar("4441234")).isEmpty();
    }

    @Test
    @DisplayName("vacío o nulo es inválido")
    void vacio() {
        assertThat(TelefonoColombia.normalizar("")).isEmpty();
        assertThat(TelefonoColombia.normalizar(null)).isEmpty();
    }

    @Test
    @DisplayName("número mexicano no se acepta como colombiano")
    void otroPais() {
        assertThat(TelefonoColombia.normalizar("5215512345678")).isEmpty();
    }
}
