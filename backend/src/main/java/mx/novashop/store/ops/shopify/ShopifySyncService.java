package mx.novashop.store.ops.shopify;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import mx.novashop.store.ops.pedido.app.PedidoUpsertService;
import mx.novashop.store.ops.shared.OpsProperties;
import mx.novashop.store.shared.InvalidRequestException;
import mx.novashop.store.shared.ServiceUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Sincronización manual de pedidos de un rango (FR-004, research R-002) con la GraphQL Admin API.
 * Solo lectura: usa un token con permiso read_orders y reutiliza el mismo upsert que el webhook.
 */
@Service
public class ShopifySyncService {

    public record Resultado(int recibidos, int nuevos, int actualizados) {
    }

    static final int MAX_DIAS = 31;
    private static final int MAX_PAGINAS = 100;
    private static final Logger LOGGER = LoggerFactory.getLogger(ShopifySyncService.class);

    static final String QUERY = """
        query Pedidos($cursor: String, $filtro: String!) {
          orders(first: 100, after: $cursor, query: $filtro, sortKey: CREATED_AT) {
            pageInfo { hasNextPage endCursor }
            nodes {
              legacyResourceId
              name
              createdAt
              cancelledAt
              displayFinancialStatus
              paymentGatewayNames
              phone
              totalPriceSet { shopMoney { amount } }
              customerJourneySummary { lastVisit { landingPage } firstVisit { landingPage } }
              shippingAddress { name firstName lastName address1 address2 city province phone }
              customer { firstName lastName phone }
              lineItems(first: 50) {
                nodes {
                  title
                  variantTitle
                  sku
                  quantity
                  originalUnitPriceSet { shopMoney { amount } }
                  variant { legacyResourceId }
                }
              }
            }
          }
        }
        """;

    private final OpsProperties props;
    private final ShopifyOrderMapper mapper;
    private final PedidoUpsertService upsertService;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;

    @Autowired
    public ShopifySyncService(
        OpsProperties props,
        ShopifyOrderMapper mapper,
        PedidoUpsertService upsertService,
        ObjectMapper objectMapper
    ) {
        this(props, mapper, upsertService, objectMapper, RestClient.create());
    }

    ShopifySyncService(
        OpsProperties props,
        ShopifyOrderMapper mapper,
        PedidoUpsertService upsertService,
        ObjectMapper objectMapper,
        RestClient restClient
    ) {
        this.props = props;
        this.mapper = mapper;
        this.upsertService = upsertService;
        this.objectMapper = objectMapper;
        this.restClient = restClient;
    }

    public Resultado sincronizar(LocalDate desde, LocalDate hasta) {
        if (desde == null || hasta == null || hasta.isBefore(desde)) {
            throw new InvalidRequestException("El rango de fechas no es válido.");
        }
        if (ChronoUnit.DAYS.between(desde, hasta) + 1 > MAX_DIAS) {
            throw new InvalidRequestException("Sincroniza como máximo " + MAX_DIAS + " días a la vez.");
        }
        OpsProperties.Shopify cfg = props.shopify();
        if (!cfg.syncConfigurado()) {
            throw new ServiceUnavailableException(
                "La conexión con Shopify no está configurada (NS_SHOPIFY_STORE y NS_SHOPIFY_ADMIN_TOKEN).");
        }
        ZoneId zona = props.zoneId();
        String filtro = "created_at:>='" + desde.atStartOfDay(zona).toOffsetDateTime()
            + "' created_at:<'" + hasta.plusDays(1).atStartOfDay(zona).toOffsetDateTime() + "'";
        String url = "https://" + cfg.store() + "/admin/api/" + cfg.apiVersion() + "/graphql.json";

        int recibidos = 0;
        int nuevos = 0;
        int actualizados = 0;
        String cursor = null;
        for (int pagina = 0; pagina < MAX_PAGINAS; pagina++) {
            JsonNode orders = consultar(url, cfg.adminToken(), filtro, cursor);
            JsonNode nodos = orders.path("nodes");
            for (int i = 0; i < nodos.size(); i++) {
                PedidoUpsertService.Resultado r = upsertService.upsert(mapper.map(aFormatoRest(nodos.get(i))));
                recibidos++;
                if (r == PedidoUpsertService.Resultado.NUEVO) {
                    nuevos++;
                } else {
                    actualizados++;
                }
            }
            JsonNode pageInfo = orders.path("pageInfo");
            if (!pageInfo.path("hasNextPage").asBoolean(false)) {
                break;
            }
            cursor = pageInfo.path("endCursor").asString();
        }
        LOGGER.info("Sincronización Shopify {}..{}: {} recibidos, {} nuevos", desde, hasta, recibidos, nuevos);
        return new Resultado(recibidos, nuevos, actualizados);
    }

    private JsonNode consultar(String url, String token, String filtro, String cursor) {
        Map<String, Object> variables = new java.util.HashMap<>();
        variables.put("filtro", filtro);
        variables.put("cursor", cursor);
        String respuesta;
        try {
            respuesta = restClient.post()
                .uri(url)
                .header("X-Shopify-Access-Token", token)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("query", QUERY, "variables", variables))
                .retrieve()
                .body(String.class);
        } catch (RestClientException ex) {
            LOGGER.warn("Fallo al consultar Shopify: {}", ex.getClass().getSimpleName());
            throw new ServiceUnavailableException("No se pudo consultar Shopify. Intenta de nuevo en unos minutos.");
        }
        JsonNode raiz = objectMapper.readTree(respuesta == null ? "{}" : respuesta);
        if (raiz.path("errors").size() > 0 || raiz.path("data").path("orders").isMissingNode()) {
            LOGGER.warn("Shopify devolvió errores en la consulta de pedidos");
            throw new ServiceUnavailableException(
                "Shopify rechazó la consulta. Revisa el token y que tenga permiso de lectura de pedidos.");
        }
        return raiz.path("data").path("orders");
    }

    /** Convierte un nodo GraphQL al formato REST/webhook que entiende {@link ShopifyOrderMapper}. */
    ObjectNode aFormatoRest(JsonNode g) {
        ObjectNode o = objectMapper.createObjectNode();
        o.put("id", texto(g.path("legacyResourceId")));
        o.put("name", texto(g.path("name")));
        o.put("created_at", texto(g.path("createdAt")));
        o.put("cancelled_at", texto(g.path("cancelledAt")));
        o.put("financial_status", texto(g.path("displayFinancialStatus")));
        o.put("phone", texto(g.path("phone")));
        o.put("total_price", texto(g.path("totalPriceSet").path("shopMoney").path("amount")));
        o.set("payment_gateway_names", g.path("paymentGatewayNames").isArray()
            ? g.path("paymentGatewayNames")
            : objectMapper.createArrayNode());
        JsonNode viaje = g.path("customerJourneySummary");
        String landing = texto(viaje.path("lastVisit").path("landingPage"));
        if (landing == null || !landing.contains("utm_")) {
            String primera = texto(viaje.path("firstVisit").path("landingPage"));
            landing = primera != null ? primera : landing;
        }
        o.put("landing_site", landing);

        JsonNode s = g.path("shippingAddress");
        ObjectNode envio = o.putObject("shipping_address");
        envio.put("name", texto(s.path("name")));
        envio.put("first_name", texto(s.path("firstName")));
        envio.put("last_name", texto(s.path("lastName")));
        envio.put("address1", texto(s.path("address1")));
        envio.put("address2", texto(s.path("address2")));
        envio.put("city", texto(s.path("city")));
        envio.put("province", texto(s.path("province")));
        envio.put("phone", texto(s.path("phone")));

        JsonNode c = g.path("customer");
        ObjectNode cliente = o.putObject("customer");
        cliente.put("first_name", texto(c.path("firstName")));
        cliente.put("last_name", texto(c.path("lastName")));
        cliente.put("phone", texto(c.path("phone")));

        ArrayNode items = o.putArray("line_items");
        JsonNode lineas = g.path("lineItems").path("nodes");
        for (int i = 0; i < lineas.size(); i++) {
            JsonNode l = lineas.get(i);
            ObjectNode item = items.addObject();
            item.put("title", texto(l.path("title")));
            item.put("variant_title", texto(l.path("variantTitle")));
            item.put("sku", texto(l.path("sku")));
            item.put("quantity", l.path("quantity").asInt(1));
            item.put("price", texto(l.path("originalUnitPriceSet").path("shopMoney").path("amount")));
            item.put("variant_id", texto(l.path("variant").path("legacyResourceId")));
        }
        return o;
    }

    private static String texto(JsonNode n) {
        if (n == null || n.isMissingNode() || n.isNull()) {
            return null;
        }
        String s = n.asString();
        return s == null || s.isBlank() ? null : s;
    }
}
