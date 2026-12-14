---

description: "Task list for feature 003 - Panel de Control de Dropshipping (Colombia)"
---

# Tasks: Panel de Control de Dropshipping (Colombia)

**Input**: Design documents from `specs/003-panel-control-dropshipping/`

**Prerequisites**: [plan.md](./plan.md), [spec.md](./spec.md), [research.md](./research.md), [data-model.md](./data-model.md), [contracts/api.md](./contracts/api.md), [quickstart.md](./quickstart.md)

**Tests**: incluidos (contrato MockMvc standalone + unitarios JUnit/Vitest + E2E Playwright con mocks), siguiendo la convención de la feature 001 y los archivos listados en plan.md y quickstart.md. Recordatorios de AGENTS.md: clases/paquetes de test backend `public`; cada test Vitest importa `@testing-library/jest-dom/vitest`.

**Organization**: tareas agrupadas por historia de usuario (US1–US6 de spec.md) para implementar y probar cada una por separado.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: se puede hacer en paralelo (archivos distintos, sin dependencias pendientes)
- **[Story]**: historia de usuario a la que pertenece (US1…US6)

## Path Conventions

- `BE` = `backend/src/main/java/mx/novashop/store`
- `BT` = `backend/src/test/java/mx/novashop/store`
- `FE` = `frontend/src`
- Recursos backend: `backend/src/main/resources`, fixtures de test: `backend/src/test/resources/fixtures/ops`

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: configuración y verificaciones con datos reales que condicionan decisiones de research.

- [X] T001 Añadir bloque `novashop.ops` a `backend/src/main/resources/application.yml` con `shopify.store: ${NS_SHOPIFY_STORE:}`, `shopify.webhook-secret: ${NS_SHOPIFY_WEBHOOK_SECRET:}`, `shopify.admin-token: ${NS_SHOPIFY_ADMIN_TOKEN:}`, `shopify.cod-gateways: ${NS_SHOPIFY_COD_GATEWAYS:cash on delivery,contra entrega,pago contra entrega,cod}`, `confirm.max-intentos: ${NS_CONFIRM_MAX_INTENTOS:3}`, `confirm.reintento-horas: ${NS_CONFIRM_REINTENTO_HORAS:4}`, `timezone: ${NS_TIMEZONE:America/Bogota}` y `spring.servlet.multipart.max-file-size: 10MB`
- [X] T002 [P] Documentar las variables `NS_SHOPIFY_*`, `NS_CONFIRM_*`, `NS_TIMEZONE` en `deploy/.env.example` y pasarlas al servicio backend en `deploy/docker-compose.yml`
- [X] T003 [P] Añadir a `deploy/README.md` la sección "Shopify": crear la app personalizada con permiso de solo lectura de pedidos, registrar webhooks `orders/create`, `orders/updated`, `orders/cancelled` (JSON) hacia `https://<api>/api/webhooks/shopify/orders`, y la plantilla de parámetros de URL de Meta `utm_source=facebook&utm_medium=paid&utm_campaign={{campaign.id}}&utm_term={{adset.id}}&utm_content={{ad.id}}` (research R-001, R-003)
- [ ] T004 [P] Crear fixtures de prueba en `backend/src/test/resources/fixtures/ops/`: `shopify-order-cod.json` (contra entrega, 2 líneas, `landing_site` con UTM y `fbclid`, teléfono `300 123 4567`), `shopify-order-prepaid.json`, `shopify-order-cod-edited.json` (misma orden con otra dirección), `dropi-export.csv`, `meta-ads-es.csv`, `meta-ads-en.csv`, `meta-ads-usd.csv` y `reporte-esperado.csv` (resultado calculado a mano con las fórmulas de research R-008) _(Parcial: JSON de Shopify y CSV de Dropi y Meta creados; `dropi-export.csv` usa columnas provisionales hasta T005. ReporteServiceTest arma su escenario en código en lugar de `reporte-esperado.csv`.)_
- [ ] T005 Registrar en `specs/003-panel-control-dropshipping/research.md` los resultados de las verificaciones (R-001 creación de la app, R-003 URL de llegada con UTM en pedidos de Dropify, R-004 nombre de pasarela contra entrega, R-006 columnas y estados del export real de Dropi) y ajustar fixtures T004 si difieren. **Bloquea la Phase 5 (US3) para R-006; el resto puede avanzar con los valores por defecto.**

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: modelo de datos, utilidades y navegación que todas las historias necesitan.

**⚠️ CRITICAL**: ninguna historia empieza antes de terminar esta fase.

- [X] T006 Crear `backend/src/main/resources/db/migration/V3__panel_control.sql` (portable PostgreSQL 15+/H2) con todas las tablas de data-model.md: `pedido` (incluye `UNIQUE (canal, externo_id)`, `canal` IN (`SHOPIFY`,`TIENDA_PROPIA`), `estado_confirmacion` IN (`PENDIENTE`,`CONFIRMADO`,`NO_CONTESTA`,`SIN_CONFIRMAR`,`CANCELADO`,`NO_REQUIERE`), `estado_logistico` IN (`SIN_DESPACHAR`,`DESPACHADO`,`EN_TRANSITO`,`NOVEDAD`,`ENTREGADO`,`DEVUELTO`), `motivo_cancelacion` IN (`NO_LO_PIDIO`,`CAMBIO_OPINION`,`DATOS_FALSOS`,`OTRO`), `total_cop BIGINT >= 0`, `intentos_contacto INT >= 0`, índices `(estado_confirmacion, proximo_reintento)`, `(creado_en)`, `(anuncio_id, creado_en)`, `(campana_id, creado_en)`), `pedido_linea` (`cantidad INT > 0`, `precio_unitario_cop BIGINT >= 0`, FK `ON DELETE CASCADE`), `evento_confirmacion`, `producto_costo` (`clave VARCHAR(60)` único, `costo_cop BIGINT >= 0` NULL), `parametros_costo` (`vigente_desde` único), `anuncio_meta` (PK `anuncio_id VARCHAR(40)`), `gasto_diario` (`UNIQUE (fecha, anuncio_id)`, `gasto_cop BIGINT >= 0`), `importacion` (`tipo` IN (`DROPI`,`META`)), `webhook_entrega` (PK `webhook_id VARCHAR(80)`), `umbral_revision` (fila única con defaults `roas_minimo 1.5`, `roas_escalar 3.0`, `gasto_minimo_cop 50000`, `ventana_dias 3`) y `sugerencia` (`UNIQUE (fecha, anuncio_id)`); insertar una fila inicial en `parametros_costo` con valores 0 _(Nota: V3, porque V2 lo usa el seed de demo; las restricciones CHECK de listas se escriben con OR para H2.)_
- [X] T007 [P] Crear `BE/ops/shared/OpsProperties.java` (record `@ConfigurationProperties("novashop.ops")` con los campos de T001) y registrarlo en `BE/shared/NovaConfig.java` junto con `@EnableScheduling` y un `Clock` en zona `America/Bogota`
- [X] T008 [P] Crear entidades JPA `BE/ops/pedido/domain/PedidoEntity.java`, `PedidoLineaEntity.java`, `EventoConfirmacionEntity.java` y enums `Canal`, `EstadoConfirmacion`, `EstadoLogistico`, `MotivoCancelacion` según data-model.md (longitudes verbatim: `numero VARCHAR(20)`, `cliente_nombre VARCHAR(140)`, `cliente_telefono VARCHAR(20)`, `telefono_original VARCHAR(40)`, `direccion VARCHAR(300)`, `utm_* VARCHAR(80)`, `campana_id/conjunto_id/anuncio_id VARCHAR(40)`, `fbclid VARCHAR(255)`, `guia VARCHAR(60)`, `nota VARCHAR(500)`)
- [X] T009 [P] Crear repositorios `BE/ops/pedido/repo/PedidoRepository.java` (con `findByCanalAndExternoId`) y `EventoConfirmacionRepository.java`
- [X] T010 [P] Implementar `BE/ops/shared/TelefonoColombia.java` (research R-005: 10 dígitos que empiezan por 3 → `57`+número; 12 dígitos que empiezan por `573` → igual; otro → vacío) con prueba `BT/ops/TelefonoColombiaTest.java` (casos: con espacios, con `+57`, fijo de 7 dígitos, vacío)
- [X] T011 [P] Implementar `BE/ops/shared/CsvReader.java` (RFC 4180, detecta `;` o `,`, quita BOM, encabezados normalizados sin tildes ni mayúsculas, límite 50 000 filas → excepción mapeada a 413) con prueba `BT/ops/CsvReaderTest.java`
- [X] T012 [P] Añadir excepciones `ConflictException` (409) y `PayloadTooLargeException` (413) en `BE/shared/` y su manejo `problem+json` en `BE/shared/ApiExceptionHandler.java`
- [X] T013 [P] Añadir `formatCop` (`Intl.NumberFormat("es-CO", { style: "currency", currency: "COP", maximumFractionDigits: 0 })`) y `formatFechaBogota` en `FE/lib/format.ts` con prueba `FE/lib/__tests__/formatCop.test.ts`
- [X] T014 [P] Crear `FE/admin/ops/opsApi.ts` con tipos de contracts/api.md (`PedidoResumen`, `PedidoDetalle`, `ResumenImportacion`, `FilaReporte`, `Sugerencia`, `Umbrales`) y helpers fetch con manejo de 401 → login, reutilizando `FE/lib/apiClient.ts`
- [X] T015 Añadir enlaces de navegación (Confirmar, Despacho, Rentabilidad, Revisión, Importar, Costos) en `FE/admin/AdminLayout.tsx` y rutas lazy `confirmar`, `despacho`, `rentabilidad`, `revision`, `importar`, `costos` dentro de `/admin/*` en `FE/app/main.tsx` (páginas vacías placeholder en `FE/admin/ops/`) _(Nota: por ahora solo Confirmar, Despacho y Rentabilidad; Importar y Costos se añadieron con US3–US4 y Revisión con US5.)_

**Checkpoint**: migración aplica en Postgres y H2; `./mvnw test` y `npm run test` en verde; el admin muestra la nueva navegación.

---

## Phase 3: User Story 1 - Confirmar pedidos contra entrega por WhatsApp (Priority: P1) 🎯 MVP

**Goal**: los pedidos de Shopify llegan solos al panel y el operador los confirma por WhatsApp antes del despacho.

**Independent Test**: enviar `shopify-order-cod.json` firmado al webhook → aparece en `/admin/confirmar`; "Abrir WhatsApp" genera `wa.me/57…`; al marcar Confirmado pasa a `/admin/despacho` (quickstart 1–4).

### Tests for User Story 1

- [X] T016 [P] [US1] Prueba de contrato del webhook en `BT/ops/ShopifyWebhookContractTest.java`: 200 con HMAC válido y pedido creado con UTM/fbclid; 401 con HMAC inválido o dominio distinto (pedido no creado); 200 sin duplicar con el mismo `X-Shopify-Webhook-Id`; 200 sin duplicar con otro webhook id y mismo pedido; prepago → `NO_REQUIERE`; `shopify-order-cod-edited.json` sobre un pedido `CONFIRMADO` → vuelve a `PENDIENTE` con evento `REABIERTO`; `orders/cancelled` → `CANCELADO`; 413 con cuerpo > 1 MB
- [X] T017 [P] [US1] Prueba de contrato de confirmación en `BT/ops/ConfirmacionContractTest.java`: cola ordenada por antigüedad; `CONFIRMADO` registra usuario de sesión y evento; `CANCELADO` sin motivo → 400; `NO_CONTESTA` incrementa intentos y fija `proximo_reintento`; al llegar a `max-intentos` → `SIN_CONFIRMAR`; `GET …/whatsapp` con teléfono inválido → 409; sin sesión → 401; filtro `LISTO_DESPACHO`
- [X] T018 [P] [US1] Prueba unitaria del mapeo en `BT/ops/ShopifyOrderMapperTest.java`: extracción de `utm_*`/`fbclid` desde `landing_site`, detección contra entrega por `payment_gateway_names` (sin mayúsculas/acentos) y `financial_status=pending`, redondeo de `"79900.00"` a 79900, teléfono desde `shipping_address.phone` o `customer.phone`

### Implementation for User Story 1

- [X] T019 [P] [US1] Implementar `BE/ops/shopify/HmacVerifier.java` (HMAC-SHA256 del cuerpo crudo, base64, comparación con `MessageDigest.isEqual`)
- [X] T020 [P] [US1] Crear `BE/ops/shopify/WebhookEntregaEntity.java` y `WebhookEntregaRepository.java` (dedupe por `webhook_id`)
- [X] T021 [US1] Implementar `BE/ops/shopify/ShopifyOrderMapper.java` (JSON de pedido Shopify → `PedidoUpsert` record) según research R-003/R-004/R-005/R-008
- [X] T022 [US1] Implementar `BE/ops/pedido/app/PedidoUpsertService.java`: upsert idempotente por `(canal, externo_id)`; estado inicial `PENDIENTE` si contra entrega, si no `NO_REQUIERE`; `revision_manual = true` si teléfono inválido; reabrir a `PENDIENTE` si cambian líneas, cantidades o dirección de un pedido `CONFIRMADO`/`NO_CONTESTA`; cancelado en Shopify → `CANCELADO` motivo `OTRO` nota "Cancelado en Shopify"; congelar costos (usa `producto_costo` y `parametros_costo` si existen; si no, NULL/0)
- [X] T023 [US1] Implementar `BE/ops/shopify/ShopifyWebhookController.java` (`POST /api/webhooks/shopify/orders`, `@RequestBody byte[]`, valida cabeceras y HMAC, dedupe, delega en `PedidoUpsertService`, responde 200; nunca loguea datos del cliente) y confirmar que `AdminSessionFilter` y CORS no lo afectan
- [X] T024 [US1] Implementar `BE/ops/pedido/app/ConfirmacionService.java` (transiciones de data-model.md "Confirmación", eventos con usuario de `request.getAttribute("adminUsername")`, 409 en transiciones inválidas)
- [X] T025 [US1] Implementar `BE/ops/pedido/app/WhatsappConfirmacionLink.java` (mensaje: saludo con nombre, productos y cantidades, total `es-CO` COP, dirección y ciudad, pregunta de confirmación; `https://wa.me/57XXXXXXXXXX?text=` urlencoded)
- [X] T026 [US1] Implementar `BE/ops/pedido/api/PedidoAdminController.java`: `GET /api/admin/ops/pedidos/cola`, `GET /api/admin/ops/pedidos` (filtros y `LISTO_DESPACHO`), `GET /api/admin/ops/pedidos/{id}`, `GET /api/admin/ops/pedidos/{id}/whatsapp`, `POST /api/admin/ops/pedidos/{id}/confirmacion`, `PATCH /api/admin/ops/pedidos/{id}/logistica` con DTOs record y Bean Validation (`nota` ≤ 500)
- [X] T027 [US1] Implementar `BE/ops/shopify/ShopifySyncService.java` + endpoint `POST /api/admin/ops/shopify/sync?desde=&hasta=` en `BE/ops/shopify/ShopifySyncController.java` (GraphQL Admin API con `RestClient`, paginación por cursor, reutiliza `ShopifyOrderMapper`/`PedidoUpsertService`; 400 si rango > 31 días; 503 amigable sin credenciales)
- [X] T028 [P] [US1] Construir `FE/admin/ops/ConfirmarPage.tsx`: cola con número, fecha, cliente, ciudad, líneas, total `formatCop`, anuncio de origen, intentos; botones "Abrir WhatsApp" (nueva pestaña), Confirmado, No contesta, Cancelado (modal con motivo obligatorio y nota); aviso para `revisionManual`; botón "Sincronizar con Shopify" (rango de fechas)
- [X] T029 [P] [US1] Construir `FE/admin/ops/DespachoPage.tsx`: lista `LISTO_DESPACHO` y sección destacada de pedidos en `NOVEDAD`, con ajuste manual de estado logístico/guía
- [X] T030 [US1] E2E con mocks del flujo de confirmación en `frontend/tests/e2e/ops.spec.ts` (cola → WhatsApp → confirmar → aparece en despacho; cancelar exige motivo)

**Checkpoint**: US1 usable sola: pedidos reales de Shopify entran, se confirman y se ve qué despachar.

---

## Phase 4: User Story 2 - Rentabilidad real por producto, campaña y anuncio (Priority: P1)

**Goal**: reporte por rango de fechas con pedidos, confirmación, entrega, ingresos, costos, gasto, utilidad, ROAS real y CPA entregado.

**Independent Test**: con fixtures de pedidos, estados, costos y gasto, `/admin/rentabilidad` coincide con `reporte-esperado.csv` (< 1 % de diferencia) y el total general es igual en todas las agrupaciones (quickstart 8). Antes de US3/US4 funciona con pedidos y confirmación (ingresos y gasto en 0 con advertencias).

### Tests for User Story 2

- [X] T031 [P] [US2] Prueba de servicio en `BT/ops/ReporteServiceTest.java` contra `reporte-esperado.csv`: fórmulas de research R-008 (ingreso solo entregados; costo entregado = proveedor×cantidad + flete + comisión; costo devuelto = flete + flete devolución; "En curso" fuera de ingreso/costo), fila `sin-atribucion`, anuncio con gasto sin pedidos (utilidad = −gasto), `roasReal` null con gasto 0, `tasaEntrega` = entregados ÷ (entregados + devueltos), totales iguales en agrupaciones `producto|campana|anuncio|canal`, advertencias de costo pendiente y días sin gasto, rango en `America/Bogota`
- [X] T032 [P] [US2] Prueba de contrato en `BT/ops/ReporteContractTest.java`: 400 rango inválido o > 366 días; `reporte.csv` con BOM, separador `;` y mismas columnas; 401 sin sesión

### Implementation for User Story 2

- [X] T033 [US2] Implementar `BE/ops/reporte/ReporteService.java` con agregaciones SQL/JPQL parametrizadas por `producto`, `campana`, `anuncio`, `canal` (join con `gasto_diario` y `anuncio_meta` por `anuncio_id`/`campana_id`; reparto por línea para agrupación por producto, conteo de pedido una sola vez por anuncio) y records `FilaReporte`, `Reporte` _(Nota: agregación en Java sobre los pedidos del rango para repartir montos por línea sin perder pesos; el gasto se lee con SQL de `gasto_diario`/`anuncio_meta`.)_
- [X] T034 [P] [US2] Implementar `BE/ops/reporte/ReporteCsvWriter.java` (UTF-8 con BOM, `;`, montos enteros)
- [X] T035 [US2] Implementar `BE/ops/reporte/ReporteController.java`: `GET /api/admin/ops/reporte` y `GET /api/admin/ops/reporte.csv`
- [X] T036 [US2] Construir `FE/admin/ops/RentabilidadPage.tsx`: selector de rango (atajos hoy, 7 y 30 días), agrupación, filtro de canal, tabla con todas las columnas de `FilaReporte`, fila de total, utilidad negativa resaltada, advertencias visibles y botón "Exportar CSV"
- [X] T037 [US2] Añadir el escenario de reporte a `frontend/tests/e2e/ops.spec.ts` (cambiar agrupación mantiene el total; exportar descarga CSV) _(Nota: Chromium no permite simular descargas de `<a download>`; el E2E valida que el enlace lleve los filtros y el contenido del CSV lo valida ReporteContractTest.)_

**Checkpoint**: US1 + US2 = MVP. El dueño ya ve confirmación e ingresos por anuncio; utilidad completa llega con US3 y US4.

---

## Phase 5: User Story 3 - Estado logístico de Dropi (Priority: P2)

**Goal**: importar el archivo exportado de Dropi para actualizar estado, guía y fletes de cada pedido.

**Independent Test**: importar `dropi-export.csv` actualiza pedidos, lista filas sin coincidencia y reimportar da el mismo resultado (quickstart 5).

**Depende de**: T005 (columnas y estados reales de Dropi). _Implementada con columnas y estados provisionales y configurables; T005 solo ajusta `NS_DROPI_COLUMNAS`/`NS_DROPI_ESTADOS` si el export real difiere._

### Tests for User Story 3

- [X] T038 [P] [US3] Prueba en `BT/ops/DropiImportTest.java`: emparejamiento por número `#1001`; respaldo por teléfono + fecha ±2 días marcado `revision_manual`; estados mapeados y "Sin mapear" reportados; fletes reales reemplazan los por defecto; no retrocede desde `ENTREGADO`/`DEVUELTO` (fila con error); idempotencia al reimportar; resumen sin nombres ni teléfonos; 400 encabezados irreconocibles; 413 > 10 MB

### Implementation for User Story 3

- [X] T039 [P] [US3] Crear `BE/ops/shared/ImportacionEntity.java` y `ImportacionRepository.java` (`archivo_sha256`, contadores, `detalle`)
- [X] T040 [P] [US3] Implementar `BE/ops/logistica/DropiColumnProfile.java` (alias de columnas configurables `novashop.ops.dropi.columns.*`) y `BE/ops/logistica/EstadoDropiMapper.java` (tabla de equivalencias configurable `novashop.ops.dropi.estados.*`) con los valores obtenidos en T005 _(Nota: alias y estados por defecto provisionales hasta T005; se amplían sin tocar código con `NS_DROPI_COLUMNAS` y `NS_DROPI_ESTADOS`. Un estado sin equivalencia se reporta como fila con error.)_
- [X] T041 [US3] Implementar `BE/ops/logistica/DropiImportService.java` detrás del puerto `BE/ops/logistica/LogisticsStatusSource.java` (research R-006)
- [X] T042 [US3] Implementar `BE/ops/shared/ImportacionController.java`: `POST /api/admin/ops/importaciones/dropi` (multipart) y `GET /api/admin/ops/importaciones?tipo=&page=` _(Nota: el historial responde `{ content, totalElements, page }`, como el listado de pedidos.)_
- [X] T043 [US3] Construir `FE/admin/ops/ImportarPage.tsx` (pestaña Dropi): subir archivo, ver resumen con problemas por fila y el historial de importaciones

**Checkpoint**: el reporte distingue entregados, devueltos y en curso con fletes reales.

---

## Phase 6: User Story 4 - Costos de producto y gasto publicitario (Priority: P2)

**Goal**: registrar costos de proveedor y parámetros de costo, e importar el gasto diario por anuncio de Meta.

**Independent Test**: cargar costos y `meta-ads-es.csv` → el reporte muestra utilidad y ROAS; reimportar `meta-ads-en.csv` del mismo rango reemplaza el gasto; `meta-ads-usd.csv` se rechaza (quickstart 6).

### Tests for User Story 4

- [X] T044 [P] [US4] Prueba en `BT/ops/MetaImportTest.java`: encabezados en español e inglés; upsert por `(fecha, anuncio_id)` (reimportar reemplaza, no suma); actualiza nombres en `anuncio_meta`; importe en moneda distinta de COP → 400; anuncios identificados por id aunque cambie el nombre
- [X] T045 [P] [US4] Prueba de contrato en `BT/ops/CostosContractTest.java`: `PUT` costo solo afecta pedidos nuevos (los anteriores conservan su costo congelado); `POST` parámetros con `vigenteDesde` repetido → 400; `comisionRecaudoPct` fuera de 0–100 → 400; líneas con clave nueva crean `producto_costo` con costo NULL ("Costo pendiente") _(Nota: al fijar un costo también se completan las líneas que estaban "Costo pendiente"; las que ya tenían costo lo conservan.)_

### Implementation for User Story 4

- [X] T046 [P] [US4] Crear entidades y repositorios `BE/ops/costos/ProductoCostoEntity.java`, `ParametrosCostoEntity.java` y `BE/ops/ads/AnuncioMetaEntity.java`, `GastoDiarioEntity.java` con sus repositorios
- [X] T047 [US4] Implementar `BE/ops/costos/CostoService.java` (costo vigente por clave, parámetros vigentes por fecha, alta automática de `producto_costo` con costo NULL) y conectarlo a `PedidoUpsertService` (T022) para congelar costos
- [X] T048 [US4] Implementar `BE/ops/costos/CostosController.java`: `GET/PUT /api/admin/ops/costos/productos`, `GET/POST /api/admin/ops/costos/parametros`
- [X] T049 [US4] Implementar `BE/ops/ads/MetaSpendImportService.java` (alias de encabezados de research R-007, validación de moneda COP) y `POST /api/admin/ops/importaciones/meta` en `BE/ops/shared/ImportacionController.java`
- [X] T050 [P] [US4] Construir `FE/admin/ops/CostosPage.tsx`: tabla de productos con filtro "pendientes", edición inline de costo, formulario de parámetros vigentes con historial
- [X] T051 [US4] Añadir pestaña Meta a `FE/admin/ops/ImportarPage.tsx`

**Checkpoint**: reporte completo con utilidad neta, ROAS real y CPA entregado.

---

## Phase 7: User Story 5 - Revisión diaria (Priority: P3)

**Goal**: sugerencias diarias Pausar / Mantener / Escalar / Datos insuficientes según umbrales; el dueño decide.

**Independent Test**: con umbrales por defecto y fixtures, `Recalcular` marca un anuncio para pausar, otro para escalar y otro con datos insuficientes, cada uno con cifras; aceptar o descartar queda registrado (quickstart 9).

### Tests for User Story 5

- [X] T052 [P] [US5] Prueba en `BT/ops/RevisionServiceTest.java`: reglas de research R-009 (gasto < mínimo → `DATOS_INSUFICIENTES`; ROAS real < mínimo o CPA > máximo → `PAUSAR`; ROAS ≥ escalar → `ESCALAR`; resto `MANTENER`), ROAS estimado con tasa de entrega histórica separada del real, recalcular no pisa sugerencias decididas, decisión doble → 409, `PUT` umbrales con `roasEscalar ≤ roasMinimo` → 400

### Implementation for User Story 5

- [X] T053 [P] [US5] Crear `BE/ops/revision/UmbralRevisionEntity.java`, `SugerenciaEntity.java` y repositorios
- [X] T054 [US5] Implementar `BE/ops/revision/RevisionService.java` (reutiliza `ReporteService` por anuncio en la ventana configurada; texto `motivo` legible con cifras en COP) _(Nota: la ventana son los N días completos antes de hoy; el ROAS estimado suma al ingreso entregado el valor de los pedidos confirmados sin entregar por la tasa de entrega esperada, y la regla decide con ese ROAS. El real se guarda aparte. Migración `V4` añade `sugerencia.generada_en`.)_
- [X] T055 [US5] Implementar `BE/ops/revision/RevisionScheduler.java` (`@Scheduled(cron = "0 0 6 * * *", zone = "America/Bogota")`)
- [X] T056 [US5] Implementar `BE/ops/revision/RevisionController.java`: `GET /api/admin/ops/revision`, `POST …/recalcular`, `POST …/sugerencias/{id}/decision`, `GET/PUT …/umbrales`
- [X] T057 [US5] Construir `FE/admin/ops/RevisionPage.tsx`: tarjetas por sugerencia agrupadas por tipo, cifras de soporte (real vs. estimado), botones Aceptar/Descartar, editor de umbrales y aviso fijo "El panel no pausa ni modifica anuncios en Meta"

**Checkpoint**: revisión lista cada mañana; ninguna acción sale del panel (FR-023).

---

## Phase 8: User Story 6 - Pedidos de la tienda propia en el panel (Priority: P3)

**Goal**: los pedidos de la tienda propia aparecen como canal "Tienda propia" con su atribución.

**Independent Test**: abrir `/p/{slug}?utm_source=facebook&utm_campaign=123&utm_content=456`, comprar → el pedido aparece bajo canal "Tienda propia" y campaña `123` (quickstart 10).

### Tests for User Story 6

- [X] T058 [P] [US6] Ampliar `BT/order/OrderContractTest.java`: `POST /api/orders` acepta `attribution` opcional (campos ≤ 255, ignora desconocidos) y sigue respondiendo igual sin él; se crea `pedido` canal `TIENDA_PROPIA` con `externo_id = orden.id`, `numero = NS-{id}`, estado `NO_REQUIERE` y montos convertidos de centavos a pesos _(Nota: el contrato HTTP se prueba en `OrderContractTest`, la publicación del evento en `OrderServiceEventTest` y el pedido espejo en `ArranqueAplicacionTest` con el contexto completo.)_
- [X] T059 [P] [US6] Prueba Vitest `FE/lib/__tests__/attribution.test.ts`: captura `utm_*`/`fbclid` de la URL, persiste en `sessionStorage`, no sobrescribe con una URL sin parámetros

### Implementation for User Story 6

- [X] T060 [US6] Añadir `attribution` opcional al request de `BE/order/api/OrderController.java` y publicar `OrderPlacedEvent` (record con id de orden, producto, precio, cantidad y atribución) desde `BE/order/app/OrderService.java` tras guardar
- [X] T061 [US6] Implementar `BE/ops/pedido/app/TiendaPropiaListener.java` (`@TransactionalEventListener` → `PedidoUpsertService` canal `TIENDA_PROPIA`) _(Nota: corre tras confirmar la orden en una transacción nueva y registra el error sin afectar la compra. La clave de costo es `tienda:{slug}`. Despacho solo lista pedidos de Shopify: la orden de la tienda propia es preliminar hasta cerrar por WhatsApp.)_
- [X] T062 [P] [US6] Implementar `FE/lib/attribution.ts` y enviarlo desde `FE/components/BuyButton.tsx` en `POST /api/orders`; inicializar la captura en `FE/pages/LandingPage.tsx`

**Checkpoint**: el reporte filtra por canal y el total general suma ambos canales.

---

## Phase 9: Polish & Cross-Cutting Concerns

- [X] T063 [P] Tarea programada de purga de `webhook_entrega.payload` con más de 30 días en `BE/ops/shopify/WebhookPurgeScheduler.java` (research R-010) _(Nota: borra solo el cuerpo y conserva el id para seguir deduplicando; corre a las 3:30 Bogotá. Prueba: `WebhookPurgeTest`.)_
- [X] T064 [P] Revisión de logs: ningún `log.*` del módulo `ops` imprime nombre, teléfono ni dirección; documentar en `deploy/README.md` el tratamiento de datos (Ley 1581) _(Nota: los logs del módulo no imprimían datos del cliente, pero el manejador global registraba el mensaje de errores inesperados, y Postgres copia la fila en los errores de restricción. Ahora se registran clase y traza sin mensajes (`LogSeguro`, prueba `LogSeguroTest`).)_
- [X] T065 [P] Prueba de acceso en `BT/ops/OpsAccessContractTest.java`: todas las rutas `/api/admin/ops/**` devuelven 401 sin sesión _(Nota: recorre las rutas registradas en la aplicación real, así una ruta nueva queda cubierta sin tocar la prueba; también comprueba el 401 del webhook sin firma.)_
- [X] T066 Auditoría de accesibilidad de las páginas `FE/admin/ops/*` con la skill `accessibility` (foco visible, tablas con encabezados, botones con texto, contraste del tema claro) y vista móvil a 375 px _(Nota: `tests/e2e/ops-a11y.spec.ts` revisa las 6 páginas a 375 px. Corregido: la página se desbordaba a lo ancho por etiquetas `sr-only` que escapaban de las tablas desplazables, foco poco visible, tablas desplazables no alcanzables con teclado, texto secundario y botón de WhatsApp por debajo de 4,5:1.)_
- [ ] T067 Ejecutar `quickstart.md` completo y los comandos de verificación (`./mvnw test`, `npm run test`, `npx playwright test`, `npm run build`); anotar resultados _(Parcial, 13 dic 2026: comandos automáticos en verde, backend 96/96, Vitest 12/12, Playwright con API simulada 19/19 y build. Los escenarios manuales 1–6 y 8–11 tienen prueba automática equivalente; falta recorrerlos con backend y Postgres reales, y el 7 necesita una tienda de desarrollo de Shopify.)_
- [X] T068 Actualizar `AGENTS.md` (estado, nuevas variables, rutas del panel) y ejecutar `graphify update .` si existe `graphify-out/` _(Nota: no existe `graphify-out/`, así que no aplica `graphify update`.)_

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: sin dependencias. T005 depende de datos reales (pedido de prueba y export de Dropi) y solo bloquea US3.
- **Foundational (Phase 2)**: depende de T001; bloquea todas las historias.
- **US1 (Phase 3)**: tras Phase 2.
- **US2 (Phase 4)**: tras Phase 2; usa pedidos de US1 para datos reales, pero se prueba con fixtures.
- **US3 (Phase 5)**: tras Phase 2 y T005.
- **US4 (Phase 6)**: tras Phase 2; T047 modifica `PedidoUpsertService` de US1 (T022).
- **US5 (Phase 7)**: tras US2 (reutiliza `ReporteService`).
- **US6 (Phase 8)**: tras Phase 2 y T022.
- **Polish (Phase 9)**: tras las historias que se entreguen.

### User Story Dependencies

```text
Phase 2 ──► US1 ──► (T022) ──► US4 (T047), US6 (T061)
        ├─► US2 ──► US5
        └─► US3 (requiere T005)
```

### Within Each User Story

- Pruebas primero (deben fallar), luego entidades → servicios → controladores → UI → E2E.

### Parallel Opportunities

- Phase 1: T002, T003, T004 en paralelo.
- Phase 2: T007–T014 en paralelo tras T006.
- US1: T016–T020 en paralelo; T028 y T029 en paralelo con el backend una vez definido el contrato.
- US2 y US3 pueden avanzar a la vez tras Phase 2 (archivos distintos).
- Dentro de US4: T044, T045, T046, T050 en paralelo.

---

## Parallel Example: User Story 1

```text
Juntas: T016 ShopifyWebhookContractTest · T017 ConfirmacionContractTest · T018 ShopifyOrderMapperTest
Juntas: T019 HmacVerifier · T020 WebhookEntrega
Luego en serie: T021 → T022 → T023 → T024 → T025 → T026 → T027
En paralelo con el backend: T028 ConfirmarPage · T029 DespachoPage (contra mocks de opsApi.ts)
```

---

## Implementation Strategy

### MVP First (US1 + US2)

1. Phase 1 (T005 puede quedar pendiente) y Phase 2.
2. US1 → validar con un pedido de prueba real de Shopify (quickstart 1–4).
3. US2 → reporte con pedidos, confirmación e ingresos.
4. **Parar y validar**: primer despliegue útil para operar la confirmación diaria.

### Incremental Delivery

1. MVP (US1 + US2) → confirmar pedidos y ver resultados por anuncio.
2. US3 + US4 → utilidad real con entregas, costos y gasto.
3. US5 → revisión diaria de pauta.
4. US6 → tienda propia en el mismo reporte.

## Notes

- Cada tarea termina con pruebas en verde; commits por tarea o grupo lógico (Conventional Commits) en `feature/003-panel-control-dropshipping`, PR a `develop`.
- El panel nunca escribe en Shopify ni en Meta (FR-023, constitución v1.1.0).
- Total: 68 tareas.
