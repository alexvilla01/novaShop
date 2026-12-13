# Implementation Plan: Panel de Control de Dropshipping (Colombia)

**Branch**: `feature/003-panel-control-dropshipping` | **Date**: 2026-12-13 | **Spec**: [spec.md](./spec.md)

**Input**: Feature specification from `specs/003-panel-control-dropshipping/spec.md`

## Summary

Módulo de operaciones dentro del admin de novaShop que une los tres sistemas del negocio de dropshipping en Colombia: recibe los pedidos de Shopify por webhook firmado (con su atribución de anuncio desde la URL de llegada), los pone en una cola de confirmación por WhatsApp antes del despacho, actualiza su estado de entrega importando el archivo de Dropi, importa el gasto diario por anuncio de Meta Ads y calcula la rentabilidad real (entregados − costos − gasto) por producto, campaña, anuncio y canal. Una tarea diaria genera sugerencias de pausar/escalar que el dueño aprueba; el panel nunca escribe en Shopify ni en Meta. Los pedidos de la tienda propia se reflejan en el mismo modelo como canal "Tienda propia".

## Technical Context

**Language/Version**: Java 21 (backend), TypeScript 7 / React 19 (frontend)

**Primary Dependencies**: Spring Boot 4.1.2 (webmvc, data-jpa, validation, flyway), PostgreSQL driver; React Router 7, Tailwind v4. Sin dependencias nuevas obligatorias: HMAC con `javax.crypto`, CSV con parser propio mínimo (RFC 4180, `;` y `,`), cliente HTTP de Spring (`RestClient`) para la GraphQL Admin API de Shopify.

**Storage**: PostgreSQL 15+ (prod) / H2 (tests); migración `V3__panel_control.sql` portable.

**Testing**: JUnit 5 + MockMvc standalone (clases `public`), fixtures JSON/CSV; Vitest + Testing Library; Playwright (mocks) `ops.spec.ts`.

**Target Platform**: servidor Linux en Docker (`deploy/docker-compose.yml`, Caddy delante); admin en navegador de escritorio y móvil.

**Project Type**: aplicación web (monorepo `backend/` + `frontend/`).

**Performance Goals**: pedido visible en la cola < 1 min tras crearse en Shopify (SC-001); reporte de 30 días < 2 s con ~10 000 pedidos; importación de un mes < 1 min (SC-006).

**Constraints**: responder al webhook en < 1 s; sin escritura hacia Shopify/Meta (FR-023); datos personales fuera de logs (Ley 1581); presupuesto bootstrap (sin servicios pagos nuevos).

**Scale/Scope**: una tienda Shopify, una cuenta publicitaria, 1–3 usuarios admin; cientos de pedidos/día como techo de esta versión. 6 pantallas nuevas de admin, ~20 endpoints.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Regla (evaluada contra v1.0.1; ver resultado) | Estado | Nota |
|---|---|---|
| §1 Naturaleza: productos propios + dropshipping con Dropi y Shopify | ✅ | La feature implementa justamente la integración con Dropi/Shopify. |
| §2 Stack: React 19 + Vite + Tailwind; Java 21 + Spring Boot ≥ 3; PostgreSQL; JPA con consultas parametrizadas; virtual threads | ✅ | Sin cambios de stack. Agregaciones del reporte con JPQL/SQL parametrizado. |
| §2 Automatización comercial: Evolution API + IA en WhatsApp | ⚠️ Diferido | La confirmación usa enlaces `wa.me` manuales; la automatización con Evolution API queda para una feature posterior. No contradice la regla, la pospone. |
| §3 Tipos de usuario: Cliente y Administrador | ✅ | Solo Administrador (sesión existente). |
| §3 Acciones del administrador: catálogo y "revisar registros iniciales de órdenes" | ❌ **Requiere enmienda** | Confirmar pedidos, importar logística/gasto, costos y reportes de rentabilidad amplían las acciones del administrador. |
| §3 Alcance MVP: "toda la conversión se canaliza exclusivamente por el embudo de WhatsApp"; sin pasarelas de pago | ❌ **Requiere enmienda** | El canal dropshipping cierra la venta en el checkout de Shopify (contra entrega). novaShop no añade pasarela ni carrito, pero la regla "exclusivamente WhatsApp" ya no describe el negocio. |
| §4 Estructura desacoplada en capas; Records; nomenclatura | ✅ | Módulo `ops` con `api/app/domain/repo`; DTOs como records; rutas kebab-case. |
| §5 Errores amigables, HTTP semántico, Bean Validation | ✅ | Ver contrato: 400/401/404/409/413/503 con `problem+json`. |
| §6 Cero código sombra / fuente de la verdad | ✅ con condición | Todo lo planeado está en la spec. Por la regla de fuente de la verdad, **no se escribe código hasta aprobar la enmienda**. |

**Resultado del gate**: **APROBADO** (2026-12-13). Las dos filas ❌ quedan resueltas por la enmienda **v1.1.0**, aprobada por el usuario y aplicada en `.specify/memory/constitution.md`. Re-chequeo post-diseño: el diseño (Phase 1) cumple la constitución v1.1.0; queda solo el diferimiento de Evolution API (⚠️), que no es una violación.

### Enmienda aplicada: constitución v1.1.0

1. **§1 / §3 Contexto de mercado**: la operación es en Colombia; moneda COP, `es-CO`, zona horaria `America/Bogota`, teléfonos +57.
2. **§3 Canales de venta**: (a) *Tienda propia* para productos propios, con cierre por WhatsApp; (b) *Dropshipping* vendido en Shopify con Dropi, pago contra entrega en el checkout de Shopify. novaShop no implementa carrito ni pasarela propios en ningún canal.
3. **§3 Acciones del administrador**: además del catálogo y las órdenes, gestionar la confirmación de pedidos por WhatsApp, importar estados logísticos y gasto publicitario, registrar costos, consultar reportes de rentabilidad y decidir sobre sugerencias de pauta. El sistema **no** ejecuta acciones en Shopify ni en Meta.
4. **§2 Integraciones**: se permiten webhooks entrantes firmados y lecturas a APIs de terceros (Shopify, Meta) con credenciales en variables de entorno.

## Project Structure

### Documentation (this feature)

```text
specs/003-panel-control-dropshipping/
├── plan.md              # este archivo
├── research.md          # Phase 0
├── data-model.md        # Phase 1
├── quickstart.md        # Phase 1
├── contracts/api.md     # Phase 1
├── checklists/requirements.md
└── tasks.md             # Phase 2 (/speckit-tasks)
```

### Source Code (repository root)

```text
backend/src/main/java/mx/novashop/store/
├── order/
│   ├── api/OrderController.java          # acepta "attribution" opcional
│   └── app/OrderService.java             # publica OrderPlacedEvent tras guardar
├── ops/                                  # NUEVO módulo panel de control
│   ├── pedido/{api,app,domain,repo}/     # Pedido, PedidoLinea, EventoConfirmacion; cola, confirmación, WhatsApp
│   │   └── app/TiendaPropiaListener.java # OrderPlacedEvent → pedido canal TIENDA_PROPIA
│   ├── shopify/                          # ShopifyWebhookController, HmacVerifier, ShopifyOrderMapper, ShopifySyncService, WebhookEntrega
│   ├── logistica/                        # DropiImportService, DropiColumnProfile, EstadoDropiMapper
│   ├── ads/                              # MetaSpendImportService, AnuncioMeta, GastoDiario
│   ├── costos/                           # ProductoCosto, ParametrosCosto, CostoService
│   ├── reporte/                          # ReporteService (agregaciones), ReporteCsvWriter
│   ├── revision/                         # RevisionScheduler, RevisionService, Umbral, Sugerencia
│   └── shared/                           # CsvReader, TelefonoColombia, Importacion, OpsConfig
├── shared/NovaConfig.java                # propiedades NS_SHOPIFY_*, NS_CONFIRM_*, @EnableScheduling
└── admin/AdminSessionFilter.java         # sin cambios (ya cubre /api/admin/**)

backend/src/main/resources/
├── application.yml                       # bloque novashop.ops.*
└── db/migration/V3__panel_control.sql

backend/src/test/java/mx/novashop/store/ops/
├── ShopifyWebhookContractTest.java       # HMAC, idempotencia, COD vs prepago, edición reabre
├── ConfirmacionContractTest.java
├── DropiImportTest.java
├── MetaImportTest.java
├── ReporteServiceTest.java               # fórmulas R-008 contra fixture esperado
├── RevisionServiceTest.java
└── TelefonoColombiaTest.java
backend/src/test/resources/fixtures/ops/  # JSON/CSV de prueba

frontend/src/
├── admin/
│   ├── AdminLayout.tsx                   # navegación nueva
│   └── ops/
│       ├── ConfirmarPage.tsx             # cola + acciones
│       ├── DespachoPage.tsx              # listos para despacho / novedades
│       ├── RentabilidadPage.tsx          # reporte + export CSV
│       ├── RevisionPage.tsx              # sugerencias + umbrales
│       ├── ImportarPage.tsx              # Dropi / Meta + historial
│       ├── CostosPage.tsx                # costos por producto + parámetros
│       └── opsApi.ts                     # cliente tipado de /api/admin/ops
├── app/main.tsx                          # rutas lazy nuevas
├── lib/format.ts                         # formatCop
├── lib/attribution.ts                    # captura UTM/fbclid (tienda propia)
└── pages/LandingPage.tsx, components/BuyButton.tsx   # envían attribution
frontend/tests/e2e/ops.spec.ts

deploy/.env.example, deploy/README.md      # variables NS_SHOPIFY_*; registro de webhooks
```

**Structure Decision**: se mantiene el monorepo `backend/` + `frontend/`. El panel es un módulo nuevo `ops` en el backend (mismo patrón por capas que `product` y `order`) y un subdirectorio `admin/ops/` en el frontend, cargado de forma diferida para no afectar el bundle del storefront.

## Fases de entrega (alineadas a prioridades de la spec)

1. **MVP (P1)** — migración V2, webhook + sync de Shopify, cola de confirmación con WhatsApp, lista de despacho, reporte básico (pedidos, confirmación, ingresos) — ya útil sin costos ni gasto.
2. **P2** — importación Dropi y Meta, costos y parámetros → reporte completo con utilidad y ROAS real, export CSV.
3. **P3** — revisión diaria con umbrales y decisiones; reflejo de pedidos de la tienda propia con atribución.

## Riesgos y verificaciones abiertas

| Riesgo | Mitigación |
|---|---|
| Nombre de la pasarela COD de Dropify desconocido (R-004) | Lista configurable; validar con el primer pedido de prueba. |
| URL de llegada sin UTM en pedidos del checkout de Dropify (R-003) | Verificar con pedido de prueba; alternativa: atributos de nota del carrito vía script del tema. |
| Formato del export de Dropi desconocido (R-006) | Perfil de columnas configurable; pedir archivo real antes de implementar P2. |
| Dropify despacha antes de confirmar | Supuesto de la spec: el operador retiene/cancela en Dropi; consultar a Dropi si permite retención. |
| Retraso de entregas distorsiona el ROAS de anuncios recientes | ROAS estimado con tasa de entrega histórica, mostrado separado del real (R-009). |

## Complexity Tracking

| Violation | Why Needed | Simpler Alternative Rejected Because |
|-----------|------------|-------------------------------------|
| §3 Acciones del administrador ampliadas | Sin confirmación, costos y reportes el panel no cumple su objetivo (rentabilidad real contra entrega) | Mantener solo "revisar órdenes" no resuelve la pérdida por devoluciones ni la decisión de pauta |
| §3 Conversión no exclusiva por WhatsApp (canal Shopify) | El usuario decidió vender dropshipping en Shopify con Dropi | Forzar todo por WhatsApp descarta la integración Dropify y el checkout contra entrega que usa el mercado colombiano |
