package mx.novashop.store.ops.pedido.api;

import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDate;
import java.util.List;
import mx.novashop.store.ops.pedido.api.PedidoDtos.ConfirmacionRequest;
import mx.novashop.store.ops.pedido.api.PedidoDtos.LogisticaRequest;
import mx.novashop.store.ops.pedido.api.PedidoDtos.Pagina;
import mx.novashop.store.ops.pedido.api.PedidoDtos.PedidoDetalle;
import mx.novashop.store.ops.pedido.api.PedidoDtos.PedidoResumen;
import mx.novashop.store.ops.pedido.api.PedidoDtos.WhatsappView;
import mx.novashop.store.ops.pedido.app.ConfirmacionService;
import mx.novashop.store.ops.pedido.domain.PedidoEntity;
import mx.novashop.store.shared.InvalidRequestException;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Pedidos y confirmación del panel (contracts/api.md, /api/admin/ops/pedidos). Protegido por sesión admin. */
@RestController
@RequestMapping("/api/admin/ops/pedidos")
public class PedidoAdminController {

    private final ConfirmacionService service;

    public PedidoAdminController(ConfirmacionService service) {
        this.service = service;
    }

    @GetMapping("/cola")
    List<PedidoResumen> cola() {
        return service.cola().stream().map(PedidoResumen::de).toList();
    }

    @GetMapping
    Pagina listar(
        @RequestParam(required = false) String estadoConfirmacion,
        @RequestParam(required = false) String estadoLogistico,
        @RequestParam(required = false) String canal,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
        @RequestParam(required = false) String q,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "50") int size
    ) {
        Page<PedidoEntity> resultado = service.buscar(
            new ConfirmacionService.Filtro(estadoConfirmacion, estadoLogistico, canal, desde, hasta, q),
            page, size);
        return new Pagina(
            resultado.getContent().stream().map(PedidoResumen::de).toList(),
            resultado.getTotalElements(),
            resultado.getNumber());
    }

    @GetMapping("/{id}")
    PedidoDetalle detalle(@PathVariable Long id) {
        ConfirmacionService.Detalle d = service.detalle(id);
        return PedidoDetalle.de(d.pedido(), d.eventos());
    }

    @GetMapping("/{id}/whatsapp")
    WhatsappView whatsapp(@PathVariable Long id) {
        return new WhatsappView(service.whatsappUrl(id));
    }

    @PostMapping("/{id}/confirmacion")
    PedidoDetalle confirmacion(
        @PathVariable Long id,
        @RequestBody ConfirmacionRequest request,
        HttpServletRequest http
    ) {
        if (request == null) {
            throw new InvalidRequestException("Datos de la petición incompletos o inválidos.");
        }
        if (request.nota() != null && request.nota().length() > 500) {
            throw new InvalidRequestException("La nota no puede superar 500 caracteres.");
        }
        Object usuario = http.getAttribute("adminUsername");
        ConfirmacionService.Detalle d = service.registrar(
            id, request.resultado(), request.motivo(), request.nota(),
            usuario == null ? null : usuario.toString());
        return PedidoDetalle.de(d.pedido(), d.eventos());
    }

    @PatchMapping("/{id}/logistica")
    PedidoDetalle logistica(@PathVariable Long id, @RequestBody LogisticaRequest request) {
        if (request == null) {
            throw new InvalidRequestException("Datos de la petición incompletos o inválidos.");
        }
        ConfirmacionService.Detalle d = service.ajustarLogistica(
            id, request.estadoLogistico(), request.guia(), request.fleteCop(), request.fleteDevolucionCop());
        return PedidoDetalle.de(d.pedido(), d.eventos());
    }
}
