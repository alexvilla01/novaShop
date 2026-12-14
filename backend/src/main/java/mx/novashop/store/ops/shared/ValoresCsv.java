package mx.novashop.store.ops.shared;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Interpreta montos y fechas tal como aparecen en archivos exportados (Dropi, Meta, Excel es-CO). */
public final class ValoresCsv {

    private static final Pattern FECHA_ISO = Pattern.compile("^(\\d{4})-(\\d{1,2})-(\\d{1,2})");
    private static final Pattern FECHA_DMY = Pattern.compile("^(\\d{1,2})[/-](\\d{1,2})[/-](\\d{4})");

    private ValoresCsv() {
    }

    /**
     * Monto en pesos enteros. Acepta "$ 12.500", "12500", "12.500,50", "12,500.50" y "12500.5".
     * Vacío → empty. Texto no numérico → {@link NumberFormatException}.
     */
    public static Optional<Long> pesos(String texto) {
        if (texto == null) {
            return Optional.empty();
        }
        String t = texto.replaceAll("[\\s$ ]", "").replace("COP", "").replace("cop", "");
        if (t.isEmpty() || t.equals("-")) {
            return Optional.empty();
        }
        boolean negativo = t.startsWith("-");
        if (negativo) {
            t = t.substring(1);
        }
        if (!t.matches("[0-9.,]+")) {
            throw new NumberFormatException(texto);
        }
        int ultimoPunto = t.lastIndexOf('.');
        int ultimaComa = t.lastIndexOf(',');
        String normal;
        if (ultimoPunto >= 0 && ultimaComa >= 0) {
            char decimal = ultimoPunto > ultimaComa ? '.' : ',';
            char miles = decimal == '.' ? ',' : '.';
            normal = t.replace(String.valueOf(miles), "").replace(decimal, '.');
        } else if (ultimoPunto >= 0 || ultimaComa >= 0) {
            char sep = ultimoPunto >= 0 ? '.' : ',';
            int apariciones = t.length() - t.replace(String.valueOf(sep), "").length();
            int decimales = t.length() - t.lastIndexOf(sep) - 1;
            boolean esMiles = apariciones > 1 || decimales == 3;
            normal = esMiles ? t.replace(String.valueOf(sep), "") : t.replace(sep, '.');
        } else {
            normal = t;
        }
        long valor = new BigDecimal(normal).setScale(0, RoundingMode.HALF_UP).longValueExact();
        return Optional.of(negativo ? -valor : valor);
    }

    /** Entero simple (impresiones, clics); vacío → empty. */
    public static Optional<Long> entero(String texto) {
        return pesos(texto);
    }

    /**
     * Fecha "2026-12-02", "2026-12-02 10:30:00", "02/12/2026" o "02-12-2026" (día primero).
     * Vacío → empty; formato o fecha inválidos → {@link java.time.DateTimeException}.
     */
    public static Optional<LocalDate> fecha(String texto) {
        if (texto == null || texto.isBlank()) {
            return Optional.empty();
        }
        String t = texto.trim();
        Matcher iso = FECHA_ISO.matcher(t);
        if (iso.find()) {
            return Optional.of(LocalDate.of(
                Integer.parseInt(iso.group(1)), Integer.parseInt(iso.group(2)), Integer.parseInt(iso.group(3))));
        }
        Matcher dmy = FECHA_DMY.matcher(t);
        if (dmy.find()) {
            return Optional.of(LocalDate.of(
                Integer.parseInt(dmy.group(3)), Integer.parseInt(dmy.group(2)), Integer.parseInt(dmy.group(1))));
        }
        throw new DateTimeParseException("Fecha no reconocida", t, 0);
    }
}

