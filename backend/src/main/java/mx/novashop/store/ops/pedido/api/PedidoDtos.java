package mx.novashop.store.ops.pedido.api;

import java.time.OffsetDateTime;
import java.util.List;
import mx.novashop.store.ops.pedido.domain.EventoConfirmacionEntity;
import mx.novashop.store.ops.pedido.domain.PedidoEntity;

/** DTOs del panel de pedidos (contracts/api.md). */
public final class PedidoDtos {

    private PedidoDtos() {
    }

    public record LineaView(String nombre, int cantidad, long precioUnitarioCop) {
    }

    public record PedidoResumen(
        Long id,
        String numero,
        String canal,
        OffsetDateTime creadoEn,
        String clienteNombre,
        boolean telefonoValido,
        String ciudad,
        long totalCop,
        boolean contraEntrega,
        List<LineaView> lineas,
        String campanaId,
        String anuncioId,
        String campanaNombre,
        String anuncioNombre,
        String estadoConfirmacion,
        int intentosContacto,
        OffsetDateTime proximoReintento,
        String estadoLogistico,
        boolean revisionManual
    ) {

        public static PedidoResumen de(PedidoEntity p) {
            return new PedidoResumen(
                p.getId(),
                p.getNumero(),
                p.getCanal().name(),
                p.getCreadoEn(),
                p.getClienteNombre(),
                p.getClienteTelefono() != null,
                p.getCiudad(),
                p.getTotalCop(),
                p.isContraEntrega(),
                lineasDe(p),
                p.getCampanaId(),
                p.getAnuncioId(),
                null,
                null,
                p.getEstadoConfirmacion().name(),
                p.getIntentosContacto(),
                p.getProximoReintento(),
                p.getEstadoLogistico().name(),
                p.isRevisionManual());
        }
    }

    public record Utm(
        String source,
        String medium,
        String campaign,
        String term,
        String content,
        String fbclid
    ) {
    }

    public record EventoView(
        String resultado,
        String motivo,
        String nota,
        String usuario,
        OffsetDateTime creadoEn
    ) {

        static EventoView de(EventoConfirmacionEntity e) {
            return new EventoView(
                e.getResultado().name(),
                e.getMotivo() == null ? null : e.getMotivo().name(),
                e.getNota(),
                e.getUsuario(),
                e.getCreadoEn());
        }
    }

    public record PedidoDetalle(
        PedidoResumen resumen,
        String direccion,
        String departamento,
        String telefono,
        String telefonoOriginal,
        String guia,
        Long fleteCop,
        Long fleteDevolucionCop,
        long comisionCop,
        String motivoCancelacion,
        Utm utm,
        List<EventoView> eventos
    ) {

        public static PedidoDetalle de(PedidoEntity p, List<EventoConfirmacionEntity> eventos) {
            return new PedidoDetalle(
                PedidoResumen.de(p),
                p.getDireccion(),
                p.getDepartamento(),
                p.getClienteTelefono(),
                p.getTelefonoOriginal(),
                p.getGuia(),
                p.getFleteCop(),
                p.getFleteDevolucionCop(),
                p.getComisionCop(),
                p.getMotivoCancelacion() == null ? null : p.getMotivoCancelacion().name(),
                new Utm(p.getUtmSource(), p.getUtmMedium(), p.getCampanaId(),
                    p.getConjuntoId(), p.getAnuncioId(), p.getFbclid()),
                eventos.stream().map(EventoView::de).toList());
        }
    }

    public record Pagina(List<PedidoResumen> content, long totalElements, int page) {
    }

    public record ConfirmacionRequest(String resultado, String motivo, String nota) {
    }

    public record LogisticaRequest(
        String estadoLogistico,
        String guia,
        Long fleteCop,
        Long fleteDevolucionCop
    ) {
    }

    public record WhatsappView(String url) {
    }

    private static List<LineaView> lineasDe(PedidoEntity p) {
        return p.getLineas().stream()
            .map(l -> new LineaView(l.getNombre(), l.getCantidad(), l.getPrecioUnitarioCop()))
            .toList();
    }
}
