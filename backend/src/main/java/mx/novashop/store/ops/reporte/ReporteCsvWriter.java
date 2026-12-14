package mx.novashop.store.ops.reporte;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import mx.novashop.store.ops.reporte.Reporte.FilaReporte;

/**
 * Exporta el reporte a CSV para Excel en español (FR-020): UTF-8 con BOM, separador {@code ;},
 * montos en pesos enteros y decimales con coma.
 */
public final class ReporteCsvWriter {

    static final String BOM = "﻿";
    static final List<String> COLUMNAS = List.of(
        "clave", "nombre", "pedidos", "confirmados", "tasa_confirmacion", "entregados", "devueltos",
        "en_curso", "no_despachados", "tasa_entrega", "ingreso_entregado_cop", "costo_cop", "gasto_cop",
        "utilidad_neta_cop", "roas_real", "cpa_entregado_cop");

    private ReporteCsvWriter() {
    }

    public static byte[] escribir(Reporte reporte) {
        StringBuilder sb = new StringBuilder(BOM);
        sb.append(String.join(";", COLUMNAS)).append("\r\n");
        reporte.filas().forEach(f -> linea(sb, f));
        linea(sb, reporte.total());
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static void linea(StringBuilder sb, FilaReporte f) {
        List<String> celdas = new ArrayList<>();
        celdas.add(texto(f.clave()));
        celdas.add(texto(f.nombre()));
        celdas.add(String.valueOf(f.pedidos()));
        celdas.add(String.valueOf(f.confirmados()));
        celdas.add(decimal(f.tasaConfirmacion()));
        celdas.add(String.valueOf(f.entregados()));
        celdas.add(String.valueOf(f.devueltos()));
        celdas.add(String.valueOf(f.enCurso()));
        celdas.add(String.valueOf(f.noDespachados()));
        celdas.add(decimal(f.tasaEntrega()));
        celdas.add(String.valueOf(f.ingresoEntregadoCop()));
        celdas.add(String.valueOf(f.costoCop()));
        celdas.add(String.valueOf(f.gastoCop()));
        celdas.add(String.valueOf(f.utilidadNetaCop()));
        celdas.add(decimal(f.roasReal()));
        celdas.add(f.cpaEntregadoCop() == null ? "" : String.valueOf(f.cpaEntregadoCop()));
        sb.append(String.join(";", celdas)).append("\r\n");
    }

    private static String decimal(Double v) {
        return v == null ? "" : BigDecimal.valueOf(v).stripTrailingZeros().toPlainString().replace('.', ',');
    }

    /** Entrecomilla si hace falta y neutraliza fórmulas (inyección CSV). */
    static String texto(String v) {
        if (v == null) {
            return "";
        }
        String s = v;
        if (!s.isEmpty() && "=+-@\t\r".indexOf(s.charAt(0)) >= 0) {
            s = "'" + s;
        }
        if (s.contains(";") || s.contains("\"") || s.contains("\n") || s.contains("\r")) {
            s = "\"" + s.replace("\"", "\"\"") + "\"";
        }
        return s;
    }
}
