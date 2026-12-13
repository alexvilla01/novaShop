package mx.novashop.store.ops.shared;

import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Configuración del panel de control (novashop.ops.*, ver application.yml y contracts/api.md). */
@ConfigurationProperties("novashop.ops")
public record OpsProperties(String timezone, Shopify shopify, Confirm confirm) {

    public OpsProperties {
        if (timezone == null || timezone.isBlank()) {
            timezone = "America/Bogota";
        }
        if (shopify == null) {
            shopify = new Shopify(null, null, null, null, null);
        }
        if (confirm == null) {
            confirm = new Confirm(3, 4);
        }
    }

    public ZoneId zoneId() {
        return ZoneId.of(timezone);
    }

    public record Shopify(
        String store,
        String webhookSecret,
        String adminToken,
        String apiVersion,
        String codGateways
    ) {

        public Shopify {
            if (apiVersion == null || apiVersion.isBlank()) {
                apiVersion = "2026-01";
            }
            if (codGateways == null || codGateways.isBlank()) {
                codGateways = "cash on delivery,contra entrega,pago contra entrega,cod";
            }
        }

        public boolean webhookConfigurado() {
            return webhookSecret != null && !webhookSecret.isBlank();
        }

        public boolean syncConfigurado() {
            return store != null && !store.isBlank() && adminToken != null && !adminToken.isBlank();
        }

        /** Nombres de pasarela contra entrega, normalizados (sin tildes, minúsculas). */
        public List<String> codGatewaysNormalizados() {
            return Arrays.stream(codGateways.split(","))
                .map(TextoNormalizado::normalizar)
                .filter(s -> !s.isEmpty())
                .toList();
        }
    }

    public record Confirm(int maxIntentos, int reintentoHoras) {

        public Confirm {
            if (maxIntentos <= 0) {
                maxIntentos = 3;
            }
            if (reintentoHoras <= 0) {
                reintentoHoras = 4;
            }
        }
    }
}
