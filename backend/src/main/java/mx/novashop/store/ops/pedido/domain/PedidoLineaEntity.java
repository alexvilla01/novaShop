package mx.novashop.store.ops.pedido.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Línea de producto del pedido, con precio y costo congelados (FR-014). */
@Entity
@Table(name = "pedido_linea")
public class PedidoLineaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "pedido_id", nullable = false)
    private PedidoEntity pedido;

    @Column(length = 60)
    private String sku;

    @Column(name = "producto_costo_id")
    private Long productoCostoId;

    @Column(nullable = false, length = 200)
    private String nombre;

    @Column(nullable = false)
    private Integer cantidad;

    @Column(name = "precio_unitario_cop", nullable = false)
    private Long precioUnitarioCop;

    @Column(name = "costo_unitario_cop")
    private Long costoUnitarioCop;

    @Column(nullable = false)
    private Integer posicion = 0;

    public PedidoLineaEntity() {
    }

    public PedidoLineaEntity(String sku, String nombre, int cantidad, long precioUnitarioCop) {
        this.sku = sku;
        this.nombre = nombre;
        this.cantidad = cantidad;
        this.precioUnitarioCop = precioUnitarioCop;
    }

    public long subtotalCop() {
        return precioUnitarioCop * cantidad;
    }

    public Long getId() {
        return id;
    }

    public PedidoEntity getPedido() {
        return pedido;
    }

    void setPedido(PedidoEntity pedido) {
        this.pedido = pedido;
    }

    public String getSku() {
        return sku;
    }

    public Long getProductoCostoId() {
        return productoCostoId;
    }

    public void setProductoCostoId(Long productoCostoId) {
        this.productoCostoId = productoCostoId;
    }

    public String getNombre() {
        return nombre;
    }

    public Integer getCantidad() {
        return cantidad;
    }

    public Long getPrecioUnitarioCop() {
        return precioUnitarioCop;
    }

    public Long getCostoUnitarioCop() {
        return costoUnitarioCop;
    }

    public void setCostoUnitarioCop(Long costoUnitarioCop) {
        this.costoUnitarioCop = costoUnitarioCop;
    }

    public Integer getPosicion() {
        return posicion;
    }

    void setPosicion(Integer posicion) {
        this.posicion = posicion;
    }
}
