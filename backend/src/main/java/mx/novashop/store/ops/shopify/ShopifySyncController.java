package mx.novashop.store.ops.shopify;

import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Botón "Sincronizar con Shopify" del panel (FR-004). Protegido por la sesión admin. */
@RestController
public class ShopifySyncController {

    private final ShopifySyncService service;

    public ShopifySyncController(ShopifySyncService service) {
        this.service = service;
    }

    @PostMapping("/api/admin/ops/shopify/sync")
    ShopifySyncService.Resultado sincronizar(
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta
    ) {
        return service.sincronizar(desde, hasta);
    }
}
