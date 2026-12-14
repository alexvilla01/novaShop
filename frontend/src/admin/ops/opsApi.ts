import { apiClient } from "../../lib/apiClient";

/** Tipos y llamadas del panel de control (specs/003 contracts/api.md). */

export type EstadoConfirmacion =
  | "PENDIENTE"
  | "CONFIRMADO"
  | "NO_CONTESTA"
  | "SIN_CONFIRMAR"
  | "CANCELADO"
  | "NO_REQUIERE";

export type EstadoLogistico =
  | "SIN_DESPACHAR"
  | "DESPACHADO"
  | "EN_TRANSITO"
  | "NOVEDAD"
  | "ENTREGADO"
  | "DEVUELTO";

export type MotivoCancelacion = "NO_LO_PIDIO" | "CAMBIO_OPINION" | "DATOS_FALSOS" | "OTRO";

export type ResultadoConfirmacion = "CONFIRMADO" | "NO_CONTESTA" | "CANCELADO";

export interface LineaPedido {
  nombre: string;
  cantidad: number;
  precioUnitarioCop: number;
}

export interface PedidoResumen {
  id: number;
  numero: string;
  canal: "SHOPIFY" | "TIENDA_PROPIA";
  creadoEn: string;
  clienteNombre: string;
  telefonoValido: boolean;
  ciudad: string | null;
  totalCop: number;
  contraEntrega: boolean;
  lineas: LineaPedido[];
  campanaId: string | null;
  anuncioId: string | null;
  campanaNombre: string | null;
  anuncioNombre: string | null;
  estadoConfirmacion: EstadoConfirmacion;
  intentosContacto: number;
  proximoReintento: string | null;
  estadoLogistico: EstadoLogistico;
  revisionManual: boolean;
}

export interface EventoConfirmacion {
  resultado: string;
  motivo: string | null;
  nota: string | null;
  usuario: string;
  creadoEn: string;
}

export interface PedidoDetalle {
  resumen: PedidoResumen;
  direccion: string | null;
  departamento: string | null;
  telefono: string | null;
  telefonoOriginal: string | null;
  guia: string | null;
  fleteCop: number | null;
  fleteDevolucionCop: number | null;
  comisionCop: number;
  motivoCancelacion: MotivoCancelacion | null;
  eventos: EventoConfirmacion[];
}

export interface PaginaPedidos {
  content: PedidoResumen[];
  totalElements: number;
  page: number;
}

export interface ResultadoSync {
  recibidos: number;
  nuevos: number;
  actualizados: number;
}

export type Agrupacion = "producto" | "campana" | "anuncio" | "canal";

export interface FilaReporte {
  clave: string;
  nombre: string;
  pedidos: number;
  confirmados: number;
  tasaConfirmacion: number | null;
  entregados: number;
  devueltos: number;
  enCurso: number;
  noDespachados: number;
  tasaEntrega: number | null;
  ingresoEntregadoCop: number;
  costoCop: number;
  gastoCop: number;
  utilidadNetaCop: number;
  roasReal: number | null;
  cpaEntregadoCop: number | null;
}

export interface Reporte {
  desde: string;
  hasta: string;
  agrupar: Agrupacion;
  filas: FilaReporte[];
  total: FilaReporte;
  advertencias: string[];
}

export type TipoImportacion = "DROPI" | "META";

export interface ProblemaImportacion {
  fila: number;
  referencia: string;
  motivo: string;
}

export interface ResumenImportacion {
  id: number;
  tipo: TipoImportacion;
  filasTotal: number;
  filasOk: number;
  filasSinCoincidencia: number;
  filasError: number;
  problemas: ProblemaImportacion[];
}

export interface Importacion {
  id: number;
  tipo: TipoImportacion;
  archivoNombre: string;
  usuario: string;
  creadoEn: string;
  filasTotal: number;
  filasOk: number;
  filasSinCoincidencia: number;
  filasError: number;
}

export interface PaginaImportaciones {
  content: Importacion[];
  totalElements: number;
  page: number;
}

export interface ProductoCosto {
  id: number;
  clave: string;
  nombre: string;
  costoCop: number | null;
  actualizadoEn: string;
}

export interface ParametrosCosto {
  id: number;
  vigenteDesde: string;
  comisionRecaudoPct: number;
  comisionMinimaCop: number;
  fleteDefectoCop: number;
  fleteDevolucionDefectoCop: number;
}

export interface ParametrosCostoRespuesta {
  vigentes: ParametrosCosto;
  historial: ParametrosCosto[];
}

export type NuevosParametros = Omit<ParametrosCosto, "id">;

export const MOTIVOS_CANCELACION: { valor: MotivoCancelacion; etiqueta: string }[] = [
  { valor: "NO_LO_PIDIO", etiqueta: "No lo pidió" },
  { valor: "CAMBIO_OPINION", etiqueta: "Cambió de opinión" },
  { valor: "DATOS_FALSOS", etiqueta: "Datos falsos" },
  { valor: "OTRO", etiqueta: "Otro" },
];

export const ETIQUETA_LOGISTICA: Record<EstadoLogistico, string> = {
  SIN_DESPACHAR: "Sin despachar",
  DESPACHADO: "Despachado",
  EN_TRANSITO: "En tránsito",
  NOVEDAD: "Novedad",
  ENTREGADO: "Entregado",
  DEVUELTO: "Devuelto",
};

const BASE = "/api/admin/ops";

function query(params: Record<string, string | number | undefined | null>): string {
  const q = new URLSearchParams();
  Object.entries(params).forEach(([k, v]) => {
    if (v !== undefined && v !== null && v !== "") q.set(k, String(v));
  });
  const s = q.toString();
  return s ? `?${s}` : "";
}

export const opsApi = {
  cola: () => apiClient.get<PedidoResumen[]>(`${BASE}/pedidos/cola`),

  pedidos: (filtros: {
    estadoConfirmacion?: string;
    estadoLogistico?: string;
    canal?: string;
    desde?: string;
    hasta?: string;
    q?: string;
    page?: number;
    size?: number;
  }) => apiClient.get<PaginaPedidos>(`${BASE}/pedidos${query(filtros)}`),

  detalle: (id: number) => apiClient.get<PedidoDetalle>(`${BASE}/pedidos/${id}`),

  whatsapp: (id: number) => apiClient.get<{ url: string }>(`${BASE}/pedidos/${id}/whatsapp`),

  confirmar: (
    id: number,
    body: { resultado: ResultadoConfirmacion; motivo?: MotivoCancelacion; nota?: string },
  ) => apiClient.post<PedidoDetalle>(`${BASE}/pedidos/${id}/confirmacion`, body),

  logistica: (
    id: number,
    body: { estadoLogistico: EstadoLogistico; guia?: string; fleteCop?: number; fleteDevolucionCop?: number },
  ) => apiClient.patch<PedidoDetalle>(`${BASE}/pedidos/${id}/logistica`, body),

  sincronizar: (desde: string, hasta: string) =>
    apiClient.post<ResultadoSync>(`${BASE}/shopify/sync${query({ desde, hasta })}`, {}),

  reporte: (params: { desde: string; hasta: string; agrupar: Agrupacion; canal?: string }) =>
    apiClient.get<Reporte>(`${BASE}/reporte${query(params)}`),

  reporteCsvUrl: (params: { desde: string; hasta: string; agrupar: Agrupacion; canal?: string }) =>
    `${import.meta.env.VITE_API_URL ?? ""}${BASE}/reporte.csv${query(params)}`,

  importar: (tipo: "dropi" | "meta", archivo: File) =>
    apiClient.upload<ResumenImportacion>(`${BASE}/importaciones/${tipo}`, archivo),

  importaciones: (tipo?: "dropi" | "meta", page = 0) =>
    apiClient.get<PaginaImportaciones>(`${BASE}/importaciones${query({ tipo, page })}`),

  productosCosto: (pendientes: boolean) =>
    apiClient.get<ProductoCosto[]>(`${BASE}/costos/productos${query({ pendientes: String(pendientes) })}`),

  actualizarCosto: (id: number, costoCop: number) =>
    apiClient.put<ProductoCosto>(`${BASE}/costos/productos/${id}`, { costoCop }),

  parametrosCosto: () => apiClient.get<ParametrosCostoRespuesta>(`${BASE}/costos/parametros`),

  crearParametros: (body: NuevosParametros) =>
    apiClient.post<ParametrosCosto>(`${BASE}/costos/parametros`, body),
};
