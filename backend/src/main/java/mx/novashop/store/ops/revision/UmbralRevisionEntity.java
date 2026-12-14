package mx.novashop.store.ops.revision;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * Umbrales de la revisión diaria (FR-021). Fila única (id = 1). {@code tasaEntregaEsperada} es un
 * porcentaje 0–100; null = usar la tasa de entrega de los últimos 30 días.
 */
@Entity
@Table(name = "umbral_revision")
public class UmbralRevisionEntity {

    public static final long ID = 1L;

    @Id
    private Long id;

    @Column(name = "roas_minimo", nullable = false, precision = 6, scale = 2)
    private BigDecimal roasMinimo;

    @Column(name = "roas_escalar", nullable = false, precision = 6, scale = 2)
    private BigDecimal roasEscalar;

    @Column(name = "cpa_maximo_cop")
    private Long cpaMaximoCop;

    @Column(name = "gasto_minimo_cop", nullable = false)
    private Long gastoMinimoCop;

    @Column(name = "ventana_dias", nullable = false)
    private Integer ventanaDias;

    @Column(name = "tasa_entrega_esperada", precision = 5, scale = 2)
    private BigDecimal tasaEntregaEsperada;

    @Column(name = "actualizado_por", length = 60)
    private String actualizadoPor;

    @Column(name = "actualizado_en")
    private OffsetDateTime actualizadoEn;

    protected UmbralRevisionEntity() {
    }

    public void actualizar(BigDecimal roasMinimo, BigDecimal roasEscalar, Long cpaMaximoCop, long gastoMinimoCop,
                           int ventanaDias, BigDecimal tasaEntregaEsperada, String usuario, OffsetDateTime ahora) {
        this.roasMinimo = roasMinimo;
        this.roasEscalar = roasEscalar;
        this.cpaMaximoCop = cpaMaximoCop;
        this.gastoMinimoCop = gastoMinimoCop;
        this.ventanaDias = ventanaDias;
        this.tasaEntregaEsperada = tasaEntregaEsperada;
        this.actualizadoPor = usuario;
        this.actualizadoEn = ahora;
    }

    public BigDecimal getRoasMinimo() {
        return roasMinimo;
    }

    public BigDecimal getRoasEscalar() {
        return roasEscalar;
    }

    public Long getCpaMaximoCop() {
        return cpaMaximoCop;
    }

    public Long getGastoMinimoCop() {
        return gastoMinimoCop;
    }

    public Integer getVentanaDias() {
        return ventanaDias;
    }

    public BigDecimal getTasaEntregaEsperada() {
        return tasaEntregaEsperada;
    }

    public String getActualizadoPor() {
        return actualizadoPor;
    }

    public OffsetDateTime getActualizadoEn() {
        return actualizadoEn;
    }
}
