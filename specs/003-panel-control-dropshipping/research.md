# Research: Panel de Control de Dropshipping (Colombia)

**Feature**: [spec.md](./spec.md) · **Plan**: [plan.md](./plan.md) · **Fecha**: 2026-12-13

Cada decisión indica qué se eligió, por qué y qué se descartó. Las marcadas **(verificar)** dependen de información de terceros que no se pudo confirmar en documentación oficial y tienen una tarea de verificación en `tasks.md`.

---

## R-001 · Recepción de pedidos de Shopify

- **Decision**: webhooks `orders/create` y `orders/updated` (formato JSON) hacia `POST /api/webhooks/shopify/orders`, registrados desde una app personalizada de la tienda. Verificación con HMAC-SHA256 del cuerpo **crudo** usando el secreto de la app, comparado en tiempo constante con la cabecera `X-Shopify-Hmac-Sha256` (base64). Idempotencia por `X-Shopify-Webhook-Id` (tabla de entregas procesadas) y por `shopify_order_id` único (upsert).
- **Rationale**: es el mecanismo estándar de Shopify, llega en segundos (SC-001) y no exige polling. El HMAC cubre el caso borde "mensajes no auténticos" y FR-001. Shopify reintenta entregas fallidas, por eso la idempotencia doble (FR-003).
- **Responder rápido**: el controlador valida HMAC, guarda el payload y responde `200` en < 1 s; el procesamiento (upsert del pedido) ocurre en la misma transacción porque el volumen esperado es bajo (decenas a cientos de pedidos/día). Si el volumen crece se mueve a cola interna.
- **Alternatives considered**: polling periódico a la Admin API (latencia y cuota); Shopify Flow → HTTP (requiere plan con Flow avanzado y no firma igual); app pública (innecesaria para una sola tienda).
- **(verificar)** Cómo se crea hoy la app personalizada (admin de la tienda vs. Dev Dashboard) y dónde se obtiene el secreto de firma de webhooks.

## R-002 · Sincronización manual (FR-004)

- **Decision**: `POST /api/admin/ops/shopify/sync?desde=&hasta=` consulta la GraphQL Admin API (`orders(query: "created_at:>=… created_at:<=…")`, paginado por cursor) con un token de acceso de la app (`NS_SHOPIFY_ADMIN_TOKEN`) y reutiliza el mismo upsert del webhook.
- **Rationale**: recupera huecos tras una caída sin depender de reintentos de Shopify. Mismo mapeo → misma lógica idempotente.
- **Alternatives considered**: importar CSV de pedidos de Shopify (manual y sin atribución completa).

## R-003 · Atribución de anuncio

- **Decision**: en los anuncios de Meta se configuran parámetros de URL dinámicos: `utm_source=facebook&utm_medium=paid&utm_campaign={{campaign.id}}&utm_term={{adset.id}}&utm_content={{ad.id}}`. En Shopify el pedido trae la URL de llegada (`landing_site` en el payload del webhook; `customerJourneySummary` en GraphQL); el backend extrae `utm_*` y `fbclid` de esa URL. Campañas y anuncios se identifican por **id** (FR-016); los nombres llegan con la importación de gasto.
- **Rationale**: usar ids evita que renombrar un anuncio rompa el histórico y permite unir pedidos con gasto sin ambigüedad.
- **Tienda propia (FR-005)**: `LandingPage` lee `utm_*`/`fbclid` de `location.search`, los guarda en `sessionStorage` (para sobrevivir navegación interna) y los envía en `POST /api/orders` como campo opcional `attribution`.
- **Alternatives considered**: atribución por píxel/Conversions API (no da id de anuncio por pedido al comerciante); nombres de campaña en UTM (se rompen al renombrar).
- **(verificar)** Que el payload de `orders/create` de la versión de API usada incluya la URL de llegada con la query string completa cuando el checkout es el de Dropify.

## R-004 · Detección de pago contra entrega

- **Decision**: un pedido es contra entrega si alguno de sus `payment_gateway_names` coincide (sin mayúsculas/acentos) con la lista configurable `NS_SHOPIFY_COD_GATEWAYS` (por defecto: `cash on delivery`, `contra entrega`, `pago contra entrega`, `cod`) o si `financial_status = pending` sin transacciones. Los demás se tratan como pago anticipado y saltan la cola (caso borde).
- **Rationale**: el nombre de la pasarela depende de cómo Dropify/el checkout de un paso registren el pedido; hacerlo configurable evita cambios de código.
- **(verificar)** Nombre exacto de la pasarela que deja el formulario de Dropify en pedidos reales (se obtiene del primer pedido de prueba).

## R-005 · Teléfonos de Colombia (FR-007)

- **Decision**: normalización propia sin dependencia: quitar todo lo que no sea dígito; si tiene 10 dígitos y empieza por `3` → `57` + número; si tiene 12 y empieza por `573` → tal cual; en otro caso queda **inválido** y el pedido se marca "Revisión manual". El enlace es `https://wa.me/{57XXXXXXXXXX}?text={mensaje urlencoded}`.
- **Rationale**: los pedidos contra entrega en Colombia son casi siempre celulares (10 dígitos, prefijo 3). Una librería completa (libphonenumber) es más peso del necesario.
- **Alternatives considered**: libphonenumber (correcto pero innecesario para un solo país).

## R-006 · Estado logístico de Dropi (FR-011, FR-012)

- **Decision**: importación del archivo de pedidos que exporta el panel de Dropi (CSV o XLSX guardado como CSV). Mapeo de columnas por **perfil configurable** (`dropi.columns.*`: número de pedido de la tienda, guía, estado, valor flete, valor flete devolución, fecha). Estados de Dropi se traducen a los del panel con una tabla de equivalencias configurable; los no reconocidos quedan como "Sin mapear" y se listan en el resumen. Emparejamiento por número de pedido de Shopify (`#1001`); si falta, por teléfono + fecha ±2 días, marcado como "coincidencia aproximada" para revisión.
- **Idempotencia**: cada fila produce el estado final del pedido (no suma); reimportar da el mismo resultado. Se guarda hash del archivo y resumen en `importacion`.
- **Rationale**: no hay API pública documentada de Dropi. El listado de un servidor MCP (`mcp.dropi.co`) proviene de un agregador de terceros; si Dropi confirma una integración oficial, se añade un adaptador que produce las mismas filas normalizadas, sin cambiar la lógica (puerto `LogisticsStatusSource`).
- **Alternatives considered**: scraping del panel de Dropi (frágil y probablemente contra sus términos); actualización a mano pedido por pedido (lento; queda como acción secundaria en el detalle del pedido).
- **(verificar)** Obtener un archivo de exportación real de Dropi Colombia para fijar los nombres de columna y la lista de estados.

## R-007 · Gasto publicitario de Meta (FR-015)

- **Decision**: importación del informe exportado de Ads Manager con desglose **por día** a nivel **anuncio**. Se aceptan encabezados en español e inglés mediante alias (p. ej. `Día`/`Day`, `Identificador del anuncio`/`Ad ID`, `Nombre del anuncio`/`Ad name`, `Identificador de la campaña`/`Campaign ID`, `Importe gastado (COP)`/`Amount spent (COP)`, `Impresiones`/`Impressions`, `Clics en el enlace`/`Link clicks`). Si la columna de importe no está en COP, se rechaza (caso borde). Reimportar un rango **reemplaza** el gasto de esas fechas y anuncios (upsert por `fecha + ad_id`).
- **Rationale**: no requiere app de Meta ni revisión de permisos para empezar; cubre la necesidad diaria.
- **Mejora posterior**: Marketing API (`/act_{id}/insights?level=ad&time_increment=1`) con un token de sistema; mismo upsert.
- **Alternatives considered**: empezar directo con la Marketing API (más configuración y revisión de app antes de tener valor).

## R-008 · Dinero y costos

- **Decision**: las tablas nuevas guardan pesos colombianos enteros en `BIGINT` (`*_cop`), sin centavos. Los precios de Shopify (`"79900.00"`) se redondean a peso. Los pedidos de la tienda propia (hoy en `*_cents`) se convierten dividiendo entre 100 al reflejarse en el panel hasta que la feature 004 migre la tienda a COP.
- **Costos congelados (FR-014)**: al crear el pedido se copian a cada línea el costo de proveedor vigente y, al pedido, la comisión y fletes por defecto vigentes. Cuando Dropi informa fletes reales, sustituyen a los por defecto.
- **Fórmulas** (por pedido):
  - Ingreso entregado = total del pedido si estado logístico = Entregado; 0 en otro caso.
  - Costo = (costo proveedor × cantidad + flete + comisión de recaudo) si Entregado; (flete + flete devolución) si Devuelto; 0 si Cancelado/Sin confirmar antes de despacho.
  - Utilidad neta (grupo) = Σ ingreso entregado − Σ costo − gasto publicitario del grupo.
  - ROAS real = Σ ingreso entregado ÷ gasto. CPA entregado = gasto ÷ nº entregados.
  - Pedidos "En curso" (despachado/en tránsito/novedad) no suman ingreso ni costo y se muestran aparte.
- **Rationale**: COP no usa centavos en la práctica; enteros evitan errores de redondeo.
- **Implementación**: el reporte agrega en Java los pedidos del rango (con sus líneas) y lee el gasto con SQL. Así reparte ingreso, costos y gasto por línea en la agrupación por producto con reparto exacto (la última parte se lleva el residuo), y las filas de cualquier agrupación suman el total. Con miles de pedidos al mes sigue siendo inmediato; si el volumen crece, se puede pasar a agregación SQL.

## R-009 · Revisión diaria (FR-021, FR-022)

- **Decision**: tarea `@Scheduled(cron = "0 0 6 * * *", zone = "America/Bogota")` que calcula, para cada anuncio con gasto en la ventana configurada (por defecto 3 días), una sugerencia: **Datos insuficientes** si gasto < mínimo para juzgar; **Pausar** si ROAS real < mínimo o CPA entregado > máximo; **Escalar** si ROAS real ≥ umbral de escalado; **Mantener** en otro caso. También se puede recalcular a demanda. Las sugerencias se guardan con sus cifras y la decisión del dueño.
- **Nota de datos**: como la entrega tarda días, la regla usa además la **tasa de confirmación** y los pedidos en curso con una tasa de entrega histórica esperada (configurable, por defecto la de los últimos 30 días) para no castigar anuncios recientes. Se muestra siempre qué parte es real y qué parte estimada.
- **Rationale**: cumple "solo sugerencias" (FR-023) y queda lista antes de que empiece el día (SC-007).

## R-010 · Seguridad y datos personales

- **Decision**: el endpoint de webhooks es la única ruta nueva pública y solo acepta cuerpos con HMAC válido (401 sin detalles en otro caso); límite de tamaño 1 MB. Todas las demás rutas viven bajo `/api/admin/ops/**`, ya protegidas por `AdminSessionFilter`. Los datos de clientes (nombre, teléfono, dirección) no se escriben en logs; el payload crudo del webhook se guarda 30 días para depuración y luego se purga (tarea programada). Subidas CSV: máx. 10 MB, solo `text/csv`/texto plano, parseo con límite de filas (50 000).
- **Rationale**: Ley 1581 de 2012 (minimización y finalidad), constitución §5.

## R-011 · Arquitectura en el backend

- **Decision**: nuevo módulo `mx.novashop.store.ops` (panel de operaciones) con la misma división que los módulos existentes (`api`, `app`, `domain`, `repo`) y subpaquetes por capacidad: `ops.pedido` (pedidos unificados + confirmación), `ops.shopify` (webhook, sync, mapeo), `ops.logistica` (importación Dropi), `ops.ads` (importación Meta), `ops.costos`, `ops.reporte`, `ops.revision`. Las consultas del reporte son agregaciones JPQL/SQL parametrizadas (constitución §2).
- **Pedidos unificados**: una tabla `pedido` con `canal` (`SHOPIFY` | `TIENDA_PROPIA`). `OrderService` de la tienda propia publica un evento de aplicación tras crear la `orden`; un listener del módulo `ops` crea el `pedido` espejo con su atribución. Así la tienda no depende del panel y el reporte consulta una sola tabla.
- **Alternatives considered**: reutilizar la tabla `orden` (le faltan cliente, líneas, estados y no encaja con pedidos multi-producto de Shopify); vista SQL que una `orden` y `pedido` (complica estados y costos).

## R-012 · Frontend

- **Decision**: nuevas páginas lazy dentro de `/admin/*` (tema claro): `confirmar`, `despacho`, `rentabilidad`, `revision`, `importar`, `costos`. Tablas con Tailwind, sin librería de gráficos en esta versión (cifras y tablas; un gráfico de tendencia puede venir después). Formato `Intl.NumberFormat("es-CO", { style: "currency", currency: "COP", maximumFractionDigits: 0 })` en `lib/format.ts` (`formatCop`). Fechas en `America/Bogota`.
- **Rationale**: mantener el bundle del admin pequeño y separado del storefront.
