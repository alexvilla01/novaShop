export function formatMxn(cents: number): string {
  return new Intl.NumberFormat("es-MX", {
    style: "currency",
    currency: "MXN",
  }).format(cents / 100);
}

const COP = new Intl.NumberFormat("es-CO", {
  style: "currency",
  currency: "COP",
  minimumFractionDigits: 0,
  maximumFractionDigits: 0,
});

/** Pesos colombianos enteros con formato es-CO (p. ej. "$ 159.800"). */
export function formatCop(pesos: number): string {
  return COP.format(pesos);
}

const FECHA_BOGOTA = new Intl.DateTimeFormat("es-CO", {
  timeZone: "America/Bogota",
  dateStyle: "medium",
  timeStyle: "short",
});

/** Fecha y hora en la zona de operación (America/Bogota). */
export function formatFechaBogota(iso: string): string {
  return FECHA_BOGOTA.format(new Date(iso));
}

/** Fecha de hoy (YYYY-MM-DD) en America/Bogota, desplazada `dias` días. */
export function fechaBogota(dias = 0, ahora: Date = new Date()): string {
  const base = new Date(ahora.getTime() + dias * 86_400_000);
  return new Intl.DateTimeFormat("en-CA", {
    timeZone: "America/Bogota",
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
  }).format(base);
}
