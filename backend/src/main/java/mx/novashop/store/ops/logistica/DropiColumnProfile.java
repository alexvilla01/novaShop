package mx.novashop.store.ops.logistica;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import mx.novashop.store.ops.shared.OpsProperties;
import mx.novashop.store.ops.shared.TextoNormalizado;
import mx.novashop.store.shared.InvalidRequestException;

/**
 * Columnas del archivo exportado de Dropi (research R-006). Los alias por defecto son provisionales
 * hasta verificar un export real (tarea T005); se amplían con {@code novashop.ops.dropi.columnas}.
 */
public final class DropiColumnProfile {

    /** Campo del panel que se busca en el archivo. */
    public enum Campo {
        NUMERO("numero"),
        GUIA("guia"),
        ESTADO("estado"),
        FLETE("flete"),
        FLETE_DEVOLUCION("fleteDevolucion"),
        TELEFONO("telefono"),
        FECHA("fecha");

        private final String clave;

        Campo(String clave) {
            this.clave = clave;
        }

        static Campo deClave(String clave) {
            for (Campo c : values()) {
                if (c.clave.equalsIgnoreCase(clave.trim())) {
                    return c;
                }
            }
            throw new IllegalArgumentException("Campo de Dropi desconocido en NS_DROPI_COLUMNAS: " + clave);
        }
    }

    private static final Map<Campo, List<String>> POR_DEFECTO = new EnumMap<>(Map.of(
        Campo.NUMERO, List.of("numero de pedido tienda", "numero pedido tienda", "pedido tienda", "orden tienda",
            "id orden tienda", "numero de orden", "numero orden", "order number", "numero de pedido", "pedido"),
        Campo.GUIA, List.of("numero de guia", "numero guia", "guia", "tracking"),
        Campo.ESTADO, List.of("estado de la guia", "estado guia", "estado del pedido", "estado", "estatus"),
        Campo.FLETE, List.of("valor flete", "precio flete", "costo flete", "flete", "costo de envio", "valor envio"),
        Campo.FLETE_DEVOLUCION, List.of("valor flete devolucion", "flete devolucion", "costo devolucion",
            "valor devolucion"),
        Campo.TELEFONO, List.of("telefono cliente", "telefono", "celular", "celular cliente"),
        Campo.FECHA, List.of("fecha de creacion", "fecha creacion", "fecha pedido", "fecha")
    ));

    private final Map<Campo, List<String>> alias;

    public DropiColumnProfile(OpsProperties.Dropi config) {
        Map<Campo, List<String>> mapa = new EnumMap<>(Campo.class);
        for (Campo c : Campo.values()) {
            mapa.put(c, new ArrayList<>());
        }
        String extra = config == null ? null : config.columnas();
        if (extra != null && !extra.isBlank()) {
            for (String par : extra.split(";")) {
                if (par.isBlank()) {
                    continue;
                }
                String[] kv = par.split("=", 2);
                if (kv.length != 2) {
                    throw new IllegalArgumentException("NS_DROPI_COLUMNAS mal formado: " + par);
                }
                Campo campo = Campo.deClave(kv[0]);
                for (String a : kv[1].split("\\|")) {
                    String n = TextoNormalizado.normalizar(a);
                    if (!n.isEmpty()) {
                        mapa.get(campo).add(n);
                    }
                }
            }
        }
        POR_DEFECTO.forEach((campo, lista) -> mapa.get(campo).addAll(lista));
        this.alias = mapa;
    }

    /**
     * Asigna a cada campo el primer encabezado que coincide con uno de sus alias (en orden de
     * prioridad). Exige la columna de estado y al menos número de pedido o teléfono + fecha.
     */
    public Map<Campo, String> resolver(List<String> encabezados) {
        Map<Campo, String> resultado = new EnumMap<>(Campo.class);
        List<String> usados = new ArrayList<>();
        for (Campo campo : Campo.values()) {
            for (String a : alias.get(campo)) {
                if (encabezados.contains(a) && !usados.contains(a)) {
                    resultado.put(campo, a);
                    usados.add(a);
                    break;
                }
            }
        }
        boolean identifica = resultado.containsKey(Campo.NUMERO)
            || (resultado.containsKey(Campo.TELEFONO) && resultado.containsKey(Campo.FECHA));
        if (!resultado.containsKey(Campo.ESTADO) || !identifica) {
            throw new InvalidRequestException("No se reconocen las columnas del archivo de Dropi. Se espera: "
                + esperadas() + ". Si tu export usa otros nombres, configúralos en NS_DROPI_COLUMNAS.");
        }
        return resultado;
    }

    private String esperadas() {
        Map<String, String> ejemplos = new LinkedHashMap<>();
        ejemplos.put("estado", alias.get(Campo.ESTADO).get(0));
        ejemplos.put("número de pedido", alias.get(Campo.NUMERO).get(0));
        ejemplos.put("o teléfono + fecha", alias.get(Campo.TELEFONO).get(0) + " + " + alias.get(Campo.FECHA).get(0));
        ejemplos.put("opcionales", String.join(", ", alias.get(Campo.GUIA).get(0), alias.get(Campo.FLETE).get(0),
            alias.get(Campo.FLETE_DEVOLUCION).get(0)));
        return ejemplos.entrySet().stream()
            .map(e -> e.getKey().toLowerCase(Locale.ROOT) + " (\"" + e.getValue() + "\")")
            .collect(Collectors.joining("; "));
    }
}
