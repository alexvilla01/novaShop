package mx.novashop.store.ops.pedido.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;

/** Historial de cambios de confirmación con usuario y fecha (FR-009). */
@Entity
@Table(name = "evento_confirmacion")
public class EventoConfirmacionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "pedido_id", nullable = false)
    private Long pedidoId;

    @Enumerated(EnumType.STRING)
    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private ResultadoConfirmacion resultado;

    @Enumerated(EnumType.STRING)
    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.VARCHAR)
    @Column(length = 30)
    private MotivoCancelacion motivo;

    @Column(length = 500)
    private String nota;

    @Column(nullable = false, length = 60)
    private String usuario;

    @Column(name = "creado_en", nullable = false)
    private OffsetDateTime creadoEn;

    public EventoConfirmacionEntity() {
    }

    public EventoConfirmacionEntity(
        Long pedidoId,
        ResultadoConfirmacion resultado,
        MotivoCancelacion motivo,
        String nota,
        String usuario,
        OffsetDateTime creadoEn
    ) {
        this.pedidoId = pedidoId;
        this.resultado = resultado;
        this.motivo = motivo;
        this.nota = nota;
        this.usuario = usuario;
        this.creadoEn = creadoEn;
    }

    public Long getId() {
        return id;
    }

    public Long getPedidoId() {
        return pedidoId;
    }

    public ResultadoConfirmacion getResultado() {
        return resultado;
    }

    public MotivoCancelacion getMotivo() {
        return motivo;
    }

    public String getNota() {
        return nota;
    }

    public String getUsuario() {
        return usuario;
    }

    public OffsetDateTime getCreadoEn() {
        return creadoEn;
    }
}
