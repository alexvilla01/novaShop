# Quickstart de validación: Panel de Control de Dropshipping

Guía para comprobar de punta a punta que la feature funciona. Contratos en [contracts/api.md](./contracts/api.md); entidades y fórmulas en [data-model.md](./data-model.md) y [research.md](./research.md) (R-008).

## Prerrequisitos

- Backend y Postgres locales como en [AGENTS.md](../../AGENTS.md) (`./mvnw spring-boot:run`, frontend `npm run dev -- --port 5173 --strictPort`).
- Variables nuevas: `NS_SHOPIFY_STORE`, `NS_SHOPIFY_WEBHOOK_SECRET` (en local cualquier valor de prueba), opcional `NS_SHOPIFY_ADMIN_TOKEN` para el paso 7.
- Fixtures de prueba en `backend/src/test/resources/fixtures/ops/`: `shopify-order-cod.json`, `shopify-order-prepaid.json`, `dropi-export.csv`, `meta-ads-es.csv`, `meta-ads-en.csv`.

## Pruebas automatizadas

```bash
cd backend  && ./mvnw test        # contratos webhook/confirmación/importaciones/reporte/revisión
cd frontend && npm run test       # formatCop, normalización de teléfono en UI, captura de UTM
cd frontend && npx playwright test tests/e2e/ops.spec.ts   # flujo del panel con mocks
```

## Escenarios manuales

1. **Webhook firmado** — enviar `shopify-order-cod.json` a `POST /api/webhooks/shopify/orders` con HMAC calculado con el secreto local.
   Esperado: 200; el pedido aparece en `/admin/confirmar` con total en COP, ciudad y anuncio de origen. Reenviar con el mismo `X-Shopify-Webhook-Id` → sin duplicado.
2. **Webhook no firmado** — mismo cuerpo con HMAC alterado. Esperado: 401 y el pedido no se crea.
3. **Pago anticipado** — `shopify-order-prepaid.json`. Esperado: no entra a la cola; aparece en "Listo para despacho".
4. **Confirmación** — en `/admin/confirmar`, "Abrir WhatsApp" abre `wa.me/57…` con el mensaje prellenado; marcar Confirmado → pasa a `/admin/despacho`. Marcar otro como No contesta 3 veces → queda "Sin confirmar". Cancelar sin motivo → el formulario lo impide.
5. **Importar Dropi** — en `/admin/importar` subir `dropi-export.csv`. Esperado: resumen con actualizados / sin coincidencia / error; importar de nuevo da el mismo estado final.
6. **Importar Meta** — subir `meta-ads-es.csv` y luego `meta-ads-en.csv` del mismo rango. Esperado: el gasto se reemplaza, no se duplica. Un archivo en USD → rechazado con mensaje.
7. **Sync manual** (con tienda de desarrollo de Shopify) — `Sincronizar` en el panel para ayer. Esperado: pedidos faltantes creados, existentes sin duplicar.
8. **Reporte** — `/admin/rentabilidad` del rango de los fixtures, agrupado por anuncio, campaña, producto y canal. Esperado: los totales coinciden con la hoja de cálculo de control `fixtures/ops/reporte-esperado.csv` (diferencia < 1 %, SC-005) y el total general es igual en las cuatro agrupaciones; aparece la advertencia de productos sin costo; "Exportar CSV" descarga las mismas filas.
9. **Revisión diaria** — `Recalcular` en `/admin/revision` con umbrales por defecto. Esperado: un anuncio del fixture sale "Pausar", otro "Escalar", otro "Datos insuficientes", cada uno con sus cifras; aceptar/descartar queda registrado y nada cambia fuera del panel.
10. **Tienda propia** — abrir `/p/{slug}?utm_source=facebook&utm_campaign=123&utm_content=456` y pulsar Comprar. Esperado: el pedido aparece en el reporte bajo canal "Tienda propia" y bajo la campaña `123`.
11. **Acceso** — sin sesión, cualquier `/api/admin/ops/**` → 401 y `/admin/confirmar` redirige a login.

## Verificaciones con datos reales (antes de producción)

- Primer pedido real de prueba en Shopify con Dropify: confirmar el nombre de la pasarela contra entrega (R-004) y que el payload trae la URL de llegada con UTM (R-003).
- Exportación real de Dropi: fijar el perfil de columnas y la tabla de estados (R-006).
