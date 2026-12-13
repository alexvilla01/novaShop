package mx.novashop.store.ops.reporte;

import java.time.LocalDate;
import java.util.Locale;
import mx.novashop.store.ops.pedido.domain.Canal;
import mx.novashop.store.shared.InvalidRequestException;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Reporte de rentabilidad (US2). Protegido por la sesión admin como todo /api/admin. */
@RestController
@RequestMapping("/api/admin/ops")
public class ReporteController {

    private static final MediaType CSV = new MediaType("text", "csv", java.nio.charset.StandardCharsets.UTF_8);

    private final ReporteService reporteService;

    public ReporteController(ReporteService reporteService) {
        this.reporteService = reporteService;
    }

    @GetMapping("/reporte")
    public Reporte reporte(
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
        @RequestParam(required = false) String agrupar,
        @RequestParam(required = false) String canal
    ) {
        return reporteService.generar(desde, hasta, Agrupacion.de(agrupar), canal(canal));
    }

    @GetMapping("/reporte.csv")
    public ResponseEntity<byte[]> reporteCsv(
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
        @RequestParam(required = false) String agrupar,
        @RequestParam(required = false) String canal
    ) {
        Agrupacion a = Agrupacion.de(agrupar);
        Reporte reporte = reporteService.generar(desde, hasta, a, canal(canal));
        String archivo = "rentabilidad-" + a.parametro() + "-" + desde + "-a-" + hasta + ".csv";
        return ResponseEntity.ok()
            .contentType(CSV)
            .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(archivo).build().toString())
            .body(ReporteCsvWriter.escribir(reporte));
    }

    private static Canal canal(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        try {
            return Canal.valueOf(valor.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new InvalidRequestException("Canal no válido: usa SHOPIFY o TIENDA_PROPIA.");
        }
    }
}
