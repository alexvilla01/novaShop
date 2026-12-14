package mx.novashop.store.ops.shared;

import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import mx.novashop.store.ops.ads.MetaSpendImportService;
import mx.novashop.store.ops.logistica.DropiImportService;
import mx.novashop.store.shared.InvalidRequestException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Importaciones de Dropi y Meta (contracts/api.md "Importaciones"). Protegido por sesión admin. */
@RestController
@RequestMapping("/api/admin/ops/importaciones")
public class ImportacionController {

    private static final int TAMANO_PAGINA = 20;

    private final DropiImportService dropi;
    private final MetaSpendImportService meta;
    private final ImportacionRepository repository;

    public ImportacionController(DropiImportService dropi, MetaSpendImportService meta,
                                 ImportacionRepository repository) {
        this.dropi = dropi;
        this.meta = meta;
        this.repository = repository;
    }

    public record ImportacionView(
        Long id,
        TipoImportacion tipo,
        String archivoNombre,
        String usuario,
        OffsetDateTime creadoEn,
        int filasTotal,
        int filasOk,
        int filasSinCoincidencia,
        int filasError
    ) {

        static ImportacionView de(ImportacionEntity e) {
            return new ImportacionView(e.getId(), e.getTipo(), e.getArchivoNombre(), e.getUsuario(), e.getCreadoEn(),
                e.getFilasTotal(), e.getFilasOk(), e.getFilasSinCoincidencia(), e.getFilasError());
        }
    }

    public record Historial(List<ImportacionView> content, long totalElements, int page) {
    }

    @PostMapping("/dropi")
    ResumenImportacion dropi(@RequestPart(name = "file", required = false) MultipartFile file,
                             HttpServletRequest http) throws IOException {
        requerido(file);
        return dropi.importar(file.getOriginalFilename(), file.getBytes(), usuario(http));
    }

    @PostMapping("/meta")
    ResumenImportacion meta(@RequestPart(name = "file", required = false) MultipartFile file,
                            HttpServletRequest http) throws IOException {
        requerido(file);
        return meta.importar(file.getOriginalFilename(), file.getBytes(), usuario(http));
    }

    @GetMapping
    Historial historial(@RequestParam(required = false) String tipo, @RequestParam(defaultValue = "0") int page) {
        PageRequest pagina = PageRequest.of(Math.max(page, 0), TAMANO_PAGINA);
        Page<ImportacionEntity> resultado;
        if (tipo == null || tipo.isBlank()) {
            resultado = repository.findAllByOrderByCreadoEnDescIdDesc(pagina);
        } else {
            String t = tipo.trim().toUpperCase(Locale.ROOT);
            try {
                TipoImportacion.valueOf(t);
            } catch (IllegalArgumentException ex) {
                throw new InvalidRequestException("Tipo de importación desconocido: usa dropi o meta.");
            }
            resultado = repository.findByTipoOrderByCreadoEnDescIdDesc(t, pagina);
        }
        return new Historial(resultado.getContent().stream().map(ImportacionView::de).toList(),
            resultado.getTotalElements(), resultado.getNumber());
    }

    private static void requerido(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new InvalidRequestException("Selecciona un archivo CSV para importar.");
        }
        if (file.getSize() > ArchivoImportado.MAX_BYTES) {
            throw new mx.novashop.store.shared.PayloadTooLargeException("El archivo supera el máximo de 10 MB.");
        }
    }

    private static String usuario(HttpServletRequest http) {
        Object u = http.getAttribute("adminUsername");
        String limpio = u == null ? null : Textos.limpio(u.toString(), 60);
        return limpio == null ? "admin" : limpio;
    }
}
