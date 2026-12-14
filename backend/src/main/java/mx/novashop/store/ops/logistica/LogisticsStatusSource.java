package mx.novashop.store.ops.logistica;

import java.util.List;

/**
 * Puerto de origen de estados logísticos (research R-006). Hoy lo implementa el archivo exportado de
 * Dropi; si Dropi ofrece una integración oficial, otro adaptador produce las mismas filas.
 */
public interface LogisticsStatusSource {

    List<FilaLogistica> leer(String contenido);
}
