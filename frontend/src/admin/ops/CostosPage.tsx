import { useCallback, useEffect, useState, type FormEvent } from "react";
import { fechaBogota, formatCop } from "../../lib/format";
import { opsApi, type NuevosParametros, type ParametrosCostoRespuesta, type ProductoCosto } from "./opsApi";

/** Costos de proveedor por producto y parámetros de comisión y fletes (US4, FR-013, FR-014, FR-019). */
export default function CostosPage() {
  const [aviso, setAviso] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    document.title = "Costos · novaShop Admin";
  }, []);

  const ok = useCallback((m: string) => {
    setAviso(m);
    setError(null);
  }, []);
  const fallo = useCallback((m: string) => {
    setError(m);
    setAviso(null);
  }, []);

  return (
    <div className="flex flex-col gap-8">
      <div>
        <h1 className="text-xl font-bold">Costos</h1>
        <p className="text-sm text-nova-ink-muted">
          Cada pedido guarda el costo vigente cuando llega. Cambiar un costo aquí aplica a los pedidos nuevos y completa
          los que estaban con costo pendiente; los demás conservan su costo.
        </p>
      </div>

      <div aria-live="polite">
        {aviso && <p className="rounded-xl bg-green-50 px-4 py-3 text-sm text-green-800">{aviso}</p>}
        {error && <p className="rounded-xl bg-red-50 px-4 py-3 text-sm text-red-700">{error}</p>}
      </div>

      <Productos onOk={ok} onError={fallo} />
      <Parametros onOk={ok} onError={fallo} />
    </div>
  );
}

function Productos({ onOk, onError }: { onOk: (m: string) => void; onError: (m: string) => void }) {
  const [soloPendientes, setSoloPendientes] = useState(false);
  const [productos, setProductos] = useState<ProductoCosto[]>([]);

  const cargar = useCallback(() => {
    opsApi
      .productosCosto(soloPendientes)
      .then(setProductos)
      .catch((err: Error) => onError(err.message));
  }, [soloPendientes, onError]);

  useEffect(() => {
    cargar();
  }, [cargar]);

  const pendientes = productos.filter((p) => p.costoCop === null).length;

  return (
    <section aria-labelledby="titulo-productos" className="flex flex-col gap-3">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h2 id="titulo-productos" className="text-lg font-bold">
          Costo de proveedor por producto
        </h2>
        <label className="flex items-center gap-2 text-sm">
          <input type="checkbox" checked={soloPendientes} onChange={(e) => setSoloPendientes(e.target.checked)} />
          Solo con costo pendiente
        </label>
      </div>
      {!soloPendientes && pendientes > 0 && (
        <p className="rounded-xl bg-amber-50 px-4 py-3 text-sm text-amber-900">
          {pendientes === 1 ? "1 producto no tiene" : `${pendientes} productos no tienen`} costo: la utilidad del
          reporte puede estar sobreestimada.
        </p>
      )}
      <div role="region" aria-label="Costos por producto" tabIndex={0} className="relative overflow-x-auto rounded-2xl bg-nova-surface ring-1 ring-black/5">
        <table className="w-full min-w-[640px] text-left text-sm">
          <thead className="border-b border-black/5 text-xs uppercase text-nova-ink-muted">
            <tr>
              <th scope="col" className="px-4 py-3">Producto</th>
              <th scope="col" className="px-4 py-3">SKU / variante</th>
              <th scope="col" className="px-4 py-3">Costo actual</th>
              <th scope="col" className="px-4 py-3">Nuevo costo</th>
            </tr>
          </thead>
          <tbody>
            {productos.map((p) => (
              <tr key={p.id} className="border-b border-black/5 align-middle last:border-0">
                <td className="px-4 py-3 font-medium">{p.nombre}</td>
                <td className="px-4 py-3 text-nova-ink-muted">{p.clave}</td>
                <td className="px-4 py-3">
                  {p.costoCop === null ? (
                    <span className="rounded-full bg-amber-100 px-2 py-0.5 text-xs font-semibold text-amber-900">
                      Costo pendiente
                    </span>
                  ) : (
                    formatCop(p.costoCop)
                  )}
                </td>
                <td className="px-4 py-3">
                  <FormCosto
                    producto={p}
                    onGuardado={(m) => {
                      onOk(m);
                      cargar();
                    }}
                    onError={onError}
                  />
                </td>
              </tr>
            ))}
            {productos.length === 0 && (
              <tr>
                <td colSpan={4} className="px-4 py-8 text-center text-nova-ink-muted">
                  {soloPendientes
                    ? "Todos los productos tienen costo."
                    : "Aún no hay productos: aparecen solos cuando llega el primer pedido de cada uno."}
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </div>
    </section>
  );
}

function FormCosto({
  producto,
  onGuardado,
  onError,
}: {
  producto: ProductoCosto;
  onGuardado: (m: string) => void;
  onError: (m: string) => void;
}) {
  const [valor, setValor] = useState(producto.costoCop === null ? "" : String(producto.costoCop));
  const [enviando, setEnviando] = useState(false);
  const id = `costo-${producto.id}`;

  const enviar = async (e: FormEvent) => {
    e.preventDefault();
    const costo = Number(valor);
    if (valor.trim() === "" || !Number.isInteger(costo) || costo < 0) {
      onError("Escribe el costo en pesos, sin decimales.");
      return;
    }
    setEnviando(true);
    try {
      await opsApi.actualizarCosto(producto.id, costo);
      onGuardado(`${producto.nombre}: costo ${formatCop(costo)}.`);
    } catch (err) {
      onError((err as Error).message);
    } finally {
      setEnviando(false);
    }
  };

  return (
    <form onSubmit={enviar} className="flex items-center gap-2">
      <label htmlFor={id} className="sr-only">
        Costo de {producto.nombre} en pesos
      </label>
      <input
        id={id}
        type="number"
        inputMode="numeric"
        min={0}
        step={1}
        value={valor}
        onChange={(e) => setValor(e.target.value)}
        placeholder="0"
        className="w-32 rounded-xl border border-black/10 bg-white px-2 py-1.5"
      />
      <button
        type="submit"
        disabled={enviando}
        className="rounded-full bg-nova-primary px-3 py-1.5 text-xs font-semibold text-white hover:bg-nova-primary-strong disabled:bg-neutral-400"
      >
        Guardar
      </button>
    </form>
  );
}

const CAMPOS: { clave: keyof Omit<NuevosParametros, "vigenteDesde">; etiqueta: string; ayuda: string }[] = [
  { clave: "comisionRecaudoPct", etiqueta: "Comisión de recaudo (%)", ayuda: "Porcentaje que cobra Dropi por recaudar" },
  { clave: "comisionMinimaCop", etiqueta: "Comisión mínima (COP)", ayuda: "Se cobra si el porcentaje da menos" },
  { clave: "fleteDefectoCop", etiqueta: "Flete por defecto (COP)", ayuda: "Hasta que Dropi informe el real" },
  {
    clave: "fleteDevolucionDefectoCop",
    etiqueta: "Flete de devolución por defecto (COP)",
    ayuda: "Hasta que Dropi informe el real",
  },
];

function Parametros({ onOk, onError }: { onOk: (m: string) => void; onError: (m: string) => void }) {
  const [datos, setDatos] = useState<ParametrosCostoRespuesta | null>(null);
  const [form, setForm] = useState<Record<string, string>>({ vigenteDesde: fechaBogota() });
  const [enviando, setEnviando] = useState(false);

  const cargar = useCallback(() => {
    opsApi
      .parametrosCosto()
      .then((d) => {
        setDatos(d);
        setForm({
          vigenteDesde: fechaBogota(),
          comisionRecaudoPct: String(d.vigentes.comisionRecaudoPct),
          comisionMinimaCop: String(d.vigentes.comisionMinimaCop),
          fleteDefectoCop: String(d.vigentes.fleteDefectoCop),
          fleteDevolucionDefectoCop: String(d.vigentes.fleteDevolucionDefectoCop),
        });
      })
      .catch((err: Error) => onError(err.message));
  }, [onError]);

  useEffect(() => {
    cargar();
  }, [cargar]);

  const enviar = async (e: FormEvent) => {
    e.preventDefault();
    const numeros = CAMPOS.map((c) => Number(form[c.clave]));
    if (CAMPOS.some((c) => (form[c.clave] ?? "").trim() === "") || numeros.some((n) => Number.isNaN(n) || n < 0)) {
      onError("Completa todos los parámetros con números mayores o iguales a 0.");
      return;
    }
    setEnviando(true);
    try {
      await opsApi.crearParametros({
        vigenteDesde: form.vigenteDesde,
        comisionRecaudoPct: Number(form.comisionRecaudoPct),
        comisionMinimaCop: Math.round(Number(form.comisionMinimaCop)),
        fleteDefectoCop: Math.round(Number(form.fleteDefectoCop)),
        fleteDevolucionDefectoCop: Math.round(Number(form.fleteDevolucionDefectoCop)),
      });
      onOk(`Parámetros guardados, vigentes desde ${form.vigenteDesde}.`);
      cargar();
    } catch (err) {
      onError((err as Error).message);
    } finally {
      setEnviando(false);
    }
  };

  return (
    <section aria-labelledby="titulo-parametros" className="flex flex-col gap-3">
      <h2 id="titulo-parametros" className="text-lg font-bold">
        Comisión y fletes por defecto
      </h2>
      {datos && (
        <p className="text-sm text-nova-ink-muted">
          Vigentes desde {datos.vigentes.vigenteDesde}:{" "}
          {datos.vigentes.comisionRecaudoPct} % (mínimo {formatCop(datos.vigentes.comisionMinimaCop)}), flete{" "}
          {formatCop(datos.vigentes.fleteDefectoCop)}, devolución {formatCop(datos.vigentes.fleteDevolucionDefectoCop)}.
        </p>
      )}

      <form
        onSubmit={enviar}
        className="grid gap-4 rounded-2xl bg-nova-surface p-5 ring-1 ring-black/5 sm:grid-cols-2 lg:grid-cols-3"
      >
        <div className="flex flex-col gap-1">
          <label htmlFor="param-vigenteDesde" className="text-sm font-medium">
            Vigente desde
          </label>
          <input
            id="param-vigenteDesde"
            type="date"
            required
            value={form.vigenteDesde ?? ""}
            onChange={(e) => setForm({ ...form, vigenteDesde: e.target.value })}
            className="rounded-xl border border-black/10 bg-white px-3 py-2"
          />
          <span className="text-xs text-nova-ink-muted">Aplica a pedidos creados desde esta fecha</span>
        </div>
        {CAMPOS.map((c) => (
          <div key={c.clave} className="flex flex-col gap-1">
            <label htmlFor={`param-${c.clave}`} className="text-sm font-medium">
              {c.etiqueta}
            </label>
            <input
              id={`param-${c.clave}`}
              type="number"
              min={0}
              max={c.clave === "comisionRecaudoPct" ? 100 : undefined}
              step={c.clave === "comisionRecaudoPct" ? 0.01 : 1}
              required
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
            Guardar parámetros
          </button>
        </div>
      </form>

      {datos && datos.historial.length > 0 && (
        <div role="region" aria-label="Historial de parámetros" tabIndex={0} className="relative overflow-x-auto rounded-2xl bg-nova-surface ring-1 ring-black/5">
          <table className="w-full min-w-[640px] text-left text-sm">
            <caption className="px-4 pt-3 text-left font-semibold">Historial</caption>
            <thead className="border-b border-black/5 text-xs uppercase text-nova-ink-muted">
              <tr>
                <th scope="col" className="px-4 py-3">Vigente desde</th>
                <th scope="col" className="px-4 py-3 text-right">Comisión</th>
                <th scope="col" className="px-4 py-3 text-right">Mínima</th>
                <th scope="col" className="px-4 py-3 text-right">Flete</th>
                <th scope="col" className="px-4 py-3 text-right">Devolución</th>
              </tr>
            </thead>
            <tbody>
              {datos.historial.map((h) => (
                <tr key={h.id} className="border-b border-black/5 last:border-0">
                  <td className="px-4 py-2">{h.vigenteDesde}</td>
                  <td className="px-4 py-2 text-right tabular-nums">{h.comisionRecaudoPct} %</td>
                  <td className="px-4 py-2 text-right tabular-nums">{formatCop(h.comisionMinimaCop)}</td>
                  <td className="px-4 py-2 text-right tabular-nums">{formatCop(h.fleteDefectoCop)}</td>
                  <td className="px-4 py-2 text-right tabular-nums">{formatCop(h.fleteDevolucionDefectoCop)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  );
}
