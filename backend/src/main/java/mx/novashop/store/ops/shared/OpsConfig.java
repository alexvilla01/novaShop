package mx.novashop.store.ops.shared;

import mx.novashop.store.ops.shopify.ShopifyOrderMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Beans del módulo de operaciones (panel de control). */
@Configuration
public class OpsConfig {

    @Bean
    ShopifyOrderMapper shopifyOrderMapper(OpsProperties props) {
        return new ShopifyOrderMapper(props.shopify().codGatewaysNormalizados());
    }
}
