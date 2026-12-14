package mx.novashop.store.ops;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.DateTimeException;
import java.time.LocalDate;
import mx.novashop.store.ops.shared.ValoresCsv;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Montos y fechas de archivos exportados (Dropi, Meta). */
public class ValoresCsvTest {

    @Test
    @DisplayName("Montos con símbolo, miles y decimales en formatos es-CO y en-US")
    void pesos() {
        assertThat(ValoresCsv.pesos("$ 14.500")).contains(14_500L);
        assertThat(ValoresCsv.pesos("14500")).contains(14_500L);
        assertThat(ValoresCsv.pesos("1.234.567")).contains(1_234_567L);
        assertThat(ValoresCsv.pesos("12.500,50")).contains(12_501L);
        assertThat(ValoresCsv.pesos("12,500.40")).contains(12_500L);
        assertThat(ValoresCsv.pesos("1,500")).contains(1_500L);
        assertThat(ValoresCsv.pesos("25.4")).contains(25L);
        assertThat(ValoresCsv.pesos("12,5")).contains(13L);
        assertThat(ValoresCsv.pesos("COP 9000")).contains(9_000L);
        assertThat(ValoresCsv.pesos("")).isEmpty();
        assertThat(ValoresCsv.pesos(" - ")).isEmpty();
        assertThatThrownBy(() -> ValoresCsv.pesos("abc")).isInstanceOf(NumberFormatException.class);
    }

    @Test
    @DisplayName("Fechas ISO y día/mes/año")
    void fechas() {
        assertThat(ValoresCsv.fecha("2026-12-02")).contains(LocalDate.of(2026, 12, 2));
        assertThat(ValoresCsv.fecha("2026-12-02 10:30:00")).contains(LocalDate.of(2026, 12, 2));
        assertThat(ValoresCsv.fecha("02/12/2026")).contains(LocalDate.of(2026, 12, 2));
        assertThat(ValoresCsv.fecha("2-12-2026 08:00")).contains(LocalDate.of(2026, 12, 2));
        assertThat(ValoresCsv.fecha("")).isEmpty();
        assertThatThrownBy(() -> ValoresCsv.fecha("ayer")).isInstanceOf(DateTimeException.class);
        assertThatThrownBy(() -> ValoresCsv.fecha("31/02/2026")).isInstanceOf(DateTimeException.class);
    }
}
