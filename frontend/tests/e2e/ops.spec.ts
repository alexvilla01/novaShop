import { expect, test, type Page } from "@playwright/test";

/** Panel de control (feature 003): confirmación, despacho y rentabilidad con la API simulada. */

const json = (body: unknown) => ({ status: 200, contentType: "application/json", body: JSON.stringify(body) });

const pedido = (over: Record<string, unknown> = {}) => ({
  id: 1,
  numero: "#1001",
  canal: "SHOPIFY",
  creadoEn: "2026-12-10T15:00:00Z",
  clienteNombre: "Laura Gómez",
  telefonoValido: true,
  ciudad: "Medellín",
  totalCop: 159800,
  contraEntrega: true,
  lineas: [{ nombre: "Masajeador cervical portátil - Negro", cantidad: 1, precioUnitarioCop: 89900 }],
  campanaId: "C1",
  anuncioId: "A1",
  campanaNombre: null,
  anuncioNombre: null,
  estadoConfirmacion: "PENDIENTE",
  intentosContacto: 0,
  proximoReintento: null,
  estadoLogistico: "SIN_DESPACHAR",
  revisionManual: false,
  ...over,
});

const detalle = (resumen: Record<string, unknown>) => ({
  resumen,
  direccion: "Calle 45 # 12-34",
  departamento: "Antioquia",
  telefono: "573001234567",
  telefonoOriginal: "300 123 4567",
  guia: null,
  fleteCop: null,
  fleteDevolucionCop: null,
  comisionCop: 0,
  motivoCancelacion: null,
  eventos: [],
});

async function sesion(page: Page) {
  await page.route("**/api/admin/session", (route) => route.fulfill(json({ username: "laura" })));
}

const fila = (clave: string, nombre: string, utilidad: number, gasto = 0) => ({
  clave,
  nombre,
  pedidos: 2,
  confirmados: 2,
  tasaConfirmacion: 1,
  entregados: 1,
  devueltos: 1,
  enCurso: 0,
  noDespachados: 0,
  tasaEntrega: 0.5,
  ingresoEntregadoCop: 89900,
  costoCop: 67000,
  gastoCop: gasto,
  utilidadNetaCop: utilidad,
  roasReal: gasto ? 0.6 : null,
  cpaEntregadoCop: gasto || null,
});

const total = fila("total", "Total", -87300, 220000);

test.describe("Panel de control - confirmación", () => {
  test("confirmar un pedido lo saca de la cola y cancelar exige motivo", async ({ page }) => {
    await sesion(page);
    let cola = [pedido(), pedido({ id: 2, numero: "#1002", clienteNombre: "Pedro Ruiz", telefonoValido: false, revisionManual: true })];
    const confirmaciones: unknown[] = [];

    await page.route("**/api/admin/ops/pedidos/cola", (route) => route.fulfill(json(cola)));
    await page.route("**/api/admin/ops/pedidos/*/confirmacion", async (route) => {
      const body = route.request().postDataJSON() as { resultado: string };
      confirmaciones.push(body);
      const id = Number(route.request().url().match(/pedidos\/(\d+)\//)?.[1]);
      const actual = cola.find((p) => p.id === id)!;
      cola = cola.filter((p) => p.id !== id);
      await route.fulfill(json(detalle({ ...actual, estadoConfirmacion: body.resultado })));
    });

    await page.goto("/admin/confirmar");
    await expect(page.getByRole("heading", { name: "Confirmar pedidos (2)" })).toBeVisible();
    await expect(page.getByText("$ 159.800").first()).toBeVisible();

    const pedro = page.getByRole("article", { name: /#1002/ });
    await expect(pedro.getByText(/no es un celular colombiano válido/)).toBeVisible();
    await expect(pedro.getByRole("button", { name: "Abrir WhatsApp" })).toBeDisabled();

    const laura = page.getByRole("article", { name: /#1001/ });
    await laura.getByRole("button", { name: "Confirmado" }).click();
    await expect(page.getByText("Pedido #1001 confirmado: ya aparece en Despacho.")).toBeVisible();
    await expect(page.getByRole("heading", { name: "Confirmar pedidos (1)" })).toBeVisible();

    await pedro.getByRole("button", { name: "Cancelar pedido" }).click();
    await pedro.getByRole("button", { name: "Confirmar cancelación" }).click();
    await expect(pedro.getByRole("alert")).toHaveText("Elige el motivo para cancelar el pedido.");
    await pedro.getByLabel("Motivo de cancelación").selectOption("DATOS_FALSOS");
    await pedro.getByRole("button", { name: "Confirmar cancelación" }).click();
    await expect(page.getByText("No hay pedidos por confirmar.")).toBeVisible();

    expect(confirmaciones).toEqual([
      { resultado: "CONFIRMADO" },
      { resultado: "CANCELADO", motivo: "DATOS_FALSOS" },
    ]);
  });

  test("despacho lista los confirmados y registra la guía", async ({ page }) => {
    await sesion(page);
    const listo = pedido({ estadoConfirmacion: "CONFIRMADO" });
    let cuerpo: unknown = null;
    await page.route((url) => url.pathname === "/api/admin/ops/pedidos", (route) => {
      const url = new URL(route.request().url());
      const content = url.searchParams.get("estadoConfirmacion") === "LISTO_DESPACHO" ? [listo] : [];
      return route.fulfill(json({ content, totalElements: content.length, page: 0 }));
    });
    await page.route("**/api/admin/ops/pedidos/1/logistica", async (route) => {
      cuerpo = route.request().postDataJSON();
      await route.fulfill(json(detalle({ ...listo, estadoLogistico: "DESPACHADO" })));
    });

    await page.goto("/admin/despacho");
    await expect(page.getByRole("heading", { name: "Listos para despacho (1)" })).toBeVisible();
    await page.getByLabel("Guía de #1001").fill("GUIA-123");
    await page.getByRole("button", { name: "Guardar" }).click();
    await expect(page.getByText("Pedido #1001: despachado.")).toBeVisible();
    expect(cuerpo).toEqual({ estadoLogistico: "DESPACHADO", guia: "GUIA-123" });
  });
});

test.describe("Panel de control - rentabilidad", () => {
  test("cambiar la agrupación mantiene el total y la exportación usa los filtros", async ({ page }) => {
    await sesion(page);
    const pedidas: string[] = [];
    await page.route((url) => url.pathname === "/api/admin/ops/reporte", (route) => {
      const agrupar = new URL(route.request().url()).searchParams.get("agrupar")!;
      pedidas.push(agrupar);
      const filas =
        agrupar === "producto"
          ? [fila("MASAJ", "Masajeador", -78452, 150000), fila("sin-pedidos", "Anuncios sin pedidos en el rango", -30000, 30000)]
          : [fila("A1", "Video masajeador", -127100, 150000), fila("sin-atribucion", "Sin atribución", 109800)];
      return route.fulfill(
        json({ desde: "2026-12-04", hasta: "2026-12-10", agrupar, filas, total, advertencias: ["Sin gasto cargado para 2026-12-06"] }),
      );
    });
    await page.goto("/admin/rentabilidad");
    const tabla = page.getByRole("table");
    await expect(tabla.getByRole("rowheader", { name: "Video masajeador" })).toBeVisible();
    await expect(page.getByText("⚠ Sin gasto cargado para 2026-12-06")).toBeVisible();
    const filaTotal = tabla.getByRole("row", { name: /Total/ });
    await expect(filaTotal).toContainText("-$ 87.300");
    await expect(filaTotal.getByText("Pérdida:")).toHaveCount(1);

    await page.getByLabel("Agrupar por").selectOption("producto");
    await expect(tabla.getByRole("rowheader", { name: "Masajeador" })).toBeVisible();
    await expect(filaTotal).toContainText("-$ 87.300");
    expect(pedidas).toContain("producto");

    // La exportación usa los mismos filtros que la tabla (el contenido del CSV lo cubre ReporteContractTest).
    const href = await page.getByRole("link", { name: "Exportar CSV" }).getAttribute("href");
    const csv = new URL(href!, page.url());
    expect(csv.pathname).toBe("/api/admin/ops/reporte.csv");
    expect(csv.searchParams.get("agrupar")).toBe("producto");
    expect(csv.searchParams.get("desde")).toMatch(/^\d{4}-\d{2}-\d{2}$/);
    expect(csv.searchParams.has("canal")).toBe(false);
    await page.getByRole("combobox", { name: /^Canal/ }).selectOption("SHOPIFY");
    await expect(page.getByRole("link", { name: "Exportar CSV" })).toHaveAttribute("href", /canal=SHOPIFY/);
  });
});

test.describe("Panel de control - importar, costos y revisión", () => {
  test("importar el archivo de Dropi muestra el resumen con filas para revisar y el historial", async ({ page }) => {
    await sesion(page);
    const historial: unknown[] = [];
    let subido = "";
    await page.route(
      (url) => url.pathname === "/api/admin/ops/importaciones",
      (route) => route.fulfill(json({ content: historial, totalElements: historial.length, page: 0 })),
    );
    await page.route(
      (url) => url.pathname === "/api/admin/ops/importaciones/dropi",
      async (route) => {
        subido = route.request().postData() ?? "";
        historial.push({
          id: 7,
          tipo: "DROPI",
          archivoNombre: "dropi.csv",
          usuario: "laura",
          creadoEn: "2026-12-10T15:00:00Z",
          filasTotal: 3,
          filasOk: 2,
          filasSinCoincidencia: 1,
          filasError: 0,
        });
        await route.fulfill(
          json({
            id: 7,
            tipo: "DROPI",
            filasTotal: 3,
            filasOk: 2,
            filasSinCoincidencia: 1,
            filasError: 0,
            problemas: [{ fila: 3, referencia: "9999", motivo: "Sin pedido que coincida en el panel" }],
          }),
        );
      },
    );

    await page.goto("/admin/importar");
    await expect(page.getByRole("heading", { name: "Importar" })).toBeVisible();
    await expect(page.getByText("Aún no hay importaciones de este tipo.")).toBeVisible();
    await expect(page.getByRole("button", { name: "Importar", exact: true })).toBeDisabled();

    await page.getByLabel("Archivo CSV").setInputFiles({
      name: "dropi.csv",
      mimeType: "text/csv",
      buffer: Buffer.from("Número de pedido tienda;Estado\n1001;Entregado\n"),
    });
    await page.getByRole("button", { name: "Importar", exact: true }).click();

    await expect(page.getByText("Importación lista: 2 de 3 filas aplicadas, 1 sin pedido que coincida.")).toBeVisible();
    await expect(page.getByRole("cell", { name: "9999" })).toBeVisible();
    await expect(page.getByRole("cell", { name: "dropi.csv" })).toBeVisible();
    expect(subido).toContain('name="file"; filename="dropi.csv"');
  });

  test("el informe de Meta en otra moneda muestra el error del servidor", async ({ page }) => {
    await sesion(page);
    await page.route(
      (url) => url.pathname === "/api/admin/ops/importaciones",
      (route) => route.fulfill(json({ content: [], totalElements: 0, page: 0 })),
    );
    await page.route(
      (url) => url.pathname === "/api/admin/ops/importaciones/meta",
      (route) =>
        route.fulfill({
          status: 400,
          contentType: "application/problem+json",
          body: JSON.stringify({ detail: "El importe del informe está en USD. Solo se aceptan importes en pesos colombianos (COP)." }),
        }),
    );

    await page.goto("/admin/importar");
    await page.getByRole("tab", { name: "Gasto de Meta" }).click();
    await expect(page.getByRole("tab", { name: "Gasto de Meta" })).toHaveAttribute("aria-selected", "true");
    await page.getByLabel("Archivo CSV").setInputFiles({
      name: "meta.csv",
      mimeType: "text/csv",
      buffer: Buffer.from("Ad ID,Day,Amount spent (USD)\nA1,2026-12-01,10\n"),
    });
    await page.getByRole("button", { name: "Importar", exact: true }).click();
    await expect(page.getByText(/está en USD/)).toBeVisible();
  });

  test("costos: completar un costo pendiente y guardar parámetros nuevos", async ({ page }) => {
    await sesion(page);
    const productos = [
      { id: 1, clave: "SKU-1", nombre: "Masajeador cervical", costoCop: null, actualizadoEn: "2026-12-10T15:00:00Z" },
      { id: 2, clave: "SKU-2", nombre: "Cojín lumbar", costoCop: 25000, actualizadoEn: "2026-12-10T15:00:00Z" },
    ];
    const vigentes = {
      id: 1,
      vigenteDesde: "2000-01-01",
      comisionRecaudoPct: 0,
      comisionMinimaCop: 0,
      fleteDefectoCop: 0,
      fleteDevolucionDefectoCop: 0,
    };
    const historial = [vigentes];
    let costoEnviado: unknown = null;
    let parametrosEnviados: Record<string, unknown> | null = null;

    await page.route(
      (url) => url.pathname === "/api/admin/ops/costos/productos",
      (route) => {
        const pendientes = new URL(route.request().url()).searchParams.get("pendientes") === "true";
        return route.fulfill(json(pendientes ? productos.filter((p) => p.costoCop === null) : productos));
      },
    );
    await page.route(
      (url) => url.pathname === "/api/admin/ops/costos/productos/1",
      (route) => {
        costoEnviado = route.request().postDataJSON();
        productos[0] = { ...productos[0], costoCop: 30000 } as (typeof productos)[number];
        return route.fulfill(json(productos[0]));
      },
    );
    await page.route(
      (url) => url.pathname === "/api/admin/ops/costos/parametros",
      (route) => {
        if (route.request().method() === "POST") {
          parametrosEnviados = route.request().postDataJSON();
          historial.unshift({ id: 2, ...(parametrosEnviados as typeof vigentes) });
          return route.fulfill({ ...json(historial[0]), status: 201 });
        }
        return route.fulfill(json({ vigentes: historial[0], historial }));
      },
    );

    await page.goto("/admin/costos");
    await expect(page.getByText("1 producto no tiene costo", { exact: false })).toBeVisible();
    await expect(page.getByText("Costo pendiente", { exact: true })).toBeVisible();

    await page.getByLabel("Solo con costo pendiente").check();
    await expect(page.getByRole("cell", { name: "Cojín lumbar" })).toHaveCount(0);
    await page.getByLabel("Costo de Masajeador cervical en pesos").fill("30000");
    await page.getByRole("row", { name: /Masajeador cervical/ }).getByRole("button", { name: "Guardar" }).click();
    await expect(page.getByText(/Masajeador cervical: costo \$\s30\.000\./)).toBeVisible();
    expect(costoEnviado).toEqual({ costoCop: 30000 });
    await expect(page.getByText("Todos los productos tienen costo.")).toBeVisible();

    await page.getByLabel("Vigente desde").fill("2026-12-15");
    await page.getByLabel("Comisión de recaudo (%)").fill("3.5");
    await page.getByLabel("Comisión mínima (COP)").fill("2000");
    await page.getByLabel("Flete por defecto (COP)").fill("12000");
    await page.getByLabel("Flete de devolución por defecto (COP)").fill("9000");
    await page.getByRole("button", { name: "Guardar parámetros" }).click();

    await expect(page.getByText("Parámetros guardados, vigentes desde 2026-12-15.")).toBeVisible();
    expect(parametrosEnviados).toEqual({
      vigenteDesde: "2026-12-15",
      comisionRecaudoPct: 3.5,
      comisionMinimaCop: 2000,
      fleteDefectoCop: 12000,
      fleteDevolucionDefectoCop: 9000,
    });
    await expect(page.getByRole("cell", { name: "2026-12-15" })).toBeVisible();
  });

  test("revisión diaria: aviso fijo, grupos por tipo, aceptar y guardar umbrales", async ({ page }) => {
    await sesion(page);
    const umbrales = {
      roasMinimo: 1.5,
      roasEscalar: 3,
      cpaMaximoCop: null,
      gastoMinimoCop: 50000,
      ventanaDias: 3,
      tasaEntregaEsperada: null,
      actualizadoPor: null,
      actualizadoEn: null,
    };
    const sugerencia = (over: Record<string, unknown>) => ({
      id: 1,
      anuncioId: "A1",
      anuncioNombre: "Video que no vende",
      campanaNombre: "Masajeador frío",
      tipo: "PAUSAR",
      gastoCop: 100000,
      pedidos: 1,
      confirmados: 1,
      entregados: 1,
      devueltos: 0,
      enCurso: 0,
      ingresoEntregadoCop: 89900,
      roasReal: 0.9,
      roasEstimado: 0.9,
      cpaEntregadoCop: 100000,
      motivo: "ROAS estimado 0,90 (real 0,90) por debajo del mínimo 1,50 con $100.000 de gasto en los últimos 3 días.",
      decision: "PENDIENTE",
      decididoPor: null,
      decididoEn: null,
      ...over,
    });
    const revision = {
      fecha: "2026-12-10",
      generadaEn: "2026-12-10T11:00:00Z",
      umbrales,
      sugerencias: [
        sugerencia({}),
        sugerencia({ id: 2, anuncioId: "A2", anuncioNombre: "Carrusel ganador", tipo: "ESCALAR", roasEstimado: 4.33 }),
      ],
    };
    let decision: unknown = null;
    let umbralesEnviados: Record<string, unknown> | null = null;
    await page.route(
      (url) => url.pathname === "/api/admin/ops/revision",
      (route) => route.fulfill(json(revision)),
    );
    await page.route(
      (url) => url.pathname === "/api/admin/ops/revision/sugerencias/1/decision",
      (route) => {
        decision = route.request().postDataJSON();
        return route.fulfill(json(sugerencia({ decision: "ACEPTADA", decididoPor: "laura", decididoEn: "2026-12-10T12:00:00Z" })));
      },
    );
    await page.route(
      (url) => url.pathname === "/api/admin/ops/revision/umbrales",
      (route) => {
        umbralesEnviados = route.request().postDataJSON();
        return route.fulfill(json({ ...umbrales, ...umbralesEnviados, actualizadoPor: "laura" }));
      },
    );

    await page.goto("/admin/revision");
    await expect(page.getByText("El panel no pausa ni modifica anuncios en Meta.", { exact: false })).toBeVisible();
    await expect(page.getByRole("heading", { name: "Pausar (1)" })).toBeVisible();
    await expect(page.getByRole("heading", { name: "Escalar (1)" })).toBeVisible();
    await expect(page.getByText("4,33")).toBeVisible();

    await page.getByRole("button", { name: "Aceptar sugerencia para Video que no vende" }).click();
    await expect(page.getByText(/Aceptada por laura/)).toBeVisible();
    expect(decision).toEqual({ decision: "ACEPTADA" });

    await page.getByLabel("CPA máximo (COP)").fill("40000");
    await page.getByLabel("Tasa de entrega esperada (%)").fill("70");
    await page.getByRole("button", { name: "Guardar umbrales" }).click();
    await expect(page.getByText("Umbrales guardados.", { exact: false })).toBeVisible();
    expect(umbralesEnviados).toEqual({
      roasMinimo: 1.5,
      roasEscalar: 3,
      cpaMaximoCop: 40000,
      gastoMinimoCop: 50000,
      ventanaDias: 3,
      tasaEntregaEsperada: 70,
    });
  });
});
