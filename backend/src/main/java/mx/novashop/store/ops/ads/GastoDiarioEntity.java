package mx.novashop.store.ops.ads;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;

/** Gasto de un anuncio en un día; único por (fecha, anuncio): reimportar reemplaza (FR-015). */
@Entity
@Table(name = "gasto_diario")
public class GastoDiarioEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private LocalDate fecha;

    @Column(name = "anuncio_id", nullable = false, length = 40)
    private String anuncioId;

    @Column(name = "gasto_cop", nullable = false)
    private Long gastoCop;

    private Long impresiones;

    private Long clics;

    @Column(name = "importacion_id")
    private Long importacionId;

    protected GastoDiarioEntity() {
    }

    public GastoDiarioEntity(LocalDate fecha, String anuncioId) {
        this.fecha = fecha;
        this.anuncioId = anuncioId;
    }

    public void reemplazar(long gastoCop, Long impresiones, Long clics, Long importacionId) {
        this.gastoCop = gastoCop;
        this.impresiones = impresiones;
        this.clics = clics;
        this.importacionId = importacionId;
    }

    public Long getId() {
        return id;
    }

    public LocalDate getFecha() {
        return fecha;
    }

    public String getAnuncioId() {
        return anuncioId;
    }

    public Long getGastoCop() {
        return gastoCop;
    }

    public Long getImpresiones() {
        return impresiones;
    }

    public Long getClics() {
        return clics;
    }

    public Long getImportacionId() {
        return importacionId;
    }
}
