/**
 * Atribución de campaña de la tienda propia (FR-005, US6): guarda en sessionStorage los parámetros
 * `utm_*` y `fbclid` con los que llegó el visitante y los envía al crear la orden.
 */

export interface Attribution {
  utmSource?: string;
  utmMedium?: string;
  utmCampaign?: string;
  utmTerm?: string;
  utmContent?: string;
  fbclid?: string;
}

const CLAVE = "novashop.attribution";
const MAX = 255;

const PARAMETROS: [string, keyof Attribution][] = [
  ["utm_source", "utmSource"],
  ["utm_medium", "utmMedium"],
  ["utm_campaign", "utmCampaign"],
  ["utm_term", "utmTerm"],
  ["utm_content", "utmContent"],
  ["fbclid", "fbclid"],
];

/** Lee los parámetros de campaña de una URL; null si no trae ninguno. */
export function attributionFromUrl(search: string): Attribution | null {
  const params = new URLSearchParams(search);
  const resultado: Attribution = {};
  for (const [param, campo] of PARAMETROS) {
    const valor = params.get(param)?.trim();
    if (valor) resultado[campo] = valor.slice(0, MAX);
  }
  return Object.keys(resultado).length > 0 ? resultado : null;
}

/**
 * Captura la atribución de la URL actual. Una URL sin parámetros no borra la ya guardada (el
 * visitante puede navegar dentro de la tienda antes de comprar).
 */
export function captureAttribution(search: string = window.location.search): void {
  const nueva = attributionFromUrl(search);
  if (!nueva) return;
  try {
    sessionStorage.setItem(CLAVE, JSON.stringify(nueva));
  } catch {
    // sessionStorage no disponible (modo privado estricto): se compra sin atribución.
  }
}

/** Atribución guardada en la sesión, o undefined. */
export function storedAttribution(): Attribution | undefined {
  try {
    const crudo = sessionStorage.getItem(CLAVE);
    if (!crudo) return undefined;
    const datos = JSON.parse(crudo) as Record<string, unknown>;
    const limpio: Attribution = {};
    for (const [, campo] of PARAMETROS) {
      const v = datos[campo];
      if (typeof v === "string" && v) limpio[campo] = v.slice(0, MAX);
    }
    return Object.keys(limpio).length > 0 ? limpio : undefined;
  } catch {
    return undefined;
  }
}
