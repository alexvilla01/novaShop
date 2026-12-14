# Data Model: Panel de Control de Dropshipping

**Feature**: [spec.md](./spec.md) · **Research**: [research.md](./research.md)

Migración nueva `V3__panel_control.sql` (V2 la usa el seed de demo; portable PostgreSQL 15+ / H2, como `V1`). Montos en pesos colombianos enteros (`BIGINT`, sufijo `_cop`). Fechas `TIMESTAMP WITH TIME ZONE`; los rangos del reporte se interpretan en `America/Bogota`.

## Entidades

### pedido
Venta de cualquiera de los dos canales.

| Campo | Tipo | Reglas |
|---|---|---|
| id | BIGINT PK | identidad |
| canal | VARCHAR(16) | `SHOPIFY` \| `TIENDA_PROPIA` |
| externo_id | VARCHAR(40) | id de Shopify o id de `orden`; **único con `canal`** (idempotencia FR-003) |
| numero | VARCHAR(20) | número visible (`#1001`) o `NS-{id}` |
| creado_en | TIMESTAMPTZ | fecha del pedido en el origen |
| cliente_nombre | VARCHAR(140) | |
| cliente_telefono | VARCHAR(20) NULL | normalizado `57XXXXXXXXXX`; NULL si inválido |
| telefono_original | VARCHAR(40) | tal como llegó |
| ciudad, departamento | VARCHAR(80) | |
| direccion | VARCHAR(300) | |
| total_cop | BIGINT ≥ 0 | |
| contra_entrega | BOOLEAN | R-004 |
| utm_source, utm_medium | VARCHAR(80) NULL | |
| campana_id | VARCHAR(40) NULL | de `utm_campaign` |
| conjunto_id | VARCHAR(40) NULL | de `utm_term` |
| anuncio_id | VARCHAR(40) NULL | de `utm_content` |
| fbclid | VARCHAR(255) NULL | |
| estado_confirmacion | VARCHAR(20) | ver máquina de estados |
| intentos_contacto | INT ≥ 0 | |
| proximo_reintento | TIMESTAMPTZ NULL | |
| motivo_cancelacion | VARCHAR(30) NULL | `NO_LO_PIDIO` \| `CAMBIO_OPINION` \| `DATOS_FALSOS` \| `OTRO` |
| estado_logistico | VARCHAR(20) | ver máquina de estados |
| guia | VARCHAR(60) NULL | número de guía Dropi |
| flete_cop | BIGINT NULL | real si Dropi lo informa; si no, el por defecto congelado |
| flete_devolucion_cop | BIGINT NULL | idem |
| comision_cop | BIGINT | congelada al crear |
| revision_manual | BOOLEAN | teléfono inválido o coincidencia aproximada |
| actualizado_en | TIMESTAMPTZ | |

Índices: `(canal, externo_id)` único; `(estado_confirmacion, proximo_reintento)`; `(creado_en)`; `(anuncio_id, creado_en)`; `(campana_id, creado_en)`.

### pedido_linea
| Campo | Tipo | Reglas |
|---|---|---|
| id | BIGINT PK | |
| pedido_id | FK → pedido ON DELETE CASCADE | |
| sku / shopify_variant_id | VARCHAR(60) NULL | para enlazar con costo |
| producto_costo_id | FK → producto_costo NULL | NULL = "Costo pendiente" (FR-019) |
| nombre | VARCHAR(200) | |
| cantidad | INT > 0 | |
| precio_unitario_cop | BIGINT ≥ 0 | |
| costo_unitario_cop | BIGINT NULL | congelado al crear (FR-014) |

### evento_confirmacion
Historial de FR-009.

| Campo | Tipo |
|---|---|
| id | BIGINT PK |
| pedido_id | FK → pedido |
| resultado | VARCHAR(20) (`CONFIRMADO`, `NO_CONTESTA`, `CANCELADO`, `REABIERTO`) |
| motivo | VARCHAR(30) NULL |
| nota | VARCHAR(500) NULL |
| usuario | VARCHAR(60) |
| creado_en | TIMESTAMPTZ |

### producto_costo
Costo de proveedor por producto de dropshipping (FR-013).

| Campo | Tipo | Reglas |
|---|---|---|
| id | BIGINT PK | |
| clave | VARCHAR(60) | SKU o `shopify_variant_id`; único |
| nombre | VARCHAR(200) | último nombre visto en Shopify |
| producto_id | FK → producto NULL | enlace opcional a productos propios |
| costo_cop | BIGINT ≥ 0 NULL | NULL = pendiente |
| actualizado_en | TIMESTAMPTZ | los pedidos antiguos conservan su costo congelado |

Se crea automáticamente (con costo NULL) la primera vez que llega una línea con una clave desconocida.

### parametros_costo
Fila vigente por fecha (FR-013): `id`, `vigente_desde` (DATE, único), `comision_recaudo_pct` (NUMERIC(5,2)), `comision_minima_cop` (BIGINT), `flete_defecto_cop` (BIGINT), `flete_devolucion_defecto_cop` (BIGINT). Se usa la fila con mayor `vigente_desde ≤ fecha del pedido`.

### anuncio_meta
`anuncio_id` (VARCHAR(40) PK), `nombre`, `conjunto_id`, `campana_id`, `campana_nombre`, `actualizado_en`. Se actualiza con cada importación de gasto (FR-016).

### gasto_diario
`id`, `fecha` (DATE), `anuncio_id` (FK → anuncio_meta), `gasto_cop` (BIGINT ≥ 0), `impresiones` (BIGINT NULL), `clics` (BIGINT NULL), `importacion_id` (FK). **Único `(fecha, anuncio_id)`**: reimportar reemplaza (FR-015).

### importacion
`id`, `tipo` (`DROPI` \| `META`), `archivo_nombre`, `archivo_sha256`, `usuario`, `creado_en`, `filas_total`, `filas_ok`, `filas_sin_coincidencia`, `filas_error`, `detalle` (TEXT: lista de filas con problema, sin datos personales completos: solo número de pedido/guía y motivo).

### webhook_entrega
`webhook_id` (VARCHAR(80) PK), `topic`, `recibido_en`, `payload` (TEXT, purgado a los 30 días, R-010). Dedupe de reintentos de Shopify.

### umbral_revision
Fila única editable (FR-021): `roas_minimo` (NUMERIC(6,2), def. 1.5), `roas_escalar` (def. 3.0), `cpa_maximo_cop` (BIGINT NULL), `gasto_minimo_cop` (def. 50 000), `ventana_dias` (def. 3), `tasa_entrega_esperada` (NUMERIC(5,2), porcentaje 0–100; NULL = usar histórico 30 días), `actualizado_por`, `actualizado_en`.

### sugerencia
`id`, `fecha` (DATE), `anuncio_id`, `tipo` (`PAUSAR` \| `MANTENER` \| `ESCALAR` \| `DATOS_INSUFICIENTES`), `gasto_cop`, `pedidos`, `confirmados`, `entregados`, `devueltos`, `en_curso`, `ingreso_entregado_cop`, `roas_real`, `roas_estimado`, `cpa_entregado_cop`, `motivo` (texto legible), `decision` (`PENDIENTE` \| `ACEPTADA` \| `DESCARTADA`), `decidido_por`, `decidido_en`, `generada_en` (V4). Único `(fecha, anuncio_id)`; recalcular el mismo día reemplaza solo si `decision = PENDIENTE`.

## Máquinas de estado

### Confirmación (`pedido.estado_confirmacion`)

```text
                ┌──────────── no contesta (intentos < máx) ───────────┐
                ▼                                                     │
PENDIENTE ──► CONFIRMADO                                             │
   │  │                                                               │
   │  └──► NO_CONTESTA ── al vencer proximo_reintento vuelve a la cola ┘
   │           └── intentos = máx ──► SIN_CONFIRMAR
   └──► CANCELADO (motivo obligatorio)

NO_REQUIERE  ← pedidos de pago anticipado (no entran a la cola)
CONFIRMADO / NO_CONTESTA ──(Shopify cambia cantidad, líneas o dirección)──► PENDIENTE (evento REABIERTO)
```

- Máx. intentos y espera entre reintentos: configurables (`NS_CONFIRM_MAX_INTENTOS`, def. 3; `NS_CONFIRM_REINTENTO_HORAS`, def. 4).
- "Listo para despacho" (FR-010) = `CONFIRMADO` o `NO_REQUIERE`, con `estado_logistico = SIN_DESPACHAR`.
- Un pedido cancelado en Shopify pasa a `CANCELADO` con motivo `OTRO` y nota "Cancelado en Shopify".

### Logística (`pedido.estado_logistico`)

```text
SIN_DESPACHAR ─► DESPACHADO ─► EN_TRANSITO ─► ENTREGADO
                     │              │
                     └──────► NOVEDAD ◄┘ ─► EN_TRANSITO | DEVUELTO | ENTREGADO
                                         EN_TRANSITO ─► DEVUELTO
```

- La importación de Dropi fija el estado final informado (no valida transiciones intermedias, porque Dropi puede saltarse estados); solo rechaza retroceder desde `ENTREGADO`/`DEVUELTO` y lo reporta como fila con error.
- Clasificación para el reporte: **Entregado**, **Devuelto**, **En curso** (`DESPACHADO`, `EN_TRANSITO`, `NOVEDAD`), **No despachado**.

## Relaciones

```text
pedido 1─* pedido_linea *─0..1 producto_costo 0..1─ producto (tienda propia)
pedido 1─* evento_confirmacion
pedido *─0..1 anuncio_meta (por anuncio_id, sin FK: el pedido puede llegar antes que el gasto)
anuncio_meta 1─* gasto_diario *─1 importacion
anuncio_meta 1─* sugerencia
orden (V1, tienda propia) 1─1 pedido (canal TIENDA_PROPIA, externo_id = orden.id)
```

## Cambios a tablas existentes

- `orden`: sin cambios de columnas. La atribución de la tienda propia se guarda en su `pedido` espejo.
