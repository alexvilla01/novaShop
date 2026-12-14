package mx.novashop.store.ops.logistica;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import mx.novashop.store.ops.logistica.DropiColumnProfile.Campo;
import mx.novashop.store.ops.pedido.domain.EstadoLogistico;
import mx.novashop.store.ops.shared.CsvReader;
import mx.novashop.store.ops.shared.ValoresCsv;

/** Lee el CSV exportado del panel de Dropi y lo convierte en filas normalizadas. */
public class DropiCsvSource implements LogisticsStatusSource {

    private final DropiColumnProfile perfil;
    private final EstadoDropiMapper estados;

    public DropiCsvSource(DropiColumnProfile perfil, EstadoDropiMapper estados) {
        this.perfil = perfil;
        this.estados = estados;
    }

    @Override
    public List<FilaLogistica> leer(String contenido) {
        CsvReader.Resultado csv = CsvReader.leer(contenido);
        Map<Campo, String> columnas = perfil.resolver(csv.encabezados());
        List<FilaLogistica> filas = new ArrayList<>();
        for (CsvReader.Fila f : csv.filas()) {
            filas.add(convertir(f, columnas));
        }
        return filas;
    }

    private FilaLogistica convertir(CsvReader.Fila f, Map<Campo, String> columnas) {
        String numero = valor(f, columnas, Campo.NUMERO);
        String guia = valor(f, columnas, Campo.GUIA);
        String estadoTexto = valor(f, columnas, Campo.ESTADO);
        String telefono = valor(f, columnas, Campo.TELEFONO);
        EstadoLogistico estado = estadoTexto.isEmpty() ? null : estados.mapear(estadoTexto).orElse(null);
        Long flete;
        Long fleteDevolucion;
        LocalDate fecha;
        try {
            flete = ValoresCsv.pesos(valor(f, columnas, Campo.FLETE)).orElse(null);
            fleteDevolucion = ValoresCsv.pesos(valor(f, columnas, Campo.FLETE_DEVOLUCION)).orElse(null);
        } catch (NumberFormatException | ArithmeticException ex) {
            return error(f, numero, guia, estadoTexto, "Valor de flete no numérico");
        }
        try {
            fecha = ValoresCsv.fecha(valor(f, columnas, Campo.FECHA)).orElse(null);
        } catch (DateTimeException | NumberFormatException ex) {
            return error(f, numero, guia, estadoTexto, "Fecha no reconocida");
        }
        if ((flete != null && flete < 0) || (fleteDevolucion != null && fleteDevolucion < 0)) {
            return error(f, numero, guia, estadoTexto, "Flete negativo");
        }
        String error = estadoTexto.isEmpty() ? "Fila sin estado" : null;
        return new FilaLogistica(f.numero(), vacioANull(numero), vacioANull(guia), estadoTexto, estado,
            flete, fleteDevolucion, vacioANull(telefono), fecha, error);
    }

    private static FilaLogistica error(CsvReader.Fila f, String numero, String guia, String estadoTexto, String motivo) {
        return new FilaLogistica(f.numero(), vacioANull(numero), vacioANull(guia), estadoTexto, null,
            null, null, null, null, motivo);
    }

    private static String valor(CsvReader.Fila f, Map<Campo, String> columnas, Campo campo) {
        String encabezado = columnas.get(campo);
        return encabezado == null ? "" : f.get(encabezado);
    }

    private static String vacioANull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
