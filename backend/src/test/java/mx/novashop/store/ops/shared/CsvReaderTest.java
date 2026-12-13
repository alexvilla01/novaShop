package mx.novashop.store.ops.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import mx.novashop.store.shared.InvalidRequestException;
import mx.novashop.store.shared.PayloadTooLargeException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

public class CsvReaderTest {

    @Test
    @DisplayName("lee separador ';', quita BOM y normaliza encabezados")
    void puntoYComaConBom() {
        CsvReader.Resultado r = CsvReader.leer("﻿Día;Importe gastado (COP)\n2026-12-01;12000\n");
        assertThat(r.encabezados()).containsExactly("dia", "importe gastado (cop)");
        assertThat(r.filas()).hasSize(1);
        assertThat(r.filas().get(0).get("importe gastado (cop)")).isEqualTo("12000");
    }

    @Test
    @DisplayName("respeta comillas con separador y comillas escapadas dentro del campo")
    void comillas() {
        CsvReader.Resultado r = CsvReader.leer("nombre,ciudad\r\n\"Gómez, Laura \"\"La\"\"\",Medellín\r\n");
        assertThat(r.filas().get(0).get("nombre")).isEqualTo("Gómez, Laura \"La\"");
        assertThat(r.filas().get(0).get("ciudad")).isEqualTo("Medellín");
    }

    @Test
    @DisplayName("ignora líneas vacías y completa columnas faltantes con vacío")
    void lineasVacias() {
        CsvReader.Resultado r = CsvReader.leer("a,b\n1\n\n2,3");
        assertThat(r.filas()).hasSize(2);
        assertThat(r.filas().get(0).get("b")).isEmpty();
        assertThat(r.filas().get(1).get("b")).isEqualTo("3");
    }

    @Test
    @DisplayName("archivo vacío es una petición inválida")
    void vacio() {
        assertThatThrownBy(() -> CsvReader.leer("  ")).isInstanceOf(InvalidRequestException.class);
    }

    @Test
    @DisplayName("supera el límite de filas")
    void limite() {
        assertThatThrownBy(() -> CsvReader.leer("a\n1\n2\n3\n", 2))
            .isInstanceOf(PayloadTooLargeException.class);
    }
}
