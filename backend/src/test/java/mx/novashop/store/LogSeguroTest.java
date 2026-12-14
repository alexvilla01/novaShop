package mx.novashop.store;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.sql.SQLException;
import mx.novashop.store.shared.LogSeguro;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Los errores registrados no copian datos del cliente (T064, Ley 1581). */
public class LogSeguroTest {

    @Test
    @DisplayName("Conserva clases y traza de toda la cadena de causas, sin mensajes")
    void sinMensajes() {
        SQLException sql = new SQLException("Failing row contains (1, Laura Gómez, 3001234567, Calle 1 # 2-3)");
        RuntimeException ex = new IllegalStateException("could not execute statement [Laura Gómez]", sql);

        Throwable limpia = LogSeguro.sinMensajes(ex);
        StringWriter salida = new StringWriter();
        limpia.printStackTrace(new PrintWriter(salida));
        String texto = salida.toString();

        assertThat(texto).contains(IllegalStateException.class.getName(), SQLException.class.getName(), "Caused by");
        assertThat(texto).doesNotContain("Laura", "3001234567", "Calle");
        assertThat(limpia.getStackTrace()).isEqualTo(ex.getStackTrace());
    }
}
