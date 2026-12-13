package mx.novashop.store.ops.shared;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import mx.novashop.store.shared.InvalidRequestException;
import mx.novashop.store.shared.PayloadTooLargeException;

/**
 * Lector CSV mínimo (RFC 4180) para las importaciones del panel (Dropi, Meta).
 * Detecta separador ";" o ",", quita BOM y normaliza encabezados (sin tildes, minúsculas).
 */
public final class CsvReader {

    public static final int MAX_FILAS = 50_000;

    private CsvReader() {
    }

    /** Fila con número (1 = primera fila de datos) y valores por encabezado normalizado. */
    public record Fila(int numero, Map<String, String> valores) {

        public String get(String encabezadoNormalizado) {
            String v = valores.get(encabezadoNormalizado);
            return v == null ? "" : v.trim();
        }
    }

    public record Resultado(List<String> encabezados, List<Fila> filas) {
    }

    public static Resultado leer(String contenido) {
        return leer(contenido, MAX_FILAS);
    }

    static Resultado leer(String contenido, int maxFilas) {
        if (contenido == null || contenido.isBlank()) {
            throw new InvalidRequestException("El archivo está vacío.");
        }
        String texto = contenido.startsWith("﻿") ? contenido.substring(1) : contenido;
        char separador = detectarSeparador(texto);
        List<List<String>> registros = parsear(texto, separador, maxFilas + 1);
        if (registros.isEmpty()) {
            throw new InvalidRequestException("El archivo está vacío.");
        }
        List<String> encabezados = registros.get(0).stream()
            .map(TextoNormalizado::normalizar)
            .toList();
        List<Fila> filas = new ArrayList<>();
        for (int i = 1; i < registros.size(); i++) {
            List<String> registro = registros.get(i);
            if (registro.size() == 1 && registro.get(0).isBlank()) {
                continue;
            }
            Map<String, String> valores = new LinkedHashMap<>();
            for (int c = 0; c < encabezados.size(); c++) {
                valores.put(encabezados.get(c), c < registro.size() ? registro.get(c) : "");
            }
            filas.add(new Fila(i, valores));
        }
        return new Resultado(encabezados, filas);
    }

    private static char detectarSeparador(String texto) {
        int finLinea = texto.indexOf('\n');
        String primera = finLinea < 0 ? texto : texto.substring(0, finLinea);
        long puntoComa = primera.chars().filter(ch -> ch == ';').count();
        long coma = primera.chars().filter(ch -> ch == ',').count();
        return puntoComa > coma ? ';' : ',';
    }

    private static List<List<String>> parsear(String texto, char separador, int maxRegistros) {
        List<List<String>> registros = new ArrayList<>();
        List<String> actual = new ArrayList<>();
        StringBuilder campo = new StringBuilder();
        boolean enComillas = false;
        int i = 0;
        while (i < texto.length()) {
            char ch = texto.charAt(i);
            if (enComillas) {
                if (ch == '"') {
                    if (i + 1 < texto.length() && texto.charAt(i + 1) == '"') {
                        campo.append('"');
                        i++;
                    } else {
                        enComillas = false;
                    }
                } else {
                    campo.append(ch);
                }
            } else if (ch == '"') {
                enComillas = true;
            } else if (ch == separador) {
                actual.add(campo.toString());
                campo.setLength(0);
            } else if (ch == '\n' || ch == '\r') {
                if (ch == '\r' && i + 1 < texto.length() && texto.charAt(i + 1) == '\n') {
                    i++;
                }
                actual.add(campo.toString());
                campo.setLength(0);
                registros.add(actual);
                actual = new ArrayList<>();
                if (registros.size() > maxRegistros) {
                    throw new PayloadTooLargeException(
                        "El archivo supera el máximo de " + (maxRegistros - 1) + " filas.");
                }
            } else {
                campo.append(ch);
            }
            i++;
        }
        if (campo.length() > 0 || !actual.isEmpty()) {
            actual.add(campo.toString());
            registros.add(actual);
        }
        if (registros.size() > maxRegistros) {
            throw new PayloadTooLargeException(
                "El archivo supera el máximo de " + (maxRegistros - 1) + " filas.");
        }
        return registros;
    }
}
