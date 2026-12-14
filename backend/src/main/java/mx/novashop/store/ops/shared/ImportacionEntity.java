package mx.novashop.store.ops.shared;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;

/** Registro de cada archivo importado (Dropi o Meta) con su resumen (data-model.md "importacion"). */
@Entity
@Table(name = "importacion")
public class ImportacionEntity {

    public static final int MAX_DETALLE = 20_000;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 10)
    private String tipo;

    @Column(name = "archivo_nombre", nullable = false, length = 200)
    private String archivoNombre;

    @Column(name = "archivo_sha256", nullable = false, length = 64)
    private String archivoSha256;

    @Column(nullable = false, length = 60)
    private String usuario;

    @Column(name = "creado_en", nullable = false)
    private OffsetDateTime creadoEn;

    @Column(name = "filas_total", nullable = false)
    private int filasTotal;

    @Column(name = "filas_ok", nullable = false)
    private int filasOk;

    @Column(name = "filas_sin_coincidencia", nullable = false)
    private int filasSinCoincidencia;

    @Column(name = "filas_error", nullable = false)
    private int filasError;

    @Column(length = MAX_DETALLE)
    private String detalle;

    protected ImportacionEntity() {
    }

    public ImportacionEntity(TipoImportacion tipo, String archivoNombre, String archivoSha256, String usuario,
                             OffsetDateTime creadoEn) {
        this.tipo = tipo.name();
        this.archivoNombre = archivoNombre;
        this.archivoSha256 = archivoSha256;
        this.usuario = usuario;
        this.creadoEn = creadoEn;
    }

    public void resumen(int total, int ok, int sinCoincidencia, int error, String detalle) {
        this.filasTotal = total;
        this.filasOk = ok;
        this.filasSinCoincidencia = sinCoincidencia;
        this.filasError = error;
        this.detalle = detalle == null || detalle.length() <= MAX_DETALLE ? detalle : detalle.substring(0, MAX_DETALLE);
    }

    public Long getId() {
        return id;
    }

    public TipoImportacion getTipo() {
        return TipoImportacion.valueOf(tipo);
    }

    public String getArchivoNombre() {
        return archivoNombre;
    }

    public String getArchivoSha256() {
        return archivoSha256;
    }

    public String getUsuario() {
        return usuario;
    }

    public OffsetDateTime getCreadoEn() {
        return creadoEn;
    }

    public int getFilasTotal() {
        return filasTotal;
    }

    public int getFilasOk() {
        return filasOk;
    }

    public int getFilasSinCoincidencia() {
        return filasSinCoincidencia;
    }

    public int getFilasError() {
        return filasError;
    }

    public String getDetalle() {
        return detalle;
    }
}
