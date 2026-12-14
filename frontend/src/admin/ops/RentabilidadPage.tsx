import { useEffect, useState } from "react";
import { fechaBogota, formatCop } from "../../lib/format";
import { opsApi, type Agrupacion, type FilaReporte, type Reporte } from "./opsApi";

const AGRUPACIONES: { valor: Agrupacion; etiqueta: string }[] = [
  { valor: "anuncio", etiqueta: "Anuncio" },
  { valor: "campana", etiqueta: "Campaña" },
  { valor: "producto", etiqueta: "Producto" },
  { valor: "canal", etiqueta: "Canal" },
];

const ATAJOS = [
  { etiqueta: "Hoy", dias: 0 },
  { etiqueta: "7 días", dias: 6 },
  { etiqueta: "30 días", dias: 29 },
];

const pct = (v: number | null) =>
  v === null ? "—" : new Intl.NumberFormat("es-CO", { style: "percent", maximumFractionDigits: 1 }).format(v);
const roas = (v: number | null) =>
  v === null ? "—" : new Intl.NumberFormat("es-CO", { minimumFractionDigits: 2, maximumFractionDigits: 2 }).format(v);

/** Rentabilidad real por producto, campaña, anuncio o canal (US2, FR-017 a FR-020). */
export default function RentabilidadPage() {
  const [desde, setDesde] = useState(fechaBogota(-6));
  const [hasta, setHasta] = useState(fechaBogota(0));
  const [agrupar, setAgrupar] = useState<Agrupacion>("anuncio");
  const [canal, setCanal] = useState("");
  const [reporte, setReporte] = useState<Reporte | null>(null);
  const [cargando, setCargando] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    document.title = "Rentabilidad · novaShop Admin";
  }, []);

  useEffect(() => {
    let vigente = true;
    setCargando(true);
    opsApi
      .reporte({ desde, hasta, agrupar, canal: canal || undefined })
      .then((r) => {
        if (vigente) {
          setReporte(r);
          setError(null);
        }
      })
      .catch((err: Error) => vigente && setError(err.message))
      .finally(() => vigente && setCargando(false));
    return () => {
      vigente = false;
    };
  }, [desde, hasta, agrupar, canal]);

  const atajo = (dias: number) => {
    setDesde(fechaBogota(-dias));
    setHasta(fechaBogota(0));
  };

  const csvUrl = opsApi.reporteCsvUrl({ desde, hasta, agrupar, canal: canal || undefined });

  return (
    <div className="flex flex-col gap-6">
      <div>
        <h1 className="text-xl font-bold">Rentabilidad real</h1>
        <p className="text-sm text-nova-ink-muted">
          Solo cuentan como ingreso los pedidos entregados. Los devueltos suman sus fletes como costo.
        </p>
      </div>

      <section
        aria-label="Filtros del reporte"
        className="flex flex-wrap items-end gap-3 rounded-2xl bg-nova-surface p-4 text-sm ring-1 ring-black/5"
      >
        <div className="flex gap-1" role="group" aria-label="Rangos rápidos">
          {ATAJOS.map((a) => (
            <button
              key={a.etiqueta}
              type="button"
              onClick={() => atajo(a.dias)}
              className="rounded-full px-3 py-1.5 ring-1 ring-black/10 hover:bg-black/5"
            >
              {a.etiqueta}
            </button>
          ))}
        </div>
        <label className="font-medium">
          Desde
          <input
            type="date"
            value={desde}
            max={hasta}
            onChange={(e) => e.target.value && setDesde(e.target.value)}
            className="mt-1 block rounded-xl border border-black/10 bg-white px-3 py-1.5"
          />
        </label>
        <label className="font-medium">
          Hasta
          <input
            type="date"
            value={hasta}
            min={desde}
            onChange={(e) => e.target.value && setHasta(e.target.value)}
            className="mt-1 block rounded-xl border border-black/10 bg-white px-3 py-1.5"
          />
        </label>
        <label className="font-medium">
          Agrupar por
          <select
            value={agrupar}
            onChange={(e) => setAgrupar(e.target.value as Agrupacion)}
            className="mt-1 block rounded-xl border border-black/10 bg-white px-3 py-1.5"
          >
            {AGRUPACIONES.map((a) => (
              <option key={a.valor} value={a.valor}>
                {a.etiqueta}
              </option>
            ))}
          </select>
        </label>
        <label className="font-medium">
          Canal
          <select
            value={canal}
            onChange={(e) => setCanal(e.target.value)}
            className="mt-1 block rounded-xl border border-black/10 bg-white px-3 py-1.5"
          >
            <option value="">Todos</option>
            <option value="SHOPIFY">Shopify (dropshipping)</option>
            <option value="TIENDA_PROPIA">Tienda propia</option>
          </select>
        </label>
        <a
          href={csvUrl}
          download
          className="ml-auto rounded-full bg-nova-primary px-4 py-2 font-semibold text-white hover:bg-nova-primary-strong"
        >
          Exportar CSV
        </a>
      </section>

      <div aria-live="polite">
        {error && <p className="rounded-xl bg-red-50 px-4 py-3 text-sm text-red-700">{error}</p>}
        {reporte && reporte.advertencias.length > 0 && (
          <ul className="flex flex-col gap-1 rounded-xl bg-amber-50 px-4 py-3 text-sm text-amber-900">
            {reporte.advertencias.map((a) => (
              <li key={a}>⚠ {a}</li>
            ))}
          </ul>
        )}
      </div>

      {reporte && <TablaReporte reporte={reporte} cargando={cargando} />}
    </div>
  );
}

function TablaReporte({ reporte, cargando }: { reporte: Reporte; cargando: boolean }) {
  const titulo = AGRUPACIONES.find((a) => a.valor === reporte.agrupar)?.etiqueta ?? "Grupo";
  return (
    <section
      aria-busy={cargando}
      aria-label={`Tabla de rentabilidad por ${titulo.toLowerCase()}`}
      tabIndex={0}
      className={`relative overflow-x-auto rounded-2xl bg-nova-surface ring-1 ring-black/5 ${cargando ? "opacity-60" : ""}`}
    >
      <table className="w-full min-w-[1100px] text-right text-sm tabular-nums">
        <caption className="sr-only">
          Rentabilidad por {titulo.toLowerCase()} del {reporte.desde} al {reporte.hasta}
        </caption>
        <thead className="border-b border-black/5 text-xs uppercase text-nova-ink-muted">
          <tr>
            <th scope="col" className="px-3 py-3 text-left">{titulo}</th>
            <th scope="col" className="px-3 py-3">Pedidos</th>
            <th scope="col" className="px-3 py-3">Confirm.</th>
            <th scope="col" className="px-3 py-3">Entreg.</th>
            <th scope="col" className="px-3 py-3">Devuel.</th>
            <th scope="col" className="px-3 py-3">En curso</th>
            <th scope="col" className="px-3 py-3">Tasa entrega</th>
            <th scope="col" className="px-3 py-3">Ingreso entregado</th>
            <th scope="col" className="px-3 py-3">Costos</th>
            <th scope="col" className="px-3 py-3">Gasto anuncios</th>
            <th scope="col" className="px-3 py-3">Utilidad neta</th>
            <th scope="col" className="px-3 py-3">ROAS real</th>
            <th scope="col" className="px-3 py-3">CPA entregado</th>
          </tr>
        </thead>
        <tbody>
          {reporte.filas.map((f) => (
            <Fila key={f.clave} fila={f} />
          ))}
          {reporte.filas.length === 0 && (
            <tr>
              <td colSpan={13} className="px-4 py-8 text-center text-nova-ink-muted">
                No hay pedidos ni gasto en este rango.
              </td>
            </tr>
          )}
        </tbody>
        <tfoot className="border-t-2 border-black/10 font-semibold">
          <Fila fila={reporte.total} />
        </tfoot>
      </table>
    </section>
  );
}

function Fila({ fila }: { fila: FilaReporte }) {
  const negativa = fila.utilidadNetaCop < 0;
  return (
    <tr className="border-b border-black/5 last:border-0">
      <th scope="row" className="max-w-[260px] px-3 py-2.5 text-left font-medium">
        <span className="block truncate" title={fila.nombre}>
          {fila.nombre}
        </span>
      </th>
      <td className="px-3 py-2.5">{fila.pedidos}</td>
      <td className="px-3 py-2.5">
        {fila.confirmados} <span className="text-xs text-nova-ink-muted">({pct(fila.tasaConfirmacion)})</span>
      </td>
      <td className="px-3 py-2.5">{fila.entregados}</td>
      <td className="px-3 py-2.5">{fila.devueltos}</td>
      <td className="px-3 py-2.5">{fila.enCurso}</td>
      <td className="px-3 py-2.5">{pct(fila.tasaEntrega)}</td>
      <td className="px-3 py-2.5">{formatCop(fila.ingresoEntregadoCop)}</td>
      <td className="px-3 py-2.5">{formatCop(fila.costoCop)}</td>
      <td className="px-3 py-2.5">{formatCop(fila.gastoCop)}</td>
      <td className={`px-3 py-2.5 ${negativa ? "font-semibold text-red-700" : "text-green-800"}`}>
        {negativa && <span className="sr-only">Pérdida: </span>}
        {formatCop(fila.utilidadNetaCop)}
      </td>
      <td className="px-3 py-2.5">{roas(fila.roasReal)}</td>
      <td className="px-3 py-2.5">{fila.cpaEntregadoCop === null ? "—" : formatCop(fila.cpaEntregadoCop)}</td>
    </tr>
  );
}
