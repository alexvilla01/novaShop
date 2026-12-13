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
