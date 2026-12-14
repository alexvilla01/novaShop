package mx.novashop.store.ops.costos;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import mx.novashop.store.shared.InvalidRequestException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Costos de producto y parámetros de costo (contracts/api.md "Costos"). Protegido por sesión admin. */
@RestController
@RequestMapping("/api/admin/ops/costos")
public class CostosController {

    private final CostoService service;
    private final Clock clock;

    public CostosController(CostoService service, Clock clock) {
        this.service = service;
        this.clock = clock;
    }

    public record ProductoCostoView(Long id, String clave, String nombre, Long costoCop, OffsetDateTime actualizadoEn) {

        static ProductoCostoView de(ProductoCostoEntity p) {
            return new ProductoCostoView(p.getId(), p.getClave(), p.getNombre(), p.getCostoCop(), p.getActualizadoEn());
        }
    }

    public record CostoRequest(Long costoCop) {
    }

    public record ParametrosView(
        Long id,
        LocalDate vigenteDesde,
        BigDecimal comisionRecaudoPct,
        long comisionMinimaCop,
        long fleteDefectoCop,
        long fleteDevolucionDefectoCop
    ) {

        static ParametrosView de(ParametrosCostoEntity p) {
            return new ParametrosView(p.getId(), p.getVigenteDesde(), p.getComisionRecaudoPct(),
                p.getComisionMinimaCop(), p.getFleteDefectoCop(), p.getFleteDevolucionDefectoCop());
        }
    }

    public record ParametrosRespuesta(ParametrosView vigentes, List<ParametrosView> historial) {
    }

    public record ParametrosRequest(
        LocalDate vigenteDesde,
        BigDecimal comisionRecaudoPct,
        Long comisionMinimaCop,
        Long fleteDefectoCop,
        Long fleteDevolucionDefectoCop
    ) {
    }

    @GetMapping("/productos")
    List<ProductoCostoView> productos(@RequestParam(defaultValue = "false") boolean pendientes) {
        return service.productos(pendientes).stream().map(ProductoCostoView::de).toList();
    }

    @PutMapping("/productos/{id}")
    ProductoCostoView actualizar(@PathVariable Long id, @RequestBody CostoRequest request) {
        if (request == null) {
            throw new InvalidRequestException("Indica el costo del producto.");
        }
        return ProductoCostoView.de(service.actualizarCosto(id, request.costoCop()));
    }

    @GetMapping("/parametros")
    ParametrosRespuesta parametros() {
        LocalDate hoy = LocalDate.now(clock);
        return new ParametrosRespuesta(
            ParametrosView.de(service.vigentes(hoy)),
            service.historial().stream().map(ParametrosView::de).toList());
    }

    @PostMapping("/parametros")
    @ResponseStatus(HttpStatus.CREATED)
    ParametrosView crear(@RequestBody ParametrosRequest request) {
        if (request == null) {
            throw new InvalidRequestException("Completa todos los parámetros de costo.");
        }
        return ParametrosView.de(service.crearParametros(request.vigenteDesde(), request.comisionRecaudoPct(),
            request.comisionMinimaCop(), request.fleteDefectoCop(), request.fleteDevolucionDefectoCop()));
    }
}
