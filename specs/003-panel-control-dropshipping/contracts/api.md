# Contrato REST API: Panel de Control de Dropshipping

Extiende [001/contracts/api.md](../../001-storefront-whatsapp-funnel/contracts/api.md). Errores en `application/problem+json` con `title` amigable en español; nunca detalles internos. Montos en COP enteros. Fechas ISO-8601; parámetros `desde`/`hasta` son fechas (`YYYY-MM-DD`) en `America/Bogota`, ambos inclusive.

## Público (firmado)

### POST /api/webhooks/shopify/orders
Recibe `orders/create`, `orders/updated` y `orders/cancelled` de Shopify.

Cabeceras requeridas: `X-Shopify-Hmac-Sha256`, `X-Shopify-Topic`, `X-Shopify-Webhook-Id`, `X-Shopify-Shop-Domain` (debe coincidir con `NS_SHOPIFY_STORE`).

- 200: aceptado (también si el `X-Shopify-Webhook-Id` ya se procesó: no hace nada).
- 401: HMAC ausente o inválido, o dominio distinto. Cuerpo genérico, se registra el intento sin el payload.
- 413: cuerpo > 1 MB.
- No pasa por `AdminSessionFilter` ni por CORS (llamada servidor a servidor).

## Tienda propia (cambio compatible)

### POST /api/orders
Request: `{ "productSlug": "…", "attribution"?: { "utmSource"?, "utmMedium"?, "utmCampaign"?, "utmTerm"?, "utmContent"?, "fbclid"? } }`
- `attribution` es opcional; cada campo máx. 255 caracteres, se descartan otros. Respuestas sin cambios.

## Administración: `/api/admin/ops/**` (requiere sesión, 401 sin ella)

### Pedidos y confirmación

**GET /api/admin/ops/pedidos/cola**
- 200: `[ PedidoResumen ]` con `estado_confirmacion = PENDIENTE`, o `NO_CONTESTA` con `proximoReintento ≤ ahora`; orden ascendente por `creadoEn`.
- `PedidoResumen`: `{ id, numero, canal, creadoEn, clienteNombre, telefonoValido, ciudad, totalCop, contraEntrega, lineas: [{ nombre, cantidad, precioUnitarioCop }], campanaNombre|null, anuncioNombre|null, estadoConfirmacion, intentosContacto, estadoLogistico, revisionManual }`

**GET /api/admin/ops/pedidos?estadoConfirmacion=&estadoLogistico=&canal=&desde=&hasta=&q=&page=0&size=50**
- 200: `{ content: [PedidoResumen], totalElements, page }`. `q` busca por número, nombre o teléfono.
- Atajo de FR-010: `estadoConfirmacion=LISTO_DESPACHO` = `CONFIRMADO` + `NO_REQUIERE` y `estadoLogistico=SIN_DESPACHAR`.

**GET /api/admin/ops/pedidos/{id}**
- 200: `PedidoDetalle` = `{ resumen: PedidoResumen, direccion, departamento, telefono, telefonoOriginal, guia, fleteCop, fleteDevolucionCop, comisionCop, motivoCancelacion, utm: {...}, eventos: [{ resultado, motivo, nota, usuario, creadoEn }] }` (el resumen va anidado). 404 si no existe.

**GET /api/admin/ops/pedidos/{id}/whatsapp**
- 200: `{ url: "https://wa.me/57XXXXXXXXXX?text=…" }` con mensaje: saludo con nombre, productos y cantidades, total en COP (`es-CO`), dirección y ciudad, y la pregunta de confirmación. 409 si el teléfono es inválido (`title: "Teléfono no válido"`).

**POST /api/admin/ops/pedidos/{id}/confirmacion**
- Request: `{ "resultado": "CONFIRMADO" | "NO_CONTESTA" | "CANCELADO", "motivo"?: "NO_LO_PIDIO" | "CAMBIO_OPINION" | "DATOS_FALSOS" | "OTRO", "nota"?: string ≤ 500 }`
- 200: `PedidoDetalle` actualizado; registra evento con el usuario de la sesión.
- 400: `CANCELADO` sin motivo; resultado inválido.
- 409: el pedido no está en un estado que admita el cambio (p. ej. ya despachado).

**PATCH /api/admin/ops/pedidos/{id}/logistica**
- Ajuste manual puntual: `{ "estadoLogistico", "guia"?, "fleteCop"?, "fleteDevolucionCop"? }` → 200 `PedidoDetalle`; 409 si retrocede desde `ENTREGADO`/`DEVUELTO`.

**POST /api/admin/ops/shopify/sync?desde=&hasta=**
- 200: `{ recibidos, nuevos, actualizados }`. 400 si el rango supera 31 días. 503 con mensaje amigable si faltan credenciales de Shopify.

### Importaciones

**POST /api/admin/ops/importaciones/dropi** (multipart `file`)
**POST /api/admin/ops/importaciones/meta** (multipart `file`)
- 200: `ResumenImportacion` `{ id, tipo, filasTotal, filasOk, filasSinCoincidencia, filasError, problemas: [{ fila, referencia, motivo }] }` (`referencia` = número de pedido, guía o id de anuncio; nunca nombres ni teléfonos).
- 400: archivo vacío, archivo de Excel (.xlsx: hay que guardarlo como CSV), encabezados irreconocibles (lista las columnas esperadas), moneda distinta de COP (Meta).
- 413: > 10 MB o > 50 000 filas.

**GET /api/admin/ops/importaciones?tipo=dropi|meta&page=0** → historial paginado (20 por página) `{ content: [{ id, tipo, archivoNombre, usuario, creadoEn, filasTotal, filasOk, filasSinCoincidencia, filasError }], totalElements, page }`. 400 si `tipo` es otro valor.

### Costos

**GET /api/admin/ops/costos/productos?pendientes=true|false** → `[{ id, clave, nombre, costoCop|null, actualizadoEn }]`
**PUT /api/admin/ops/costos/productos/{id}** `{ "costoCop": ≥ 0 }` → 200 con el producto. Afecta pedidos nuevos y completa las líneas que estaban "Costo pendiente"; las líneas con costo congelado no cambian. 404 si no existe.
**GET /api/admin/ops/costos/parametros** → parámetros vigentes + historial.
**POST /api/admin/ops/costos/parametros** `{ vigenteDesde, comisionRecaudoPct (0–100), comisionMinimaCop, fleteDefectoCop, fleteDevolucionDefectoCop }` → 201. 400 si `vigenteDesde` ya existe.

### Reporte de rentabilidad

**GET /api/admin/ops/reporte?desde=&hasta=&agrupar=producto|campana|anuncio|canal&canal=`
- 200:
```json
{
  "desde": "2026-12-01", "hasta": "2026-12-07", "agrupar": "anuncio",
  "filas": [ FilaReporte ],
  "total": FilaReporte,
  "advertencias": [ "3 productos sin costo registrado", "Sin gasto cargado para 2026-12-06" ]
}
```
- `FilaReporte`: `{ clave, nombre, pedidos, confirmados, tasaConfirmacion, entregados, devueltos, enCurso, noDespachados, tasaEntrega, ingresoEntregadoCop, costoCop, gastoCop, utilidadNetaCop, roasReal|null, cpaEntregadoCop|null }`
- Pedidos sin anuncio → fila `clave: "sin-atribucion"`. Anuncios con gasto y sin pedidos aparecen con utilidad = −gasto.
- `tasaEntrega` = entregados ÷ (entregados + devueltos); `roasReal` = ingreso ÷ gasto (null si gasto = 0).
- 400: rango inválido o > 366 días.

**GET /api/admin/ops/reporte.csv?…mismos parámetros…** → `text/csv; charset=utf-8` con BOM, separador `;`, mismas columnas (FR-020).

### Revisión diaria

**GET /api/admin/ops/revision?fecha=YYYY-MM-DD** (def. hoy) → `{ fecha, generadaEn (null si no se ha calculado), umbrales, sugerencias: [ { id, anuncioId, anuncioNombre, campanaNombre, tipo, gastoCop, pedidos, confirmados, entregados, devueltos, enCurso, ingresoEntregadoCop, roasReal, roasEstimado, cpaEntregadoCop, motivo, decision, decididoPor, decididoEn } ] }`, ordenadas Pausar, Escalar, Mantener, Datos insuficientes y por gasto
**POST /api/admin/ops/revision/recalcular** → 200 con la revisión de hoy (no toca sugerencias ya decididas).
**POST /api/admin/ops/revision/sugerencias/{id}/decision** `{ "decision": "ACEPTADA" | "DESCARTADA" }` → 200 con la sugerencia. 409 si ya fue decidida, 404 si no existe.
**GET / PUT /api/admin/ops/revision/umbrales** `{ roasMinimo, roasEscalar, cpaMaximoCop?, gastoMinimoCop, ventanaDias (1–30), tasaEntregaEsperada? (0–100 %; vacío = histórico de 30 días) }` → umbrales actuales / actualizados. 400 si `roasEscalar ≤ roasMinimo` o un valor está fuera de rango.

## Configuración nueva (variables de entorno)

| Variable | Uso |
|---|---|
| `NS_SHOPIFY_STORE` | dominio `xxx.myshopify.com` |
| `NS_SHOPIFY_WEBHOOK_SECRET` | secreto para verificar HMAC |
| `NS_SHOPIFY_ADMIN_TOKEN` | token de la Admin API (solo lectura de pedidos) para sync |
| `NS_SHOPIFY_COD_GATEWAYS` | lista separada por comas (R-004) |
| `NS_CONFIRM_MAX_INTENTOS`, `NS_CONFIRM_REINTENTO_HORAS` | cola de confirmación |
| `NS_TIMEZONE` | def. `America/Bogota` |
| `NS_DROPI_COLUMNAS` | alias extra de columnas del export de Dropi: `campo=alias1\|alias2;…` (campos `numero`, `guia`, `estado`, `flete`, `fleteDevolucion`, `telefono`, `fecha`) |
| `NS_DROPI_ESTADOS` | equivalencias extra de estados de Dropi: `texto de Dropi=ESTADO;…` (`SIN_DESPACHAR`, `DESPACHADO`, `EN_TRANSITO`, `NOVEDAD`, `ENTREGADO`, `DEVUELTO`) |
