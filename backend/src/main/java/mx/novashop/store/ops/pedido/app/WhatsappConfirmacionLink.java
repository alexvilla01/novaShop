package mx.novashop.store.ops.pedido.app;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import mx.novashop.store.ops.pedido.domain.PedidoEntity;
import mx.novashop.store.ops.pedido.domain.PedidoLineaEntity;
import mx.novashop.store.ops.shared.PesosCop;

/** Enlace wa.me con el mensaje prellenado de confirmación (FR-007). */
public final class WhatsappConfirmacionLink {

    private WhatsappConfirmacionLink() {
    }

    /** Vacío si el teléfono del cliente no es válido. */
    public static Optional<String> url(PedidoEntity pedido) {
        if (pedido.getClienteTelefono() == null) {
            return Optional.empty();
        }
        String texto = URLEncoder.encode(mensaje(pedido), StandardCharsets.UTF_8).replace("+", "%20");
        return Optional.of("https://wa.me/" + pedido.getClienteTelefono() + "?text=" + texto);
    }

    public static String mensaje(PedidoEntity pedido) {
        String nombre = primerNombre(pedido.getClienteNombre());
        StringBuilder sb = new StringBuilder();
        sb.append("Hola ").append(nombre).append(", te escribimos de novaShop para confirmar tu pedido ")
            .append(pedido.getNumero()).append(":\n");
        for (PedidoLineaEntity linea : pedido.getLineas()) {
            sb.append("• ").append(linea.getCantidad()).append(" x ").append(linea.getNombre()).append('\n');
        }
        sb.append(pedido.isContraEntrega() ? "Total a pagar contra entrega: " : "Total: ")
            .append(PesosCop.formato(pedido.getTotalCop())).append('\n');
        if (pedido.getDireccion() != null) {
            sb.append("Dirección de entrega: ").append(pedido.getDireccion());
            if (pedido.getCiudad() != null) {
                sb.append(", ").append(pedido.getCiudad());
            }
            sb.append('\n');
        }
        sb.append("¿Nos confirmas que lo recibes en esa dirección? Responde SÍ para despacharlo.");
        return sb.toString();
    }

    private static String primerNombre(String nombreCompleto) {
        if (nombreCompleto == null || nombreCompleto.isBlank()) {
            return "";
        }
        return nombreCompleto.trim().split("\\s+")[0];
    }
}
