package mx.novashop.store.ops.pedido.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

/** Pedido de cualquiera de los dos canales (data-model.md "pedido"). */
@Entity
@Table(name = "pedido")
public class PedidoEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.VARCHAR)
    @Column(nullable = false, length = 16)
    private Canal canal;

    @Column(name = "externo_id", nullable = false, length = 40)
    private String externoId;

    @Column(nullable = false, length = 20)
    private String numero;

    @Column(name = "creado_en", nullable = false)
    private OffsetDateTime creadoEn;

    @Column(name = "cliente_nombre", nullable = false, length = 140)
    private String clienteNombre;

    @Column(name = "cliente_telefono", length = 20)
    private String clienteTelefono;

    @Column(name = "telefono_original", length = 40)
    private String telefonoOriginal;

    @Column(length = 80)
    private String ciudad;

    @Column(length = 80)
    private String departamento;

    @Column(length = 300)
    private String direccion;

    @Column(name = "total_cop", nullable = false)
    private Long totalCop;

    @Column(name = "contra_entrega", nullable = false)
    private boolean contraEntrega;

    @Column(name = "utm_source", length = 80)
    private String utmSource;

    @Column(name = "utm_medium", length = 80)
    private String utmMedium;

    @Column(name = "campana_id", length = 40)
    private String campanaId;

    @Column(name = "conjunto_id", length = 40)
    private String conjuntoId;

    @Column(name = "anuncio_id", length = 40)
    private String anuncioId;

    @Column(length = 255)
    private String fbclid;

    @Enumerated(EnumType.STRING)
    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.VARCHAR)
    @Column(name = "estado_confirmacion", nullable = false, length = 20)
    private EstadoConfirmacion estadoConfirmacion;

    @Column(name = "intentos_contacto", nullable = false)
    private Integer intentosContacto = 0;

    @Column(name = "proximo_reintento")
    private OffsetDateTime proximoReintento;

    @Enumerated(EnumType.STRING)
    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.VARCHAR)
    @Column(name = "motivo_cancelacion", length = 30)
    private MotivoCancelacion motivoCancelacion;

    @Enumerated(EnumType.STRING)
    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.VARCHAR)
    @Column(name = "estado_logistico", nullable = false, length = 20)
    private EstadoLogistico estadoLogistico = EstadoLogistico.SIN_DESPACHAR;

    @Column(length = 60)
    private String guia;

    @Column(name = "flete_cop")
    private Long fleteCop;

    @Column(name = "flete_devolucion_cop")
    private Long fleteDevolucionCop;

    @Column(name = "comision_cop", nullable = false)
    private Long comisionCop = 0L;

    @Column(name = "revision_manual", nullable = false)
    private boolean revisionManual;

    @Column(name = "actualizado_en", nullable = false)
    private OffsetDateTime actualizadoEn;

    @OneToMany(mappedBy = "pedido", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("posicion ASC")
    private List<PedidoLineaEntity> lineas = new ArrayList<>();

    // ---------- transiciones de confirmación (data-model.md) ----------

    public void confirmar() {
        estadoConfirmacion = EstadoConfirmacion.CONFIRMADO;
        proximoReintento = null;
        motivoCancelacion = null;
    }

    /** Registra un intento fallido; devuelve true si se agotaron los intentos. */
    public boolean noContesta(OffsetDateTime ahora, int maxIntentos, int reintentoHoras) {
        intentosContacto = intentosContacto + 1;
        if (intentosContacto >= maxIntentos) {
            estadoConfirmacion = EstadoConfirmacion.SIN_CONFIRMAR;
            proximoReintento = null;
            return true;
        }
        estadoConfirmacion = EstadoConfirmacion.NO_CONTESTA;
        proximoReintento = ahora.plusHours(reintentoHoras);
        return false;
    }

    public void cancelar(MotivoCancelacion motivo) {
        estadoConfirmacion = EstadoConfirmacion.CANCELADO;
        motivoCancelacion = motivo;
        proximoReintento = null;
    }

    public void reabrir() {
        estadoConfirmacion = EstadoConfirmacion.PENDIENTE;
        proximoReintento = null;
    }

    /** Admite registrar un resultado de confirmación (aún no despachado ni cerrado). */
    public boolean admiteConfirmacion() {
        boolean estadoAbierto = estadoConfirmacion == EstadoConfirmacion.PENDIENTE
            || estadoConfirmacion == EstadoConfirmacion.NO_CONTESTA
            || estadoConfirmacion == EstadoConfirmacion.CONFIRMADO;
        return estadoAbierto && estadoLogistico == EstadoLogistico.SIN_DESPACHAR;
    }

    public void reemplazarLineas(List<PedidoLineaEntity> nuevas) {
        lineas.clear();
        int posicion = 0;
        for (PedidoLineaEntity linea : nuevas) {
            linea.setPedido(this);
            linea.setPosicion(posicion++);
            lineas.add(linea);
        }
    }

    // ---------- getters / setters ----------

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Canal getCanal() {
        return canal;
    }

    public void setCanal(Canal canal) {
        this.canal = canal;
    }

    public String getExternoId() {
        return externoId;
    }

    public void setExternoId(String externoId) {
        this.externoId = externoId;
    }

    public String getNumero() {
        return numero;
    }

    public void setNumero(String numero) {
        this.numero = numero;
    }

    public OffsetDateTime getCreadoEn() {
        return creadoEn;
    }

    public void setCreadoEn(OffsetDateTime creadoEn) {
        this.creadoEn = creadoEn;
    }

    public String getClienteNombre() {
        return clienteNombre;
    }

    public void setClienteNombre(String clienteNombre) {
        this.clienteNombre = clienteNombre;
    }

    public String getClienteTelefono() {
        return clienteTelefono;
    }

    public void setClienteTelefono(String clienteTelefono) {
        this.clienteTelefono = clienteTelefono;
    }

    public String getTelefonoOriginal() {
        return telefonoOriginal;
    }

    public void setTelefonoOriginal(String telefonoOriginal) {
        this.telefonoOriginal = telefonoOriginal;
    }

    public String getCiudad() {
        return ciudad;
    }

    public void setCiudad(String ciudad) {
        this.ciudad = ciudad;
    }

    public String getDepartamento() {
        return departamento;
    }

    public void setDepartamento(String departamento) {
        this.departamento = departamento;
    }

    public String getDireccion() {
        return direccion;
    }

    public void setDireccion(String direccion) {
        this.direccion = direccion;
    }

    public Long getTotalCop() {
        return totalCop;
    }

    public void setTotalCop(Long totalCop) {
        this.totalCop = totalCop;
    }

    public boolean isContraEntrega() {
        return contraEntrega;
    }

    public void setContraEntrega(boolean contraEntrega) {
        this.contraEntrega = contraEntrega;
    }

    public String getUtmSource() {
        return utmSource;
    }

    public void setUtmSource(String utmSource) {
        this.utmSource = utmSource;
    }

    public String getUtmMedium() {
        return utmMedium;
    }

    public void setUtmMedium(String utmMedium) {
        this.utmMedium = utmMedium;
    }

    public String getCampanaId() {
        return campanaId;
    }

    public void setCampanaId(String campanaId) {
        this.campanaId = campanaId;
    }

    public String getConjuntoId() {
        return conjuntoId;
    }

    public void setConjuntoId(String conjuntoId) {
        this.conjuntoId = conjuntoId;
    }

    public String getAnuncioId() {
        return anuncioId;
    }

    public void setAnuncioId(String anuncioId) {
        this.anuncioId = anuncioId;
    }

    public String getFbclid() {
        return fbclid;
    }

    public void setFbclid(String fbclid) {
        this.fbclid = fbclid;
    }

    public EstadoConfirmacion getEstadoConfirmacion() {
        return estadoConfirmacion;
    }

    public void setEstadoConfirmacion(EstadoConfirmacion estadoConfirmacion) {
        this.estadoConfirmacion = estadoConfirmacion;
    }

    public Integer getIntentosContacto() {
        return intentosContacto;
    }

    public void setIntentosContacto(Integer intentosContacto) {
        this.intentosContacto = intentosContacto;
    }

    public OffsetDateTime getProximoReintento() {
        return proximoReintento;
    }

    public void setProximoReintento(OffsetDateTime proximoReintento) {
        this.proximoReintento = proximoReintento;
    }

    public MotivoCancelacion getMotivoCancelacion() {
        return motivoCancelacion;
    }

    public EstadoLogistico getEstadoLogistico() {
        return estadoLogistico;
    }

    public void setEstadoLogistico(EstadoLogistico estadoLogistico) {
        this.estadoLogistico = estadoLogistico;
    }

    public String getGuia() {
        return guia;
    }

    public void setGuia(String guia) {
        this.guia = guia;
    }

    public Long getFleteCop() {
        return fleteCop;
    }

    public void setFleteCop(Long fleteCop) {
        this.fleteCop = fleteCop;
    }

    public Long getFleteDevolucionCop() {
        return fleteDevolucionCop;
    }

    public void setFleteDevolucionCop(Long fleteDevolucionCop) {
        this.fleteDevolucionCop = fleteDevolucionCop;
    }

    public Long getComisionCop() {
        return comisionCop;
    }

    public void setComisionCop(Long comisionCop) {
        this.comisionCop = comisionCop;
    }

    public boolean isRevisionManual() {
        return revisionManual;
    }

    public void setRevisionManual(boolean revisionManual) {
        this.revisionManual = revisionManual;
    }

    public OffsetDateTime getActualizadoEn() {
        return actualizadoEn;
    }

    public void setActualizadoEn(OffsetDateTime actualizadoEn) {
        this.actualizadoEn = actualizadoEn;
    }

    public List<PedidoLineaEntity> getLineas() {
        return lineas;
    }
}
