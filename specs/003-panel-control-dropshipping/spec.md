# Feature Specification: Panel de Control de Dropshipping (Colombia)

**Feature Branch**: `feature/003-panel-control-dropshipping`

**Created**: 2026-12-13

**Status**: Draft

**Input**: User description: "Panel de control de dropshipping para Colombia (prioridad). novaShop pasa a operar en Colombia (COP, es-CO). El dropshipping se vende en Shopify con Dropi Colombia (app Dropify) y pago contra entrega; la tienda propia de novaShop queda solo para productos propios. El panel debe: recibir pedidos de Shopify con su atribución de anuncio; cola de confirmación por WhatsApp antes del despacho; seguir el estado logístico en Dropi; registrar costos; importar el gasto publicitario de Meta Ads; reporte de rentabilidad real por producto, campaña y anuncio; revisión diaria con sugerencias de pausar/escalar que el operador aprueba. Los pedidos de la tienda propia también aparecen en el reporte. Fuera de alcance: crear productos en Shopify o campañas en Meta desde el panel, pasarela de pagos."

## Contexto

novaShop opera en Colombia con dos canales de venta:

- **Dropshipping**: tienda Shopify conectada a Dropi Colombia. El cliente pide con pago contra entrega; Dropi despacha y recauda.
- **Tienda propia**: el storefront de novaShop para productos propios, con cierre por WhatsApp.

Con pago contra entrega, un pedido no es una venta: parte de los pedidos no se confirma y parte se devuelve, y los fletes de ida y vuelta los asume la tienda. Hoy el gasto publicitario está en Meta, los pedidos en Shopify y el resultado de la entrega en Dropi, y ninguna herramienta los cruza. El panel existe para responder cada día: **qué anuncio y qué producto dejan utilidad real después de entregas, devoluciones y costos**, y para reducir devoluciones confirmando cada pedido antes de despacharlo.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Confirmar pedidos contra entrega por WhatsApp antes del despacho (Priority: P1)

El operador abre el panel y ve la cola de pedidos de Shopify pendientes de confirmar, del más antiguo al más reciente. Para cada pedido abre WhatsApp con un mensaje prellenado (nombre del cliente, producto, cantidad, total en COP y dirección de entrega), habla con el cliente y marca el resultado: **Confirmado**, **No contesta** o **Cancelado**. Solo los confirmados quedan listos para despacho en Dropi.

**Why this priority**: es la acción diaria que más dinero ahorra (cada devolución cuesta dos fletes) y da valor desde el primer día, aunque todavía no existan reportes.

**Independent Test**: con pedidos de Shopify recibidos en el panel, el operador puede vaciar la cola marcando cada pedido, y la lista "listos para despacho" contiene solo los confirmados.

**Acceptance Scenarios**:

1. **Given** Shopify registra un pedido nuevo con pago contra entrega, **When** el panel lo recibe, **Then** aparece en la cola como "Pendiente de confirmar" con datos del cliente, productos, total en COP, ciudad y la campaña/anuncio de origen si existe.
2. **Given** un pedido pendiente, **When** el operador pulsa "Abrir WhatsApp", **Then** se abre una conversación con el teléfono del cliente y un mensaje prellenado con nombre, producto, cantidad, total en COP y dirección.
3. **Given** un pedido pendiente, **When** el operador lo marca "Confirmado", **Then** sale de la cola, pasa a "Listo para despacho" y queda registrado quién lo confirmó y cuándo.
4. **Given** un pedido marcado "No contesta", **When** pasa el tiempo de reintento configurado, **Then** vuelve a la cola con el número de intentos visible; al llegar al máximo de intentos queda como "Sin confirmar" y no se despacha.
5. **Given** un pedido marcado "Cancelado", **Then** no aparece en "Listo para despacho" y el operador debe elegir un motivo (no lo pidió, cambió de opinión, datos falsos, otro).
6. **Given** el mismo pedido llega dos veces o se actualiza en Shopify, **Then** el panel no lo duplica y conserva el estado de confirmación ya registrado.

---

### User Story 2 - Ver la rentabilidad real por producto, campaña y anuncio (Priority: P1)

El dueño elige un rango de fechas y ve, por producto, por campaña y por anuncio: pedidos, tasa de confirmación, tasa de entrega, devoluciones, ingresos de pedidos entregados, costos (producto, flete, flete de devolución, comisiones), gasto publicitario, utilidad neta, ROAS real y costo por pedido entregado. Los pedidos de la tienda propia aparecen como canal "Tienda propia".

**Why this priority**: es la razón de ser del panel; sin esta vista las decisiones de pauta se toman con datos de Meta, que cuenta pedidos y no entregas.

**Independent Test**: con pedidos, estados de entrega, costos y gasto cargados para un periodo, el reporte muestra los totales correctos y coincide con un cálculo manual en hoja de cálculo.

**Acceptance Scenarios**:

1. **Given** pedidos con atribución y gasto publicitario del mismo periodo, **When** el dueño consulta el reporte por anuncio, **Then** cada anuncio muestra gasto, pedidos, entregados, devueltos, ingresos entregados, costos, utilidad neta, ROAS real (ingresos entregados ÷ gasto) y CPA por pedido entregado (gasto ÷ entregados).
2. **Given** pedidos sin datos de anuncio, **Then** se agrupan como "Sin atribución" y se incluyen en los totales.
3. **Given** pedidos todavía en tránsito, **Then** el reporte los muestra aparte como "En curso" y no los cuenta como entregados ni como devueltos.
4. **Given** un anuncio con gasto pero sin pedidos, **Then** aparece en el reporte con utilidad negativa igual a su gasto.
5. **Given** el dueño cambia el rango de fechas o agrupa por producto o campaña, **Then** los totales se recalculan y el total general coincide en todas las agrupaciones.
6. **Given** el reporte en pantalla, **When** el dueño lo exporta, **Then** descarga un CSV con las mismas filas y columnas.

---

### User Story 3 - Mantener al día el estado logístico de Dropi (Priority: P2)

El operador actualiza en el panel el estado de cada pedido despachado: despachado, en tránsito, novedad, entregado o devuelto, junto con el flete cobrado. Si Dropi ofrece una conexión automática se usa; si no, el operador importa el archivo de pedidos que exporta Dropi.

**Why this priority**: el reporte de rentabilidad depende de saber qué se entregó; se puede empezar con importación manual.

**Independent Test**: importar un archivo de Dropi con estados y fletes actualiza los pedidos correspondientes y el reporte cambia en consecuencia.

**Acceptance Scenarios**:

1. **Given** un archivo exportado de Dropi, **When** el operador lo importa, **Then** el panel empareja cada fila con su pedido, actualiza estado y fletes, y muestra un resumen: actualizados, sin coincidencia y con error.
2. **Given** filas que no coinciden con ningún pedido, **Then** se listan para revisión y no se descartan en silencio.
3. **Given** un pedido en "Novedad", **Then** aparece destacado en el panel para que el operador gestione la novedad con el cliente.
4. **Given** el mismo archivo se importa dos veces, **Then** el resultado es el mismo que importarlo una vez.

---

### User Story 4 - Registrar costos de producto y cargar el gasto publicitario (Priority: P2)

El dueño registra para cada producto de dropshipping su costo de proveedor en Dropi y los parámetros de costo (comisión de recaudo, fletes por defecto) y carga el gasto diario por campaña y anuncio desde Meta Ads, por conexión automática o importando el informe exportado.

**Why this priority**: sin costos y gasto la utilidad no se puede calcular, pero puede empezar con datos aproximados y cargas manuales.

**Independent Test**: tras cargar costos y un informe de gasto, el reporte muestra utilidad y ROAS para el periodo cargado.

**Acceptance Scenarios**:

1. **Given** un producto de Shopify sin costo registrado, **Then** el panel lo señala como "Costo pendiente" y el reporte advierte que su utilidad es incompleta.
2. **Given** un informe de Meta Ads por día, campaña y anuncio, **When** el dueño lo importa, **Then** el gasto queda asociado a cada anuncio por fecha, y reimportar el mismo periodo reemplaza los valores en lugar de sumarlos.
3. **Given** cambia el costo de un producto, **Then** el cambio aplica a pedidos nuevos y los pedidos anteriores conservan el costo vigente cuando se hicieron.

---

### User Story 5 - Revisión diaria con sugerencias de pausar o escalar (Priority: P3)

Cada mañana el dueño abre la revisión diaria y ve qué anuncios conviene pausar, mantener o escalar según umbrales que él configura (por ejemplo, ROAS real mínimo, CPA máximo por pedido entregado, gasto mínimo antes de juzgar). Cada sugerencia explica el motivo con sus cifras. El dueño marca cada sugerencia como aceptada o descartada; la acción en Meta la ejecuta él (o Claude con su aprobación), nunca el panel.

**Why this priority**: automatiza el criterio del video, pero solo tiene sentido cuando los datos de las historias 1 a 4 son confiables.

**Independent Test**: con umbrales configurados y datos de un periodo, la revisión lista exactamente los anuncios que incumplen o superan los umbrales con su justificación.

**Acceptance Scenarios**:

1. **Given** un anuncio con gasto mayor al mínimo y ROAS real menor al umbral, **Then** aparece como "Sugerido pausar" con gasto, entregados y ROAS real.
2. **Given** un anuncio con ROAS real mayor al umbral de escalado durante los días configurados, **Then** aparece como "Sugerido escalar".
3. **Given** un anuncio con gasto menor al mínimo para juzgar, **Then** aparece como "Datos insuficientes" y no se sugiere nada.
4. **Given** el dueño acepta o descarta una sugerencia, **Then** queda registrado con fecha y usuario, y el panel no cambia nada en Meta.

---

### User Story 6 - Pedidos de la tienda propia en el mismo panel (Priority: P3)

Los pedidos que entran por la tienda propia de novaShop (WhatsApp) aparecen en el panel bajo el canal "Tienda propia", con su atribución si el visitante llegó desde un anuncio, y entran en el reporte de rentabilidad con sus propios costos.

**Why this priority**: unifica la vista del negocio; la tienda propia ya registra pedidos y su volumen inicial es menor.

**Independent Test**: un pedido creado en la tienda propia desde un enlace con parámetros de campaña aparece en el reporte bajo "Tienda propia" y bajo su campaña.

**Acceptance Scenarios**:

1. **Given** un visitante llega a una landing de la tienda propia con parámetros de campaña y pulsa Comprar, **Then** el pedido guarda esa atribución.
2. **Given** pedidos de ambos canales, **When** el dueño filtra por canal, **Then** el reporte muestra solo los del canal elegido y el total general es la suma de ambos.

---

### Edge Cases

- Un pedido de Shopify con varios productos: el ingreso y los costos se reparten por línea de producto para el reporte por producto; el pedido cuenta una sola vez en conteos por anuncio.
- Un pedido que el cliente edita en Shopify después de confirmado (cantidad o dirección): el panel muestra el cambio y lo devuelve a "Pendiente de confirmar".
- Pedidos con pago anticipado (no contra entrega): no pasan por la cola de confirmación y van directo a "Listo para despacho".
- Teléfono inválido o sin indicativo: el panel normaliza al formato colombiano (+57) y, si no puede, marca el pedido para revisión manual.
- Un anuncio que cambia de nombre en Meta: se identifica por su id, no por su nombre.
- Gasto publicitario en otra moneda: se rechaza la importación y se pide el informe en COP.
- Un pedido devuelto después de que el periodo ya se reportó: el reporte del periodo cambia; la utilidad no se "congela".
- Mensajes recibidos de Shopify que no se pueden verificar como auténticos: se rechazan y se registran.
- El panel no recibe pedidos durante una caída: al volver, el operador puede sincronizar los pedidos del intervalo perdido.

## Requirements *(mandatory)*

### Functional Requirements

**Recepción de pedidos y atribución**

- **FR-001**: El sistema MUST recibir automáticamente los pedidos nuevos y actualizados de la tienda Shopify y verificar que el mensaje proviene realmente de Shopify antes de aceptarlo.
- **FR-002**: El sistema MUST guardar por pedido: número de Shopify, fecha, cliente (nombre, teléfono, ciudad, dirección), líneas de producto con cantidad y precio, total en COP, método de pago y atribución (fuente, campaña, anuncio y el identificador de clic de Meta cuando existan).
- **FR-003**: El sistema MUST tratar los pedidos de forma idempotente: un mismo pedido recibido varias veces no se duplica.
- **FR-004**: El sistema MUST permitir sincronizar manualmente los pedidos de Shopify de un rango de fechas para recuperar pedidos no recibidos.
- **FR-005**: La tienda propia MUST capturar los parámetros de campaña de la URL de llegada y guardarlos con el pedido.

**Confirmación**

- **FR-006**: El sistema MUST poner cada pedido contra entrega nuevo en estado "Pendiente de confirmar" y mostrarlo en una cola ordenada por antigüedad.
- **FR-007**: El sistema MUST generar un enlace de WhatsApp con mensaje prellenado (nombre, producto, cantidad, total en COP formateado es-CO, dirección) hacia el teléfono del cliente normalizado a +57.
- **FR-008**: El operador MUST poder marcar cada pedido como Confirmado, No contesta (con contador de intentos y reintento configurable) o Cancelado (con motivo obligatorio).
- **FR-009**: El sistema MUST registrar quién cambió el estado de confirmación y cuándo, y mantener el historial.
- **FR-010**: El sistema MUST mostrar la lista "Listo para despacho" solo con pedidos confirmados o pagados por adelantado.

**Logística y costos**

- **FR-011**: El sistema MUST permitir actualizar el estado logístico (despachado, en tránsito, novedad, entregado, devuelto) y los fletes de cada pedido mediante importación del archivo exportado de Dropi, con resumen de filas actualizadas, sin coincidencia y con error.
- **FR-012**: La importación de Dropi MUST ser idempotente y no descartar filas sin coincidencia en silencio.
- **FR-013**: El sistema MUST permitir registrar por producto el costo de proveedor y, de forma global, la comisión de recaudo y los fletes por defecto (ida y devolución), usados cuando Dropi no informa el valor real.
- **FR-014**: El sistema MUST guardar en cada pedido los costos vigentes al momento del pedido.

**Gasto publicitario**

- **FR-015**: El sistema MUST permitir cargar el gasto diario por campaña y anuncio de Meta Ads importando el informe exportado; reimportar un periodo reemplaza sus valores.
- **FR-016**: El sistema MUST identificar campañas y anuncios por su id y conservar el último nombre conocido para mostrarlo.

**Reportes y revisión**

- **FR-017**: El sistema MUST mostrar, para un rango de fechas y agrupado por producto, campaña, anuncio o canal: pedidos, tasa de confirmación, tasa de entrega, devoluciones, en curso, ingresos entregados, costos, gasto, utilidad neta, ROAS real y CPA por pedido entregado.
- **FR-018**: Las cifras monetarias MUST mostrarse en COP con formato es-CO, sin decimales.
- **FR-019**: El sistema MUST advertir cuando el reporte incluye productos sin costo registrado o días sin gasto cargado.
- **FR-020**: El sistema MUST exportar cualquier vista del reporte a CSV.
- **FR-021**: El dueño MUST poder configurar los umbrales de la revisión diaria (ROAS real mínimo, umbral de escalado, CPA máximo, gasto mínimo para juzgar, días de ventana).
- **FR-022**: El sistema MUST generar la revisión diaria con sugerencias Pausar / Mantener / Escalar / Datos insuficientes, cada una con sus cifras, y registrar la decisión del dueño (aceptada o descartada).
- **FR-023**: El sistema MUST NOT pausar, crear ni modificar campañas, anuncios ni productos en Meta o Shopify.

**Acceso**

- **FR-024**: Todas las vistas y acciones del panel MUST requerir la sesión de administrador existente; los datos de clientes no se exponen en rutas públicas.

### Key Entities

- **Pedido**: venta de cualquiera de los dos canales (Shopify-dropshipping o tienda propia). Número externo, canal, fecha, cliente, líneas, total COP, método de pago, atribución, estado de confirmación, estado logístico, costos congelados.
- **Línea de pedido**: producto, cantidad, precio unitario y costo unitario al momento del pedido.
- **Cliente del pedido**: nombre, teléfono normalizado, ciudad y dirección; pertenece al pedido (no se construye un CRM).
- **Evento de confirmación**: cambio de estado de confirmación con usuario, fecha, resultado, intento y motivo.
- **Producto de dropshipping**: producto de Shopify con su costo de proveedor Dropi.
- **Parámetros de costo**: comisión de recaudo y fletes por defecto, con fecha de vigencia.
- **Campaña / Anuncio**: id de Meta, nombre más reciente, campaña a la que pertenece el anuncio.
- **Gasto diario**: fecha, anuncio, gasto en COP, impresiones y clics si vienen en el informe.
- **Importación**: archivo cargado (Dropi o Meta), fecha, usuario y resumen de resultados.
- **Umbrales de revisión** y **Sugerencia**: anuncio, fecha, recomendación, cifras de soporte, decisión del dueño.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: Un pedido nuevo de Shopify aparece en la cola de confirmación en menos de 1 minuto.
- **SC-002**: El operador confirma o descarta un pedido en menos de 30 segundos de trabajo en el panel (sin contar la conversación).
- **SC-003**: El 100 % de los pedidos despachados pasa antes por confirmación o es de pago anticipado.
- **SC-004**: Tras 30 días de uso, la tasa de devolución de pedidos contra entrega baja frente al mes anterior al panel.
- **SC-005**: El dueño obtiene la utilidad neta y el ROAS real por anuncio de los últimos 7 días en menos de 1 minuto, y la cifra coincide con un cálculo manual con diferencia menor al 1 %.
- **SC-006**: Importar un archivo de Dropi o Meta de un mes completo tarda menos de 1 minuto y no deja filas descartadas sin explicación.
- **SC-007**: La revisión diaria está lista antes de que el dueño empiece el día y el 100 % de sus sugerencias muestra las cifras que la justifican.

## Assumptions

- Hay una sola tienda Shopify y una sola cuenta publicitaria de Meta; varias tiendas o cuentas quedan fuera de esta versión.
- Dropi no tiene API pública documentada; la primera versión usa la importación del archivo que Dropi permite exportar. Si Dropi ofrece una conexión oficial (por ejemplo su servidor MCP), se añade después sin cambiar el comportamiento del panel.
- El gasto de Meta se carga primero con el informe exportado; la conexión automática es una mejora posterior.
- Dropify sigue creando los pedidos en Dropi. El panel decide qué está listo para despacho, pero en esta versión no bloquea técnicamente a Dropify: el operador retiene o cancela en Dropi los pedidos no confirmados. Se verificará si Dropi permite retener pedidos hasta confirmarlos.
- El operador envía los mensajes por WhatsApp desde su teléfono o WhatsApp Web; el envío automático (Evolution API con IA, según la constitución) es una mejora posterior.
- Toda la operación es en COP y zona horaria America/Bogota.
- Usa la sesión de administrador actual (un solo rol); roles separados de operador y dueño quedan fuera de esta versión.
- Los datos personales de clientes se guardan solo para gestionar el pedido, conforme a la Ley 1581 de 2012 de protección de datos en Colombia; la política de tratamiento de datos de la tienda debe cubrirlo.
- La migración de la tienda propia de México a Colombia (moneda, textos, teléfono +57) es una feature aparte (004); este panel asume COP desde el inicio.
