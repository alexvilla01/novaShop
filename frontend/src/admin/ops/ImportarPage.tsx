import { useCallback, useEffect, useId, useRef, useState, type FormEvent } from "react";
import { formatFechaBogota } from "../../lib/format";
import { opsApi, type Importacion, type ResumenImportacion } from "./opsApi";

type Tipo = "dropi" | "meta";

const PESTANAS: { tipo: Tipo; etiqueta: string }[] = [
  { tipo: "dropi", etiqueta: "Estados de Dropi" },
  { tipo: "meta", etiqueta: "Gasto de Meta" },
];

const AYUDA: Record<Tipo, { titulo: string; pasos: string[] }> = {
  dropi: {
    titulo: "Actualiza estado de entrega, guía y fletes reales de cada pedido.",
    pasos: [
      "En Dropi, exporta tus pedidos del periodo (Mis pedidos → Exportar).",
      "Si el archivo es Excel (.xlsx), ábrelo y guárdalo como CSV.",
      "Súbelo aquí. Puedes reimportar el mismo archivo: el resultado no cambia.",
    ],
  },
  meta: {
    titulo: "Carga el gasto diario por anuncio para calcular utilidad, ROAS y CPA reales.",
    pasos: [
      "En Ads Manager, ve a Anuncios y elige el rango de fechas.",
      "Desglose → Por tiempo → Día. Incluye las columnas identificador del anuncio y de la campaña.",
      "Exporta como CSV en pesos colombianos (COP). Reimportar un rango reemplaza el gasto, no lo suma.",
    ],
  },
};

/** Importación de archivos de Dropi y Meta con su historial (US3 FR-011/012, US4 FR-015). */
export default function ImportarPage() {
  const [tipo, setTipo] = useState<Tipo>("dropi");
  const [historial, setHistorial] = useState<Importacion[]>([]);
  const [resumen, setResumen] = useState<ResumenImportacion | null>(null);
  const [error, setError] = useState<string | null>(null);

  const cargarHistorial = useCallback(() => {
    opsApi
      .importaciones(tipo)
      .then((p) => setHistorial(p.content))
      .catch((err: Error) => setError(err.message));
  }, [tipo]);

  useEffect(() => {
    document.title = "Importar · novaShop Admin";
  }, []);

  useEffect(() => {
    setResumen(null);
    setError(null);
    cargarHistorial();
  }, [cargarHistorial]);

  return (
    <div className="flex flex-col gap-6">
      <div>
        <h1 className="text-xl font-bold">Importar</h1>
        <p className="text-sm text-nova-ink-muted">
          Sube los archivos exportados de Dropi y de Meta. El panel solo lee estos archivos: no cambia nada en Dropi
          ni en Meta.
        </p>
      </div>

      <div role="tablist" aria-label="Tipo de archivo" className="flex gap-2">
        {PESTANAS.map((p) => (
          <button
            key={p.tipo}
            type="button"
            role="tab"
            id={`tab-${p.tipo}`}
            aria-selected={tipo === p.tipo}
            aria-controls={`panel-${p.tipo}`}
            onClick={() => setTipo(p.tipo)}
            className={
              tipo === p.tipo
                ? "rounded-full bg-nova-primary px-4 py-2 text-sm font-semibold text-white"
                : "rounded-full bg-nova-surface px-4 py-2 text-sm font-semibold ring-1 ring-black/10 hover:bg-black/5"
            }
          >
            {p.etiqueta}
          </button>
        ))}
      </div>

      <section
        role="tabpanel"
        id={`panel-${tipo}`}
        aria-labelledby={`tab-${tipo}`}
        className="flex flex-col gap-6"
      >
        <FormImportar
          key={tipo}
          tipo={tipo}
          onImportado={(r) => {
            setResumen(r);
            setError(null);
            cargarHistorial();
          }}
          onError={(m) => {
            setResumen(null);
            setError(m);
          }}
        />

        <div aria-live="polite">
          {error && <p className="rounded-xl bg-red-50 px-4 py-3 text-sm text-red-700">{error}</p>}
          {resumen && <Resumen resumen={resumen} />}
        </div>

        <Historial items={historial} />
      </section>
    </div>
  );
}

function FormImportar({
  tipo,
  onImportado,
  onError,
}: {
  tipo: Tipo;
  onImportado: (r: ResumenImportacion) => void;
  onError: (mensaje: string) => void;
}) {
  const [archivo, setArchivo] = useState<File | null>(null);
  const [enviando, setEnviando] = useState(false);
  const input = useRef<HTMLInputElement>(null);
  const inputId = useId();
  const ayuda = AYUDA[tipo];

  const enviar = async (e: FormEvent) => {
    e.preventDefault();
    if (!archivo) {
      onError("Selecciona un archivo CSV.");
      return;
    }
    setEnviando(true);
    try {
      onImportado(await opsApi.importar(tipo, archivo));
      setArchivo(null);
      if (input.current) input.current.value = "";
    } catch (err) {
      onError((err as Error).message);
    } finally {
      setEnviando(false);
    }
  };

  return (
    <form onSubmit={enviar} className="flex flex-col gap-4 rounded-2xl bg-nova-surface p-5 ring-1 ring-black/5">
      <div>
        <p className="font-medium">{ayuda.titulo}</p>
        <ol className="mt-2 list-decimal pl-5 text-sm text-nova-ink-muted">
          {ayuda.pasos.map((p) => (
            <li key={p}>{p}</li>
          ))}
        </ol>
      </div>
      <div className="flex flex-wrap items-end gap-3">
        <div className="flex flex-col gap-1">
          <label htmlFor={inputId} className="text-sm font-medium">
            Archivo CSV
          </label>
          <input
            id={inputId}
            ref={input}
            type="file"
            accept=".csv,text/csv"
            onChange={(e) => setArchivo(e.target.files?.[0] ?? null)}
            className="text-sm file:mr-3 file:rounded-full file:border-0 file:bg-black/5 file:px-3 file:py-1.5 file:text-sm file:font-semibold"
          />
        </div>
        <button
          type="submit"
          disabled={enviando || !archivo}
          className="rounded-full bg-nova-primary px-4 py-2 text-sm font-semibold text-white hover:bg-nova-primary-strong disabled:bg-neutral-400"
        >
          {enviando ? "Importando…" : "Importar"}
        </button>
      </div>
    </form>
  );
}

function Resumen({ resumen }: { resumen: ResumenImportacion }) {
  const conProblemas = resumen.filasSinCoincidencia + resumen.filasError > 0;
  return (
    <div className="flex flex-col gap-3">
      <p
        className={`rounded-xl px-4 py-3 text-sm ${conProblemas ? "bg-amber-50 text-amber-900" : "bg-green-50 text-green-800"}`}
      >
        Importación lista: {resumen.filasOk} de {resumen.filasTotal} filas aplicadas
        {resumen.filasSinCoincidencia > 0 && `, ${resumen.filasSinCoincidencia} sin pedido que coincida`}
        {resumen.filasError > 0 && `, ${resumen.filasError} con error`}.
      </p>
      {resumen.problemas.length > 0 && (
        <div role="region" aria-label="Filas para revisar" tabIndex={0} className="relative overflow-x-auto rounded-2xl bg-nova-surface ring-1 ring-black/5">
          <table className="w-full min-w-[560px] text-left text-sm">
            <caption className="px-4 pt-3 text-left font-semibold">Filas para revisar</caption>
            <thead className="border-b border-black/5 text-xs uppercase text-nova-ink-muted">
              <tr>
                <th scope="col" className="px-4 py-3">Fila</th>
                <th scope="col" className="px-4 py-3">Referencia</th>
                <th scope="col" className="px-4 py-3">Motivo</th>
              </tr>
            </thead>
            <tbody>
              {resumen.problemas.map((p) => (
                <tr key={`${p.fila}-${p.motivo}`} className="border-b border-black/5 last:border-0">
                  <td className="px-4 py-2 tabular-nums">{p.fila}</td>
                  <td className="px-4 py-2 font-medium">{p.referencia}</td>
                  <td className="px-4 py-2">{p.motivo}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
}

function Historial({ items }: { items: Importacion[] }) {
  return (
    <div role="region" aria-label="Historial de importaciones" tabIndex={0} className="relative overflow-x-auto rounded-2xl bg-nova-surface ring-1 ring-black/5">
      <table className="w-full min-w-[640px] text-left text-sm">
        <caption className="px-4 pt-3 text-left font-semibold">Historial</caption>
        <thead className="border-b border-black/5 text-xs uppercase text-nova-ink-muted">
          <tr>
            <th scope="col" className="px-4 py-3">Fecha</th>
            <th scope="col" className="px-4 py-3">Archivo</th>
            <th scope="col" className="px-4 py-3">Usuario</th>
            <th scope="col" className="px-4 py-3 text-right">Aplicadas</th>
            <th scope="col" className="px-4 py-3 text-right">Sin coincidencia</th>
            <th scope="col" className="px-4 py-3 text-right">Con error</th>
          </tr>
        </thead>
        <tbody>
          {items.map((i) => (
            <tr key={i.id} className="border-b border-black/5 last:border-0">
              <td className="px-4 py-2">{formatFechaBogota(i.creadoEn)}</td>
              <td className="px-4 py-2">{i.archivoNombre}</td>
              <td className="px-4 py-2">{i.usuario}</td>
              <td className="px-4 py-2 text-right tabular-nums">
                {i.filasOk} / {i.filasTotal}
              </td>
              <td className="px-4 py-2 text-right tabular-nums">{i.filasSinCoincidencia}</td>
              <td className="px-4 py-2 text-right tabular-nums">{i.filasError}</td>
            </tr>
          ))}
          {items.length === 0 && (
            <tr>
              <td colSpan={6} className="px-4 py-8 text-center text-nova-ink-muted">
                Aún no hay importaciones de este tipo.
              </td>
            </tr>
          )}
        </tbody>
      </table>
    </div>
  );
}
