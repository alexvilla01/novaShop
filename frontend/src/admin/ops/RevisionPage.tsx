import { useCallback, useEffect, useState, type FormEvent } from "react";
import { formatCop, formatFechaBogota } from "../../lib/format";
import {
  opsApi,
  type RevisionDiaria,
  type Sugerencia,
  type TipoSugerencia,
  type UmbralesRevision,
} from "./opsApi";

const GRUPOS: { tipo: TipoSugerencia; titulo: string; descripcion: string; color: string }[] = [
  {
    tipo: "PAUSAR",
    titulo: "Pausar",
    descripcion: "No alcanzan el ROAS mínimo o superan el CPA máximo.",
    color: "border-red-200 bg-red-50",
  },
  {
    tipo: "ESCALAR",
    titulo: "Escalar",
    descripcion: "Superan el ROAS para escalar.",
    color: "border-green-200 bg-green-50",
  },
  { tipo: "MANTENER", titulo: "Mantener", descripcion: "Entre los dos umbrales.", color: "border-black/10 bg-white" },
  {
    tipo: "DATOS_INSUFICIENTES",
    titulo: "Datos insuficientes",
    descripcion: "Todavía no gastan lo suficiente para juzgar.",
    color: "border-black/10 bg-white",
  },
];

const roas = (v: number | null) => (v === null ? "—" : v.toLocaleString("es-CO", { maximumFractionDigits: 2 }));

/** Revisión diaria de anuncios (US5, FR-021–FR-023): solo sugerencias, el dueño decide. */
export default function RevisionPage() {
  const [revision, setRevision] = useState<RevisionDiaria | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [aviso, setAviso] = useState<string | null>(null);
  const [calculando, setCalculando] = useState(false);

  const cargar = useCallback(() => {
    opsApi
      .revision()
      .then((r) => {
        setRevision(r);
        setError(null);
      })
      .catch((err: Error) => setError(err.message));
  }, []);

  useEffect(() => {
    document.title = "Revisión diaria · novaShop Admin";
    cargar();
  }, [cargar]);

  const recalcular = async () => {
    setCalculando(true);
    try {
      setRevision(await opsApi.recalcularRevision());
      setAviso("Revisión recalculada. Las sugerencias que ya decidiste no cambian.");
      setError(null);
    } catch (err) {
      setError((err as Error).message);
    } finally {
      setCalculando(false);
    }
  };

  const decidir = async (s: Sugerencia, decision: "ACEPTADA" | "DESCARTADA") => {
    try {
      const actualizada = await opsApi.decidirSugerencia(s.id, decision);
      setRevision((r) =>
        r ? { ...r, sugerencias: r.sugerencias.map((x) => (x.id === s.id ? actualizada : x)) } : r,
      );
      setAviso(`${s.anuncioNombre}: sugerencia ${decision === "ACEPTADA" ? "aceptada" : "descartada"}.`);
      setError(null);
    } catch (err) {
      setError((err as Error).message);
      cargar();
    }
  };

  return (
    <div className="flex flex-col gap-6">
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div>
          <h1 className="text-xl font-bold">Revisión diaria</h1>
          <p className="text-sm text-nova-ink-muted">
            Se calcula cada día a las 6:00 con los últimos {revision?.umbrales.ventanaDias ?? 3} días completos.
            {revision?.generadaEn && ` Última vez: ${formatFechaBogota(revision.generadaEn)}.`}
          </p>
        </div>
        <button
          type="button"
          onClick={recalcular}
          disabled={calculando}
          className="rounded-full bg-nova-primary px-4 py-2 text-sm font-semibold text-white hover:bg-nova-primary-strong disabled:bg-neutral-400"
        >
          {calculando ? "Calculando…" : "Recalcular ahora"}
        </button>
      </div>

      <p className="rounded-xl border border-amber-200 bg-amber-50 px-4 py-3 text-sm font-medium text-amber-900">
        El panel no pausa ni modifica anuncios en Meta. Aceptar una sugerencia solo la registra: el cambio lo haces tú
        en Ads Manager.
      </p>

      <div aria-live="polite">
        {aviso && <p className="rounded-xl bg-green-50 px-4 py-3 text-sm text-green-800">{aviso}</p>}
        {error && <p className="rounded-xl bg-red-50 px-4 py-3 text-sm text-red-700">{error}</p>}
      </div>

      {revision && revision.sugerencias.length === 0 && (
        <p className="rounded-2xl bg-nova-surface px-4 py-8 text-center text-nova-ink-muted ring-1 ring-black/5">
          No hay sugerencias para hoy. Importa el gasto de Meta y pulsa «Recalcular ahora».
        </p>
      )}

      {revision &&
        GRUPOS.map((g) => {
          const lista = revision.sugerencias.filter((s) => s.tipo === g.tipo);
          if (lista.length === 0) return null;
          return (
            <section key={g.tipo} aria-labelledby={`grupo-${g.tipo}`} className="flex flex-col gap-3">
              <div>
                <h2 id={`grupo-${g.tipo}`} className="text-lg font-bold">
                  {g.titulo} ({lista.length})
                </h2>
                <p className="text-sm text-nova-ink-muted">{g.descripcion}</p>
              </div>
              <ul className="grid gap-3 md:grid-cols-2">
                {lista.map((s) => (
                  <li key={s.id}>
                    <TarjetaSugerencia sugerencia={s} color={g.color} onDecidir={decidir} />
                  </li>
                ))}
              </ul>
            </section>
          );
        })}

      {revision && (
        <EditorUmbrales
          umbrales={revision.umbrales}
          onGuardado={(u) => {
            setRevision((r) => (r ? { ...r, umbrales: u } : r));
            setAviso("Umbrales guardados. Pulsa «Recalcular ahora» para aplicarlos hoy.");
            setError(null);
          }}
          onError={setError}
        />
      )}
    </div>
  );
}

function TarjetaSugerencia({
  sugerencia: s,
  color,
  onDecidir,
}: {
  sugerencia: Sugerencia;
  color: string;
  onDecidir: (s: Sugerencia, d: "ACEPTADA" | "DESCARTADA") => void;
}) {
  return (
    <article className={`flex h-full flex-col gap-3 rounded-2xl border p-4 ${color}`}>
      <div>
        <h3 className="font-semibold">{s.anuncioNombre}</h3>
        <p className="text-xs text-nova-ink-muted">
          {s.campanaNombre ? `${s.campanaNombre} · ` : ""}Anuncio {s.anuncioId}
        </p>
      </div>
      <p className="text-sm">{s.motivo}</p>
      <dl className="grid grid-cols-3 gap-x-3 gap-y-1 text-xs">
        <div>
          <dt className="text-nova-ink-muted">Gasto</dt>
          <dd className="font-medium tabular-nums">{formatCop(s.gastoCop)}</dd>
        </div>
        <div>
          <dt className="text-nova-ink-muted">ROAS real</dt>
          <dd className="font-medium tabular-nums">{roas(s.roasReal)}</dd>
        </div>
        <div>
          <dt className="text-nova-ink-muted">ROAS estimado</dt>
          <dd className="font-medium tabular-nums">{roas(s.roasEstimado)}</dd>
        </div>
        <div>
          <dt className="text-nova-ink-muted">Pedidos</dt>
          <dd className="tabular-nums">{s.pedidos}</dd>
        </div>
        <div>
          <dt className="text-nova-ink-muted">Entregados / devueltos</dt>
          <dd className="tabular-nums">
            {s.entregados} / {s.devueltos}
          </dd>
        </div>
        <div>
          <dt className="text-nova-ink-muted">En curso</dt>
          <dd className="tabular-nums">{s.enCurso}</dd>
        </div>
        <div>
          <dt className="text-nova-ink-muted">Ingreso entregado</dt>
          <dd className="tabular-nums">{formatCop(s.ingresoEntregadoCop)}</dd>
        </div>
        <div>
          <dt className="text-nova-ink-muted">CPA entregado</dt>
          <dd className="tabular-nums">{s.cpaEntregadoCop === null ? "—" : formatCop(s.cpaEntregadoCop)}</dd>
        </div>
      </dl>
      <div className="mt-auto flex flex-wrap items-center gap-2">
        {s.decision === "PENDIENTE" ? (
          <>
            <button
              type="button"
              onClick={() => onDecidir(s, "ACEPTADA")}
              className="rounded-full bg-nova-primary px-3 py-1.5 text-xs font-semibold text-white hover:bg-nova-primary-strong"
              aria-label={`Aceptar sugerencia para ${s.anuncioNombre}`}
            >
              Aceptar
            </button>
            <button
              type="button"
              onClick={() => onDecidir(s, "DESCARTADA")}
              className="rounded-full bg-white px-3 py-1.5 text-xs font-semibold ring-1 ring-black/15 hover:bg-black/5"
              aria-label={`Descartar sugerencia para ${s.anuncioNombre}`}
            >
              Descartar
            </button>
          </>
        ) : (
          <p className="text-xs font-semibold">
            {s.decision === "ACEPTADA" ? "Aceptada" : "Descartada"}
            {s.decididoPor && ` por ${s.decididoPor}`}
            {s.decididoEn && ` · ${formatFechaBogota(s.decididoEn)}`}
          </p>
        )}
      </div>
    </article>
  );
}

const CAMPOS: { clave: keyof UmbralesRevision; etiqueta: string; ayuda: string; paso: number; opcional?: boolean }[] =
  [
    { clave: "roasMinimo", etiqueta: "ROAS mínimo", ayuda: "Por debajo se sugiere pausar", paso: 0.01 },
    { clave: "roasEscalar", etiqueta: "ROAS para escalar", ayuda: "Debe ser mayor que el mínimo", paso: 0.01 },
    {
      clave: "cpaMaximoCop",
      etiqueta: "CPA máximo (COP)",
      ayuda: "Opcional: costo máximo por pedido entregado",
      paso: 1,
      opcional: true,
    },
    { clave: "gastoMinimoCop", etiqueta: "Gasto mínimo para juzgar (COP)", ayuda: "Por debajo: datos insuficientes", paso: 1 },
    { clave: "ventanaDias", etiqueta: "Días de ventana", ayuda: "Entre 1 y 30", paso: 1 },
    {
      clave: "tasaEntregaEsperada",
      etiqueta: "Tasa de entrega esperada (%)",
      ayuda: "Opcional: vacío usa la de los últimos 30 días",
      paso: 0.01,
      opcional: true,
    },
  ];

function EditorUmbrales({
  umbrales,
  onGuardado,
  onError,
}: {
  umbrales: UmbralesRevision;
  onGuardado: (u: UmbralesRevision) => void;
  onError: (m: string) => void;
}) {
  const inicial = () =>
    Object.fromEntries(CAMPOS.map((c) => [c.clave, umbrales[c.clave] == null ? "" : String(umbrales[c.clave])]));
  const [form, setForm] = useState<Record<string, string>>(inicial);
  const [enviando, setEnviando] = useState(false);

  const enviar = async (e: FormEvent) => {
    e.preventDefault();
    const numero = (clave: string) => (form[clave]?.trim() ? Number(form[clave]) : null);
    const faltan = CAMPOS.filter((c) => !c.opcional && numero(c.clave) === null);
    if (faltan.length > 0 || CAMPOS.some((c) => Number.isNaN(numero(c.clave)))) {
      onError("Completa los umbrales obligatorios con números.");
      return;
    }
    setEnviando(true);
    try {
      onGuardado(
        await opsApi.guardarUmbrales({
          roasMinimo: numero("roasMinimo")!,
          roasEscalar: numero("roasEscalar")!,
          cpaMaximoCop: numero("cpaMaximoCop"),
          gastoMinimoCop: numero("gastoMinimoCop")!,
          ventanaDias: numero("ventanaDias")!,
          tasaEntregaEsperada: numero("tasaEntregaEsperada"),
        }),
      );
    } catch (err) {
      onError((err as Error).message);
    } finally {
      setEnviando(false);
    }
  };

  return (
    <section aria-labelledby="titulo-umbrales" className="flex flex-col gap-3">
      <h2 id="titulo-umbrales" className="text-lg font-bold">
        Umbrales
      </h2>
      <form
        onSubmit={enviar}
        className="grid gap-4 rounded-2xl bg-nova-surface p-5 ring-1 ring-black/5 sm:grid-cols-2 lg:grid-cols-3"
      >
        {CAMPOS.map((c) => (
          <div key={c.clave} className="flex flex-col gap-1">
            <label htmlFor={`umbral-${c.clave}`} className="text-sm font-medium">
              {c.etiqueta}
            </label>
            <input
              id={`umbral-${c.clave}`}
              type="number"
              min={c.clave === "ventanaDias" ? 1 : 0}
              max={c.clave === "ventanaDias" ? 30 : c.clave === "tasaEntregaEsperada" ? 100 : undefined}
              step={c.paso}
              required={!c.opcional}
              value={form[c.clave] ?? ""}
              onChange={(e) => setForm({ ...form, [c.clave]: e.target.value })}
              className="rounded-xl border border-black/10 bg-white px-3 py-2"
            />
            <span className="text-xs text-nova-ink-muted">{c.ayuda}</span>
          </div>
        ))}
        <div className="flex items-end">
          <button
            type="submit"
            disabled={enviando}
            className="rounded-full bg-nova-primary px-4 py-2 text-sm font-semibold text-white hover:bg-nova-primary-strong disabled:bg-neutral-400"
          >
            Guardar umbrales
          </button>
        </div>
      </form>
      {umbrales.actualizadoPor && umbrales.actualizadoEn && (
        <p className="text-xs text-nova-ink-muted">
          Última modificación: {umbrales.actualizadoPor}, {formatFechaBogota(umbrales.actualizadoEn)}.
        </p>
      )}
    </section>
  );
}
