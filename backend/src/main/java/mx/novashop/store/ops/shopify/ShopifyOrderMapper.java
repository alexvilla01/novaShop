package mx.novashop.store.ops.shopify;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import mx.novashop.store.ops.pedido.app.PedidoUpsert;
import mx.novashop.store.ops.pedido.domain.Canal;
import mx.novashop.store.ops.shared.TextoNormalizado;
import mx.novashop.store.ops.shared.Textos;
import mx.novashop.store.ops.shared.UrlParams;
import mx.novashop.store.shared.InvalidRequestException;
import tools.jackson.databind.JsonNode;

/**
 * Convierte el JSON de un pedido de Shopify (payload de webhook o nodo REST) en {@link PedidoUpsert}.
 * Reglas: atribución desde la URL de llegada (R-003), contra entrega por pasarela configurable (R-004),
 * montos redondeados a pesos enteros (R-008).
 */
public class ShopifyOrderMapper {

    private final List<String> codGateways;

    public ShopifyOrderMapper(List<String> codGatewaysNormalizados) {
        this.codGateways = List.copyOf(codGatewaysNormalizados);
    }

    public PedidoUpsert map(JsonNode order) {
        String id = texto(order, "id");
        if (id == null) {
            throw new InvalidRequestException("El pedido de Shopify no trae id.");
        }
        JsonNode envio = order.path("shipping_address");
        JsonNode facturacion = order.path("billing_address");
        JsonNode cliente = order.path("customer");

        String numero = texto(order, "name");
        if (numero == null) {
            String orderNumber = texto(order, "order_number");
            numero = orderNumber == null ? id : "#" + orderNumber;
        }

        return new PedidoUpsert(
            Canal.SHOPIFY,
            id,
            Textos.limpio(numero, 20),
            OffsetDateTime.parse(texto(order, "created_at")),
            nombreCliente(envio, cliente),
            Textos.limpio(primero(texto(envio, "phone"), texto(cliente, "phone"),
                texto(facturacion, "phone"), texto(order, "phone")), 40),
            Textos.limpio(texto(envio, "city"), 80),
            Textos.limpio(texto(envio, "province"), 80),
            Textos.limpio(direccion(envio), 300),
            pesos(texto(order, "total_price")),
            esContraEntrega(order),
            texto(order, "cancelled_at") != null,
            atribucion(primero(texto(order, "landing_site"), texto(order, "landing_site_ref"))),
            lineas(order.path("line_items"))
        );
    }

    boolean esContraEntrega(JsonNode order) {
        JsonNode gateways = order.path("payment_gateway_names");
        int total = gateways.isArray() ? gateways.size() : 0;
        for (int i = 0; i < total; i++) {
            String gateway = TextoNormalizado.normalizar(gateways.get(i).asString());
            for (String cod : codGateways) {
                if (gateway.equals(cod) || (cod.length() > 3 && gateway.contains(cod))) {
                    return true;
                }
            }
        }
        String financial = TextoNormalizado.normalizar(texto(order, "financial_status"));
        return total == 0 && "pending".equals(financial);
    }

    static PedidoUpsert.Atribucion atribucion(String landingSite) {
        Map<String, String> p = UrlParams.de(landingSite);
        if (p.isEmpty()) {
            return PedidoUpsert.Atribucion.VACIA;
        }
        return new PedidoUpsert.Atribucion(
            Textos.limpio(p.get("utm_source"), 80),
            Textos.limpio(p.get("utm_medium"), 80),
            Textos.limpio(p.get("utm_campaign"), 40),
            Textos.limpio(p.get("utm_term"), 40),
            Textos.limpio(p.get("utm_content"), 40),
            Textos.limpio(p.get("fbclid"), 255)
        );
    }

    private List<PedidoUpsert.Linea> lineas(JsonNode items) {
        List<PedidoUpsert.Linea> lineas = new ArrayList<>();
        int total = items.isArray() ? items.size() : 0;
        for (int i = 0; i < total; i++) {
            JsonNode item = items.get(i);
            String titulo = primero(texto(item, "title"), texto(item, "name"), "Producto");
            String variante = texto(item, "variant_title");
            String nombre = variante == null ? titulo : titulo + " - " + variante;
            String sku = texto(item, "sku");
            String variantId = texto(item, "variant_id");
            String clave = sku != null ? sku : (variantId != null ? "variant:" + variantId : null);
            int cantidad = Math.max(1, item.path("quantity").asInt(1));
            lineas.add(new PedidoUpsert.Linea(
                Textos.limpio(clave, 60),
                Textos.limpio(nombre, 200),
                cantidad,
                pesos(texto(item, "price"))));
        }
        return lineas;
    }

    private static String nombreCliente(JsonNode envio, JsonNode cliente) {
        String nombre = texto(envio, "name");
        if (nombre == null) {
            nombre = unir(texto(envio, "first_name"), texto(envio, "last_name"));
        }
        if (nombre == null) {
            nombre = unir(texto(cliente, "first_name"), texto(cliente, "last_name"));
        }
        String limpio = Textos.limpio(nombre, 140);
        return limpio == null ? "Cliente" : limpio;
    }

    private static String direccion(JsonNode envio) {
        return unirCon(", ", texto(envio, "address1"), texto(envio, "address2"));
    }

    static long pesos(String monto) {
        if (monto == null) {
            return 0L;
        }
        try {
            return new BigDecimal(monto).setScale(0, RoundingMode.HALF_UP).longValueExact();
        } catch (NumberFormatException | ArithmeticException ex) {
            throw new InvalidRequestException("Monto inválido en el pedido de Shopify.");
        }
    }

    static String texto(JsonNode node, String campo) {
        if (node == null) {
            return null;
        }
        JsonNode valor = node.path(campo);
        if (valor.isMissingNode() || valor.isNull()) {
            return null;
        }
        String s = valor.asString();
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static String primero(String... valores) {
        for (String v : valores) {
            if (v != null && !v.isBlank()) {
                return v;
            }
        }
        return null;
    }

    private static String unir(String a, String b) {
        return unirCon(" ", a, b);
    }

    private static String unirCon(String separador, String a, String b) {
        if (a == null) {
            return b;
        }
        return b == null ? a : a + separador + b;
    }
}
