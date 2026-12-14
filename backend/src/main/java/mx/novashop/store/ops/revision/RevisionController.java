package mx.novashop.store.ops.revision;

import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import mx.novashop.store.ops.ads.AnuncioMetaEntity;
import mx.novashop.store.ops.ads.AnuncioMetaRepository;
import mx.novashop.store.shared.InvalidRequestException;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Revisión diaria (contracts/api.md "Revisión diaria"). Protegido por sesión admin. */
@RestController
@RequestMapping("/api/admin/ops/revision")
public class RevisionController {

    private final RevisionService service;
    private final AnuncioMetaRepository anuncios;

    public RevisionController(RevisionService service, AnuncioMetaRepository anuncios) {
        this.service = service;
        this.anuncios = anuncios;
    }

    public record UmbralesView(
        BigDecimal roasMinimo,
        BigDecimal roasEscalar,
        Long cpaMaximoCop,
        long gastoMinimoCop,
        int ventanaDias,
        BigDecimal tasaEntregaEsperada,
        String actualizadoPor,
        OffsetDateTime actualizadoEn
    ) {

        static UmbralesView de(UmbralRevisionEntity u) {
            return new UmbralesView(u.getRoasMinimo(), u.getRoasEscalar(), u.getCpaMaximoCop(),
                u.getGastoMinimoCop(), u.getVentanaDias(), u.getTasaEntregaEsperada(), u.getActualizadoPor(),
                u.getActualizadoEn());
        }
    }

    public record UmbralesRequest(
        BigDecimal roasMinimo,
        BigDecimal roasEscalar,
        Long cpaMaximoCop,
        Long gastoMinimoCop,
        Integer ventanaDias,
        BigDecimal tasaEntregaEsperada
    ) {
    }

    public record SugerenciaView(
        Long id,
        String anuncioId,
        String anuncioNombre,
        String campanaNombre,
        TipoSugerencia tipo,
        long gastoCop,
        int pedidos,
        int confirmados,
        int entregados,
        int devueltos,
        int enCurso,
        long ingresoEntregadoCop,
        BigDecimal roasReal,
        BigDecimal roasEstimado,
        Long cpaEntregadoCop,
        String motivo,
        Decision decision,
        String decididoPor,
        OffsetDateTime decididoEn
    ) {
    }

    public record RevisionView(LocalDate fecha, OffsetDateTime generadaEn, UmbralesView umbrales,
                               List<SugerenciaView> sugerencias) {
    }

    public record DecisionRequest(String decision) {
    }

    @GetMapping
    RevisionView revision(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                          LocalDate fecha) {
        return vista(service.consultar(fecha));
    }

    @PostMapping("/recalcular")
    RevisionView recalcular() {
        return vista(service.recalcular());
    }

    @PostMapping("/sugerencias/{id}/decision")
    SugerenciaView decidir(@PathVariable Long id, @RequestBody DecisionRequest request, HttpServletRequest http) {
        if (request == null) {
            throw new InvalidRequestException("La decisión debe ser ACEPTADA o DESCARTADA.");
        }
        Object usuario = http.getAttribute("adminUsername");
        SugerenciaEntity s = service.decidir(id, request.decision(), usuario == null ? null : usuario.toString());
        return sugerencia(s, nombres(List.of(s)));
    }

    @GetMapping("/umbrales")
    UmbralesView umbrales() {
        return UmbralesView.de(service.umbrales());
    }

    @PutMapping("/umbrales")
    UmbralesView actualizar(@RequestBody UmbralesRequest r, HttpServletRequest http) {
        if (r == null) {
            throw new InvalidRequestException("Completa los umbrales.");
        }
        Object usuario = http.getAttribute("adminUsername");
        return UmbralesView.de(service.actualizarUmbrales(r.roasMinimo(), r.roasEscalar(), r.cpaMaximoCop(),
            r.gastoMinimoCop(), r.ventanaDias(), r.tasaEntregaEsperada(), usuario == null ? null : usuario.toString()));
    }

    private RevisionView vista(RevisionService.Revision r) {
        Map<String, AnuncioMetaEntity> mapa = nombres(r.sugerencias());
        return new RevisionView(r.fecha(), r.generadaEn(), UmbralesView.de(r.umbrales()),
            r.sugerencias().stream().map(s -> sugerencia(s, mapa)).toList());
    }

    private Map<String, AnuncioMetaEntity> nombres(List<SugerenciaEntity> lista) {
        Map<String, AnuncioMetaEntity> mapa = new HashMap<>();
        anuncios.findAllById(lista.stream().map(SugerenciaEntity::getAnuncioId).distinct().toList())
            .forEach(a -> mapa.put(a.getAnuncioId(), a));
        return mapa;
    }

    private static SugerenciaView sugerencia(SugerenciaEntity s, Map<String, AnuncioMetaEntity> mapa) {
        AnuncioMetaEntity a = mapa.get(s.getAnuncioId());
        return new SugerenciaView(s.getId(), s.getAnuncioId(), a == null ? s.getAnuncioId() : a.getNombre(),
            a == null ? null : a.getCampanaNombre(), s.getTipo(), s.getGastoCop(), s.getPedidos(), s.getConfirmados(),
            s.getEntregados(), s.getDevueltos(), s.getEnCurso(), s.getIngresoEntregadoCop(), s.getRoasReal(),
            s.getRoasEstimado(), s.getCpaEntregadoCop(), s.getMotivo(), s.getDecision(), s.getDecididoPor(),
            s.getDecididoEn());
    }
}
