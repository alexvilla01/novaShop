package mx.novashop.store.ops.logistica;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import mx.novashop.store.ops.pedido.domain.EstadoLogistico;
import mx.novashop.store.ops.shared.OpsProperties;
import mx.novashop.store.ops.shared.TextoNormalizado;

/**
 * Traduce el estado de Dropi al estado logístico del panel (research R-006). La tabla por defecto es
 * provisional hasta verificar un export real (T005); {@code novashop.ops.dropi.estados} la amplía o
 * reemplaza entradas. Un texto sin equivalencia queda "Sin mapear" y se reporta.
 */
public final class EstadoDropiMapper {

    private static final Map<String, EstadoLogistico> POR_DEFECTO = new LinkedHashMap<>();

    static {
        put(EstadoLogistico.SIN_DESPACHAR, "pendiente", "pendiente confirmacion", "por despachar", "en espera");
        put(EstadoLogistico.DESPACHADO, "guia generada", "despachado", "despachada", "preparado para transportadora",
            "listo para recoger", "recogido por transportadora", "en bodega transportadora", "admitido");
        put(EstadoLogistico.EN_TRANSITO, "en transito", "en reparto", "en ruta", "en camino", "en distribucion",
            "en terminal", "en ciudad destino", "reparto");
        put(EstadoLogistico.NOVEDAD, "novedad", "con novedad", "novedad solucionada", "en novedad", "reclamo en oficina");
        put(EstadoLogistico.ENTREGADO, "entregado", "entregada", "entregado al cliente");
        put(EstadoLogistico.DEVUELTO, "devuelto", "devolucion", "en devolucion", "devolucion entregada",
            "devuelto al remitente", "rechazado");
    }

    private static void put(EstadoLogistico estado, String... textos) {
        for (String t : textos) {
            POR_DEFECTO.put(t, estado);
        }
    }

    private final Map<String, EstadoLogistico> tabla;

    public EstadoDropiMapper(OpsProperties.Dropi config) {
        Map<String, EstadoLogistico> mapa = new LinkedHashMap<>(POR_DEFECTO);
        String extra = config == null ? null : config.estados();
        if (extra != null && !extra.isBlank()) {
            for (String par : extra.split(";")) {
                if (par.isBlank()) {
                    continue;
                }
                String[] kv = par.split("=", 2);
                if (kv.length != 2) {
                    throw new IllegalArgumentException("NS_DROPI_ESTADOS mal formado: " + par);
                }
                mapa.put(TextoNormalizado.normalizar(kv[0]), EstadoLogistico.valueOf(kv[1].trim().toUpperCase()));
            }
        }
        this.tabla = mapa;
    }

    public Optional<EstadoLogistico> mapear(String textoDropi) {
        return Optional.ofNullable(tabla.get(TextoNormalizado.normalizar(textoDropi)));
    }
}
