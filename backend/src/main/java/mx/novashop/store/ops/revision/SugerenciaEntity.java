package mx.novashop.store.ops.revision;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

/** Sugerencia de la revisión diaria para un anuncio (data-model.md "sugerencia"). */
@Entity
@Table(name = "sugerencia")
public class SugerenciaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private LocalDate fecha;

    @Column(name = "anuncio_id", nullable = false, length = 40)
    private String anuncioId;

    @Enumerated(EnumType.STRING)
    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private TipoSugerencia tipo;

    @Column(name = "gasto_cop", nullable = false)
    private Long gastoCop;

    @Column(nullable = false)
    private Integer pedidos;

    @Column(nullable = false)
    private Integer confirmados;

    @Column(nullable = false)
    private Integer entregados;

    @Column(nullable = false)
    private Integer devueltos;

    @Column(name = "en_curso", nullable = false)
    private Integer enCurso;

    @Column(name = "ingreso_entregado_cop", nullable = false)
    private Long ingresoEntregadoCop;

    @Column(name = "roas_real", precision = 8, scale = 2)
    private BigDecimal roasReal;

    @Column(name = "roas_estimado", precision = 8, scale = 2)
    private BigDecimal roasEstimado;

    @Column(name = "cpa_entregado_cop")
    private Long cpaEntregadoCop;

    @Column(nullable = false, length = 500)
    private String motivo;

    @Enumerated(EnumType.STRING)
    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.VARCHAR)
    @Column(nullable = false, length = 12)
    private Decision decision = Decision.PENDIENTE;

    @Column(name = "decidido_por", length = 60)
    private String decididoPor;

    @Column(name = "decidido_en")
    private OffsetDateTime decididoEn;

    @Column(name = "generada_en")
    private OffsetDateTime generadaEn;

    protected SugerenciaEntity() {
    }

    public SugerenciaEntity(LocalDate fecha, String anuncioId) {
        this.fecha = fecha;
        this.anuncioId = anuncioId;
    }

    /** Datos calculados de la sugerencia. */
    public record Calculo(
        TipoSugerencia tipo,
        long gastoCop,
        int pedidos,
        int confirmados,
        int entregados,
        int devueltos,
        int enCurso,
        long ingresoEntregadoCop,
        BigDecimal roasReal,
        BigDecimal roasEstimado,
        Long cpaEntregadoCop,
        String motivo
    ) {
    }

    public void aplicar(Calculo c, OffsetDateTime ahora) {
        this.tipo = c.tipo();
        this.gastoCop = c.gastoCop();
        this.pedidos = c.pedidos();
        this.confirmados = c.confirmados();
        this.entregados = c.entregados();
        this.devueltos = c.devueltos();
        this.enCurso = c.enCurso();
        this.ingresoEntregadoCop = c.ingresoEntregadoCop();
        this.roasReal = c.roasReal();
        this.roasEstimado = c.roasEstimado();
        this.cpaEntregadoCop = c.cpaEntregadoCop();
        this.motivo = c.motivo().length() > 500 ? c.motivo().substring(0, 500) : c.motivo();
        this.generadaEn = ahora;
    }

    public void decidir(Decision decision, String usuario, OffsetDateTime ahora) {
        this.decision = decision;
        this.decididoPor = usuario;
        this.decididoEn = ahora;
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

    public TipoSugerencia getTipo() {
        return tipo;
    }

    public Long getGastoCop() {
        return gastoCop;
    }

    public Integer getPedidos() {
        return pedidos;
    }

    public Integer getConfirmados() {
        return confirmados;
    }

    public Integer getEntregados() {
        return entregados;
    }

    public Integer getDevueltos() {
        return devueltos;
    }

    public Integer getEnCurso() {
        return enCurso;
    }

    public Long getIngresoEntregadoCop() {
        return ingresoEntregadoCop;
    }

    public BigDecimal getRoasReal() {
        return roasReal;
    }

    public BigDecimal getRoasEstimado() {
        return roasEstimado;
    }

    public Long getCpaEntregadoCop() {
        return cpaEntregadoCop;
    }

    public String getMotivo() {
        return motivo;
    }

    public Decision getDecision() {
        return decision;
    }

    public String getDecididoPor() {
        return decididoPor;
    }

    public OffsetDateTime getDecididoEn() {
        return decididoEn;
    }

    public OffsetDateTime getGeneradaEn() {
        return generadaEn;
    }
}
