import { useCallback, useEffect, useState, type FormEvent } from "react";
import { formatCop, formatFechaBogota } from "../../lib/format";
import { ETIQUETA_LOGISTICA, opsApi, type EstadoLogistico, type PedidoResumen } from "./opsApi";

/** Pedidos listos para despacho y novedades de entrega (US1, FR-010). */
export default function DespachoPage() {
  const [listos, setListos] = useState<PedidoResumen[]>([]);
  const [novedades, setNovedades] = useState<PedidoResumen[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [aviso, setAviso] = useState<string | null>(null);

  const cargar = useCallback(() => {
    Promise.all([
      opsApi.pedidos({ estadoConfirmacion: "LISTO_DESPACHO", canal: "SHOPIFY", size: 200 }),
      opsApi.pedidos({ estadoLogistico: "NOVEDAD", size: 200 }),
    ])
      .then(([l, n]) => {
        setListos(l.content);
        setNovedades(n.content);
        setError(null);
      })
      .catch((err: Error) => setError(err.message));
  }, []);

  useEffect(() => {
    document.title = "Despacho · novaShop Admin";
    cargar();
  }, [cargar]);

  const actualizado = (mensaje: string) => {
    setAviso(mensaje);
    cargar();
  };

  return (
    <div className="flex flex-col gap-8">
      <div>
        <h1 className="text-xl font-bold">Despacho</h1>
        <p className="text-sm text-nova-ink-muted">
          Pedidos confirmados o pagados por adelantado que aún no salen. Despáchalos en Dropi y registra aquí la guía
          (o impórtala desde el archivo de Dropi).
        </p>
      </div>

      <div aria-live="polite">
        {aviso && <p className="rounded-xl bg-green-50 px-4 py-3 text-sm text-green-800">{aviso}</p>}
        {error && <p className="rounded-xl bg-red-50 px-4 py-3 text-sm text-red-700">{error}</p>}
      </div>

      {novedades.length > 0 && (
        <section aria-labelledby="titulo-novedades" className="flex flex-col gap-3">
          <h2 id="titulo-novedades" className="text-lg font-bold text-amber-800">
            Novedades de entrega ({novedades.length})
          </h2>
          <TablaPedidos pedidos={novedades} onActualizado={actualizado} onError={setError} />
        </section>
      )}

      <section aria-labelledby="titulo-listos" className="flex flex-col gap-3">
        <h2 id="titulo-listos" className="text-lg font-bold">
          Listos para despacho ({listos.length})
        </h2>
        <TablaPedidos pedidos={listos} onActualizado={actualizado} onError={setError} />
      </section>
    </div>
  );
}

function TablaPedidos({
  pedidos,
  onActualizado,
  onError,
}: {
  pedidos: PedidoResumen[];
  onActualizado: (mensaje: string) => void;
  onError: (mensaje: string) => void;
}) {
  return (
    <div role="region" aria-label="Pedidos listos para despacho" tabIndex={0} className="relative overflow-x-auto rounded-2xl bg-nova-surface ring-1 ring-black/5">
      <table className="w-full min-w-[720px] text-left text-sm">
        <thead className="border-b border-black/5 text-xs uppercase text-nova-ink-muted">
          <tr>
            <th scope="col" className="px-4 py-3">Pedido</th>
            <th scope="col" className="px-4 py-3">Cliente</th>
            <th scope="col" className="px-4 py-3">Productos</th>
            <th scope="col" className="px-4 py-3">Total</th>
            <th scope="col" className="px-4 py-3">Pago</th>
            <th scope="col" className="px-4 py-3">Actualizar estado</th>
          </tr>
        </thead>
        <tbody>
          {pedidos.map((p) => (
            <tr key={p.id} className="border-b border-black/5 align-top last:border-0">
              <td className="px-4 py-3">
                <p className="font-medium">{p.numero}</p>
                <p className="text-xs text-nova-ink-muted">{formatFechaBogota(p.creadoEn)}</p>
              </td>
              <td className="px-4 py-3">
                <p>{p.clienteNombre}</p>
                <p className="text-xs text-nova-ink-muted">{p.ciudad ?? ""}</p>
              </td>
              <td className="px-4 py-3">
                {p.lineas.map((l, i) => (
                  <p key={i}>
                    {l.cantidad} × {l.nombre}
                  </p>
                ))}
              </td>
              <td className="px-4 py-3 font-medium">{formatCop(p.totalCop)}</td>
              <td className="px-4 py-3">{p.contraEntrega ? "Contra entrega" : "Anticipado"}</td>
              <td className="px-4 py-3">
                <FormLogistica pedido={p} onActualizado={onActualizado} onError={onError} />
              </td>
            </tr>
          ))}
          {pedidos.length === 0 && (
            <tr>
              <td colSpan={6} className="px-4 py-8 text-center text-nova-ink-muted">
                No hay pedidos en esta lista.
              </td>
            </tr>
          )}
        </tbody>
      </table>
    </div>
  );
}

const SIGUIENTES: EstadoLogistico[] = ["DESPACHADO", "EN_TRANSITO", "NOVEDAD", "ENTREGADO", "DEVUELTO"];

function FormLogistica({
  pedido,
  onActualizado,
  onError,
}: {
  pedido: PedidoResumen;
  onActualizado: (mensaje: string) => void;
  onError: (mensaje: string) => void;
}) {
  const [estado, setEstado] = useState<EstadoLogistico>(
    pedido.estadoLogistico === "SIN_DESPACHAR" ? "DESPACHADO" : pedido.estadoLogistico,
  );
  const [guia, setGuia] = useState("");
  const [enviando, setEnviando] = useState(false);

  const enviar = async (e: FormEvent) => {
    e.preventDefault();
    setEnviando(true);
    try {
      await opsApi.logistica(pedido.id, { estadoLogistico: estado, guia: guia.trim() || undefined });
      onActualizado(`Pedido ${pedido.numero}: ${ETIQUETA_LOGISTICA[estado].toLowerCase()}.`);
    } catch (err) {
      onError((err as Error).message);
    } finally {
      setEnviando(false);
    }
  };

  return (
    <form onSubmit={enviar} className="flex flex-wrap items-center gap-2">
      <label className="sr-only" htmlFor={`estado-${pedido.id}`}>
        Estado de {pedido.numero}
      </label>
      <select
        id={`estado-${pedido.id}`}
        value={estado}
        onChange={(e) => setEstado(e.target.value as EstadoLogistico)}
        className="rounded-xl border border-black/10 bg-white px-2 py-1.5"
      >
        {SIGUIENTES.map((s) => (
          <option key={s} value={s}>
            {ETIQUETA_LOGISTICA[s]}
          </option>
        ))}
      </select>
      <label className="sr-only" htmlFor={`guia-${pedido.id}`}>
        Guía de {pedido.numero}
      </label>
      <input
        id={`guia-${pedido.id}`}
        placeholder="Guía"
        value={guia}
        maxLength={60}
        onChange={(e) => setGuia(e.target.value)}
        className="w-28 rounded-xl border border-black/10 bg-white px-2 py-1.5"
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
