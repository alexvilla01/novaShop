import "@testing-library/jest-dom/vitest";
import { describe, expect, it } from "vitest";
import { fechaBogota, formatCop, formatFechaBogota } from "../format";

const normalizar = (s: string) => s.replace(/\s/g, " ");

describe("formatCop", () => {
  it("formatea pesos sin decimales con separador de miles", () => {
    expect(normalizar(formatCop(159800))).toBe("$ 159.800");
  });

  it("formatea cero y negativos", () => {
    expect(normalizar(formatCop(0))).toBe("$ 0");
    expect(normalizar(formatCop(-25000))).toContain("25.000");
  });
});

describe("fechas en America/Bogota", () => {
  it("usa la zona de Bogotá aunque el instante sea del día siguiente en UTC", () => {
    const ahora = new Date("2026-12-11T03:00:00Z"); // 10 dic, 22:00 en Bogotá
    expect(fechaBogota(0, ahora)).toBe("2026-12-10");
    expect(fechaBogota(-6, ahora)).toBe("2026-12-04");
  });

  it("formatea fecha y hora", () => {
    expect(formatFechaBogota("2026-12-10T14:15:00Z")).toMatch(/9:15/);
  });
});
