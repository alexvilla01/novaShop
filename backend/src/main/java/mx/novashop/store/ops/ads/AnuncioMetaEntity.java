package mx.novashop.store.ops.ads;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;

/** Anuncio de Meta conocido por el panel; nombres actualizados con cada importación (FR-016). */
@Entity
@Table(name = "anuncio_meta")
public class AnuncioMetaEntity {

    @Id
    @Column(name = "anuncio_id", length = 40)
    private String anuncioId;

    @Column(nullable = false, length = 255)
    private String nombre;

    @Column(name = "conjunto_id", length = 40)
    private String conjuntoId;

    @Column(name = "campana_id", length = 40)
    private String campanaId;

    @Column(name = "campana_nombre", length = 255)
    private String campanaNombre;

    @Column(name = "actualizado_en", nullable = false)
    private OffsetDateTime actualizadoEn;

    protected AnuncioMetaEntity() {
    }

    public AnuncioMetaEntity(String anuncioId) {
        this.anuncioId = anuncioId;
    }

    /** Actualiza con los datos de la importación; un valor vacío no borra el que ya había. */
    public void actualizar(String nombre, String conjuntoId, String campanaId, String campanaNombre,
                           OffsetDateTime ahora) {
        if (nombre != null) {
            this.nombre = nombre;
        } else if (this.nombre == null) {
            this.nombre = anuncioId;
        }
        if (conjuntoId != null) {
            this.conjuntoId = conjuntoId;
        }
        if (campanaId != null) {
            this.campanaId = campanaId;
        }
        if (campanaNombre != null) {
            this.campanaNombre = campanaNombre;
        }
        this.actualizadoEn = ahora;
    }

    public String getAnuncioId() {
        return anuncioId;
    }

    public String getNombre() {
        return nombre;
    }

    public String getConjuntoId() {
        return conjuntoId;
    }

    public String getCampanaId() {
        return campanaId;
    }

    public String getCampanaNombre() {
        return campanaNombre;
    }
}
