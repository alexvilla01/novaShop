import { useCallback, useEffect, useState, type FormEvent } from "react";
import { fechaBogota, formatCop, formatFechaBogota } from "../../lib/format";
import {
  MOTIVOS_CANCELACION,
  opsApi,
  type MotivoCancelacion,
  type PedidoResumen,
  type ResultadoConfirmacion,
} from "./opsApi";

/** Cola de confirmación por WhatsApp antes del despacho (US1, FR-006 a FR-008). */
export default function ConfirmarPage() {
  const [cola, setCola] = useState<PedidoResumen[]>([]);
  const [cargando, setCargando] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [aviso, setAviso] = useState<string | null>(null);

  const cargar = useCallback(() => {
    setCargando(true);
    opsApi
      .cola()
      .then((pedidos) => {
        setCola(pedidos);
        setError(null);
      })
      .catch((err: Error) => setError(err.message))
      .finally(() => setCargando(false));
  }, []);

  useEffect(() => {
    document.title = "Confirmar pedidos · novaShop Admin";
    cargar();
  }, [cargar]);

  const alResolver = (mensaje: string) => {
    setAviso(mensaje);
    cargar();
  };

  return (
    <div className="flex flex-col gap-6">
      <div className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <h1 className="text-xl font-bold">Confirmar pedidos ({cola.length})</h1>
          <p className="text-sm text-nova-ink-muted">
            Pedidos contra entrega pendientes, del más antiguo al más reciente. Solo los confirmados pasan a despacho.
          </p>
        </div>
        <SincronizarShopify onListo={alResolver} />
      </div>

      <div aria-live="polite">
        {aviso && <p className="rounded-xl bg-green-50 px-4 py-3 text-sm text-green-800">{aviso}</p>}
        {error && <p className="rounded-xl bg-red-50 px-4 py-3 text-sm text-red-700">{error}</p>}
      </div>

      {cargando && cola.length === 0 ? (
        <p className="text-nova-ink-muted">Cargando cola…</p>
      ) : cola.length === 0 ? (
        <p className="rounded-2xl bg-nova-surface px-4 py-10 text-center text-nova-ink-muted ring-1 ring-black/5">
          No hay pedidos por confirmar. 🎉
        </p>
      ) : (
        <ul className="flex flex-col gap-4">
          {cola.map((pedido) => (
            <li key={pedido.id}>
              <TarjetaPedido pedido={pedido} onResuelto={alResolver} onError={setError} />
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}

interface TarjetaProps {
  pedido: PedidoResumen;
  onResuelto: (mensaje: string) => void;
  onError: (mensaje: string) => void;
}

function TarjetaPedido({ pedido, onResuelto, onError }: TarjetaProps) {
  const [enviando, setEnviando] = useState(false);
  const [cancelando, setCancelando] = useState(false);

  const abrirWhatsapp = async () => {
    const ventana = window.open("", "_blank");
    try {
      const { url } = await opsApi.whatsapp(pedido.id);
      if (ventana) {
        ventana.location.href = url;
      } else {
        window.location.href = url;
      }
    } catch (err) {
      ventana?.close();
      onError((err as Error).message);
    }
  };

  const registrar = async (
    resultado: ResultadoConfirmacion,
    extra?: { motivo?: MotivoCancelacion; nota?: string },
  ) => {
    setEnviando(true);
    try {
      const detalle = await opsApi.confirmar(pedido.id, { resultado, ...extra });
      const estado = detalle.resumen.estadoConfirmacion;
      const mensajes: Record<string, string> = {
        CONFIRMADO: `Pedido ${pedido.numero} confirmado: ya aparece en Despacho.`,
        NO_CONTESTA: `Pedido ${pedido.numero}: volverá a la cola para un nuevo intento.`,
        SIN_CONFIRMAR: `Pedido ${pedido.numero}: se agotaron los intentos, no se despachará.`,
        CANCELADO: `Pedido ${pedido.numero} cancelado. Recuerda cancelarlo también en Dropi.`,
      };
      onResuelto(mensajes[estado] ?? `Pedido ${pedido.numero} actualizado.`);
    } catch (err) {
      onError((err as Error).message);
    } finally {
      setEnviando(false);
    }
  };

  return (
    <article
      className="rounded-2xl bg-nova-surface p-5 ring-1 ring-black/5"
      aria-labelledby={`pedido-${pedido.id}`}
    >
      <header className="flex flex-wrap items-start justify-between gap-2">
        <div>
          <h2 id={`pedido-${pedido.id}`} className="text-base font-bold">
            {pedido.numero} · {pedido.clienteNombre}
          </h2>
          <p className="text-xs text-nova-ink-muted">
            {formatFechaBogota(pedido.creadoEn)} · {pedido.ciudad ?? "Ciudad sin dato"}
            {pedido.intentosContacto > 0 && ` · ${pedido.intentosContacto} intento(s) sin respuesta`}
          </p>
        </div>
        <p className="text-lg font-bold">{formatCop(pedido.totalCop)}</p>
      </header>

      <ul className="mt-3 text-sm">
        {pedido.lineas.map((linea, i) => (
          <li key={i}>
            {linea.cantidad} × {linea.nombre}
          </li>
        ))}
      </ul>

      <p className="mt-2 text-xs text-nova-ink-muted">
        Origen:{" "}
        {pedido.anuncioId
          ? `anuncio ${pedido.anuncioNombre ?? pedido.anuncioId}`
          : "sin atribución"}
      </p>

      {pedido.revisionManual && (
        <p className="mt-3 rounded-xl bg-amber-50 px-3 py-2 text-sm text-amber-800">
          El teléfono no es un celular colombiano válido. Corrígelo en Shopify o contacta al cliente por otro medio.
        </p>
      )}

      <div className="mt-4 flex flex-wrap gap-2">
        <button
          type="button"
          onClick={abrirWhatsapp}
          disabled={!pedido.telefonoValido || enviando}
          className="rounded-full bg-[#0e7a3e] px-4 py-2 text-sm font-semibold text-white hover:bg-[#0b5f30] focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-nova-primary disabled:bg-neutral-400"
        >
          Abrir WhatsApp
        </button>
        <button
          type="button"
          onClick={() => registrar("CONFIRMADO")}
          disabled={enviando}
          className="rounded-full bg-nova-primary px-4 py-2 text-sm font-semibold text-white hover:bg-nova-primary-strong focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-nova-primary disabled:bg-neutral-400"
        >
          Confirmado
        </button>
        <button
          type="button"
          onClick={() => registrar("NO_CONTESTA")}
          disabled={enviando}
          className="rounded-full px-4 py-2 text-sm ring-1 ring-black/15 hover:bg-black/5 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-nova-primary disabled:opacity-50"
        >
          No contesta
        </button>
        <button
          type="button"
          onClick={() => setCancelando((v) => !v)}
          disabled={enviando}
          aria-expanded={cancelando}
          className="rounded-full px-4 py-2 text-sm text-red-700 ring-1 ring-red-200 hover:bg-red-50 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-red-600 disabled:opacity-50"
        >
          Cancelar pedido
        </button>
      </div>

      {cancelando && (
        <FormCancelar
          idPedido={pedido.id}
          enviando={enviando}
          onCancelar={(motivo, nota) => registrar("CANCELADO", { motivo, nota })}
        />
      )}
    </article>
  );
}

function FormCancelar({
  idPedido,
  enviando,
  onCancelar,
}: {
  idPedido: number;
  enviando: boolean;
  onCancelar: (motivo: MotivoCancelacion, nota?: string) => void;
}) {
  const [motivo, setMotivo] = useState<MotivoCancelacion | "">("");
  const [nota, setNota] = useState("");
  const [faltaMotivo, setFaltaMotivo] = useState(false);

  const enviar = (e: FormEvent) => {
    e.preventDefault();
    if (!motivo) {
      setFaltaMotivo(true);
      return;
    }
    onCancelar(motivo, nota.trim() || undefined);
  };

  return (
    <form onSubmit={enviar} className="mt-4 grid gap-3 rounded-xl bg-red-50/50 p-4 md:grid-cols-2" noValidate>
      <label className="text-sm font-medium">
        Motivo de cancelación
        <select
          value={motivo}
          onChange={(e) => {
            setMotivo(e.target.value as MotivoCancelacion);
            setFaltaMotivo(false);
          }}
          aria-invalid={faltaMotivo}
          aria-describedby={faltaMotivo ? `motivo-error-${idPedido}` : undefined}
          className="mt-1 w-full rounded-xl border border-black/10 bg-white px-3 py-2"
        >
          <option value="">Elige un motivo</option>
          {MOTIVOS_CANCELACION.map((m) => (
            <option key={m.valor} value={m.valor}>
              {m.etiqueta}
            </option>
          ))}
        </select>
      </label>
      <label className="text-sm font-medium">
        Nota (opcional)
        <input
          value={nota}
          maxLength={500}
          onChange={(e) => setNota(e.target.value)}
          className="mt-1 w-full rounded-xl border border-black/10 bg-white px-3 py-2"
        />
      </label>
      {faltaMotivo && (
        <p id={`motivo-error-${idPedido}`} role="alert" className="text-sm text-red-700 md:col-span-2">
          Elige el motivo para cancelar el pedido.
        </p>
      )}
      <div className="md:col-span-2">
        <button
          type="submit"
          disabled={enviando}
          className="rounded-full bg-red-700 px-4 py-2 text-sm font-semibold text-white hover:bg-red-800 disabled:bg-neutral-400"
        >
          Confirmar cancelación
        </button>
      </div>
    </form>
  );
}

function SincronizarShopify({ onListo }: { onListo: (mensaje: string) => void }) {
  const [desde, setDesde] = useState(fechaBogota(-1));
  const [hasta, setHasta] = useState(fechaBogota(0));
  const [enviando, setEnviando] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const sincronizar = async (e: FormEvent) => {
    e.preventDefault();
    setEnviando(true);
    setError(null);
    try {
      const r = await opsApi.sincronizar(desde, hasta);
      onListo(`Shopify: ${r.recibidos} pedidos revisados, ${r.nuevos} nuevos.`);
    } catch (err) {
      setError((err as Error).message);
    } finally {
      setEnviando(false);
    }
  };

  return (
    <form onSubmit={sincronizar} className="flex flex-wrap items-end gap-2 text-sm">
      <label className="font-medium">
        Desde
        <input
          type="date"
          value={desde}
          onChange={(e) => setDesde(e.target.value)}
          className="mt-1 block rounded-xl border border-black/10 bg-white px-3 py-1.5"
        />
      </label>
      <label className="font-medium">
        Hasta
        <input
          type="date"
          value={hasta}
          onChange={(e) => setHasta(e.target.value)}
          className="mt-1 block rounded-xl border border-black/10 bg-white px-3 py-1.5"
        />
      </label>
      <button
        type="submit"
        disabled={enviando}
        className="rounded-full px-4 py-2 ring-1 ring-black/15 hover:bg-black/5 disabled:opacity-50"
      >
        {enviando ? "Sincronizando…" : "Sincronizar con Shopify"}
      </button>
      {error && (
        <p role="alert" className="w-full text-red-700">
          {error}
        </p>
      )}
    </form>
  );
}
