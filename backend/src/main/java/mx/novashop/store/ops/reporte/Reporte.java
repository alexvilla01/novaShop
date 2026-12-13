package mx.novashop.store.ops.reporte;

import java.time.LocalDate;
import java.util.List;

/** Reporte de rentabilidad real (contracts/api.md "Reporte de rentabilidad"). */
public record Reporte(
    LocalDate desde,
    LocalDate hasta,
    String agrupar,
    List<FilaReporte> filas,
    FilaReporte total,
    List<String> advertencias
) {

    /** Una fila del reporte. Montos en pesos colombianos enteros; tasas entre 0 y 1. */
    public record FilaReporte(
        String clave,
        String nombre,
        int pedidos,
        int confirmados,
        Double tasaConfirmacion,
        int entregados,
        int devueltos,
        int enCurso,
        int noDespachados,
        Double tasaEntrega,
        long ingresoEntregadoCop,
        long costoCop,
        long gastoCop,
        long utilidadNetaCop,
        Double roasReal,
        Long cpaEntregadoCop
    ) {
    }
}
