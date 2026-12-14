package mx.novashop.store.ops.costos;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

/** Comisión y fletes por defecto vigentes desde una fecha (FR-013, data-model.md "parametros_costo"). */
@Entity
@Table(name = "parametros_costo")
public class ParametrosCostoEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "vigente_desde", nullable = false, unique = true)
    private LocalDate vigenteDesde;

    @Column(name = "comision_recaudo_pct", nullable = false, precision = 5, scale = 2)
    private BigDecimal comisionRecaudoPct;

    @Column(name = "comision_minima_cop", nullable = false)
    private Long comisionMinimaCop;

    @Column(name = "flete_defecto_cop", nullable = false)
    private Long fleteDefectoCop;

    @Column(name = "flete_devolucion_defecto_cop", nullable = false)
    private Long fleteDevolucionDefectoCop;

    protected ParametrosCostoEntity() {
    }

    public ParametrosCostoEntity(LocalDate vigenteDesde, BigDecimal comisionRecaudoPct, long comisionMinimaCop,
                                 long fleteDefectoCop, long fleteDevolucionDefectoCop) {
        this.vigenteDesde = vigenteDesde;
        this.comisionRecaudoPct = comisionRecaudoPct;
        this.comisionMinimaCop = comisionMinimaCop;
        this.fleteDefectoCop = fleteDefectoCop;
        this.fleteDevolucionDefectoCop = fleteDevolucionDefectoCop;
    }

    /** Comisión de recaudo: porcentaje del total, redondeado a peso, con mínimo. */
    public long comision(long totalCop) {
        long porcentaje = comisionRecaudoPct.multiply(BigDecimal.valueOf(totalCop))
            .divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP)
            .longValueExact();
        return Math.max(porcentaje, comisionMinimaCop);
    }

    public Long getId() {
        return id;
    }

    public LocalDate getVigenteDesde() {
        return vigenteDesde;
    }

    public BigDecimal getComisionRecaudoPct() {
        return comisionRecaudoPct;
    }

    public Long getComisionMinimaCop() {
        return comisionMinimaCop;
    }

    public Long getFleteDefectoCop() {
        return fleteDefectoCop;
    }

    public Long getFleteDevolucionDefectoCop() {
        return fleteDevolucionDefectoCop;
    }
}
