package mx.novashop.store.ops.reporte;

import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Lectura del gasto publicitario diario por anuncio (tablas {@code gasto_diario} y
 * {@code anuncio_meta}). Las cargas llegan con la importación de Meta (US4); sin cargas el
 * reporte muestra gasto 0 y lo advierte.
 */
@Component
public class GastoConsulta {

    /** Gasto de un anuncio en un día, con los nombres conocidos del anuncio y su campaña. */
    public record GastoAnuncio(
        LocalDate fecha,
        String anuncioId,
        String anuncioNombre,
        String campanaId,
        String campanaNombre,
        long gastoCop
    ) {
    }

    /** Nombres conocidos de un anuncio (puede no tener gasto en el rango). */
    public record AnuncioConocido(String anuncioId, String nombre, String campanaId, String campanaNombre) {
    }

    private final JdbcClient jdbc;

    public GastoConsulta(JdbcTemplate jdbcTemplate) {
        this.jdbc = JdbcClient.create(jdbcTemplate);
    }

    public List<GastoAnuncio> entre(LocalDate desde, LocalDate hasta) {
        return jdbc.sql("""
                SELECT g.fecha, g.anuncio_id, a.nombre, a.campana_id, a.campana_nombre, g.gasto_cop
                FROM gasto_diario g
                JOIN anuncio_meta a ON a.anuncio_id = g.anuncio_id
                WHERE g.fecha >= :desde AND g.fecha <= :hasta
                ORDER BY g.fecha, g.anuncio_id
                """)
            .param("desde", desde)
            .param("hasta", hasta)
            .query((rs, i) -> new GastoAnuncio(
                rs.getObject(1, LocalDate.class),
                rs.getString(2),
                rs.getString(3),
                rs.getString(4),
                rs.getString(5),
                rs.getLong(6)))
            .list();
    }

    public List<AnuncioConocido> anuncios() {
        return jdbc.sql("SELECT anuncio_id, nombre, campana_id, campana_nombre FROM anuncio_meta")
            .query((rs, i) -> new AnuncioConocido(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4)))
            .list();
    }
}
