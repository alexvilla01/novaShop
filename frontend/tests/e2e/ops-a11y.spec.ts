import { expect, test, type Page } from "@playwright/test";

/**
 * Accesibilidad del panel de control (T066) a 375 px: sin desbordamiento horizontal de la página, foco visible
 * con teclado, tablas desplazables alcanzables con teclado y controles con nombre accesible.
 */

const json = (body: unknown) => ({ status: 200, contentType: "application/json", body: JSON.stringify(body) });

const pedido = {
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
  estadoConfirmacion: "LISTO_DESPACHO",
  intentosContacto: 0,
  proximoReintento: null,
  estadoLogistico: "SIN_DESPACHAR",
  revisionManual: false,
};

const fila = {
  clave: "A1",
  nombre: "Video masajeador",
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
  gastoCop: 100000,
  utilidadNetaCop: -77100,
  roasReal: 0.9,
  cpaEntregadoCop: 100000,
};

const parametros = {
  id: 1,
  vigenteDesde: "2026-12-01",
  comisionRecaudoPct: 3,
  comisionMinimaCop: 3000,
  fleteDefectoCop: 15000,
  fleteDevolucionDefectoCop: 15000,
};

const umbrales = {
  roasMinimo: 1.5,
  roasEscalar: 3,
  cpaMaximoCop: null,
  gastoMinimoCop: 50000,
  ventanaDias: 3,
  tasaEntregaEsperada: null,
};

async function apiSimulada(page: Page) {
  await page.route("**/api/admin/**", (route) => {
    const p = new URL(route.request().url()).pathname;
    if (p === "/api/admin/session") return route.fulfill(json({ username: "laura" }));
    if (p === "/api/admin/ops/pedidos/cola") return route.fulfill(json([{ ...pedido, estadoConfirmacion: "PENDIENTE" }]));
    if (p === "/api/admin/ops/pedidos") return route.fulfill(json({ content: [pedido], totalElements: 1, page: 0 }));
    if (p === "/api/admin/ops/reporte")
      return route.fulfill(
        json({ desde: "2026-12-01", hasta: "2026-12-10", agrupar: "anuncio", filas: [fila], total: fila, advertencias: [] }),
      );
    if (p === "/api/admin/ops/importaciones") return route.fulfill(json({ content: [], totalElements: 0, page: 0 }));
    if (p === "/api/admin/ops/costos/productos")
      return route.fulfill(
        json([{ id: 1, clave: "MAS-01", nombre: "Masajeador cervical", costoCop: null, actualizadoEn: "2026-12-10T15:00:00Z" }]),
      );
    if (p === "/api/admin/ops/costos/parametros") return route.fulfill(json({ vigentes: parametros, historial: [parametros] }));
    if (p === "/api/admin/ops/revision")
      return route.fulfill(json({ fecha: "2026-12-10", generadaEn: null, umbrales, sugerencias: [] }));
    return route.fulfill({ status: 404, contentType: "application/json", body: "{}" });
  });
}

const PAGINAS = [
  { ruta: "/admin/confirmar", titulo: /Confirmar/ },
  { ruta: "/admin/despacho", titulo: /Despacho/ },
  { ruta: "/admin/rentabilidad", titulo: /Rentabilidad/ },
  { ruta: "/admin/importar", titulo: /Importar/ },
  { ruta: "/admin/costos", titulo: /Costos/ },
  { ruta: "/admin/revision", titulo: /Revisión diaria/ },
];

test.describe("Panel de control - accesibilidad en móvil (375 px)", () => {
  test.use({ viewport: { width: 375, height: 812 } });

  for (const { ruta, titulo } of PAGINAS) {
    test(`${ruta}: sin desbordamiento, foco visible y controles con nombre`, async ({ page }) => {
      await apiSimulada(page);
      await page.goto(ruta);
      await expect(page.getByRole("heading", { level: 1, name: titulo })).toBeVisible();
      await page.waitForLoadState("networkidle");

      const informe = await page.evaluate(() => {
        const visible = (el: Element) => {
          const r = el.getBoundingClientRect();
          return r.width > 0 && r.height > 0;
        };
        const nombre = (el: Element) => {
          const etiquetada = el.getAttribute("aria-labelledby");
          const porId = etiquetada ? document.getElementById(etiquetada)?.textContent : "";
          const label = el.id ? document.querySelector(`label[for="${el.id}"]`)?.textContent : "";
          const envolvente = el.closest("label")?.textContent;
          return (
            el.getAttribute("aria-label") ||
            porId ||
            label ||
            envolvente ||
            (el instanceof HTMLButtonElement ? el.textContent : "") ||
            el.getAttribute("title") ||
            ""
          ).trim();
        };
        const controles = [...document.querySelectorAll("button, input:not([type=hidden]), select, textarea")].filter(
          visible,
        );
        const desplazables = [...document.querySelectorAll("div, section")].filter((d) => {
          const s = getComputedStyle(d);
          return (s.overflowX === "auto" || s.overflowX === "scroll") && d.scrollWidth > d.clientWidth;
        });
        return {
          anchoPagina: document.documentElement.scrollWidth,
          anchoVentana: window.innerWidth,
          sinNombre: controles.filter((c) => !nombre(c)).map((c) => c.outerHTML.slice(0, 120)),
          desplazablesSinTeclado: desplazables
            .filter((d) => d.tabIndex < 0 || !d.getAttribute("aria-label"))
            .map((d) => d.outerHTML.slice(0, 120)),
          tablasSinEncabezados: [...document.querySelectorAll("table")]
            .filter((t) => t.querySelectorAll("th").length === 0)
            .map((t) => t.outerHTML.slice(0, 120)),
        };
      });

      expect(informe.anchoPagina, "la página no se desborda a lo ancho").toBeLessThanOrEqual(informe.anchoVentana);
      expect(informe.sinNombre, "controles sin nombre accesible").toEqual([]);
      expect(informe.desplazablesSinTeclado, "tablas desplazables sin foco ni nombre").toEqual([]);
      expect(informe.tablasSinEncabezados, "tablas sin encabezados").toEqual([]);

      // Foco visible: los primeros elementos alcanzados con Tab muestran un contorno.
      for (let i = 0; i < 6; i++) {
        await page.keyboard.press("Tab");
        const foco = await page.evaluate(() => {
          const el = document.activeElement as HTMLElement | null;
          if (!el || el === document.body) return null;
          const s = getComputedStyle(el);
          return {
            html: el.outerHTML.slice(0, 80),
            visible: (s.outlineStyle !== "none" && parseFloat(s.outlineWidth) >= 2) || s.boxShadow !== "none",
          };
        });
        if (foco) expect(foco.visible, `foco visible en ${foco.html}`).toBe(true);
      }
    });
  }
});
