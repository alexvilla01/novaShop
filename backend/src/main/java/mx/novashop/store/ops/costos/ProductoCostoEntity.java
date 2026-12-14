package mx.novashop.store.ops.costos;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;

/** Costo de proveedor por producto de dropshipping (FR-013). costo_cop NULL = pendiente. */
@Entity
@Table(name = "producto_costo")
public class ProductoCostoEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 60)
    private String clave;

    @Column(nullable = false, length = 200)
    private String nombre;

    @Column(name = "producto_id")
    private Long productoId;

    @Column(name = "costo_cop")
    private Long costoCop;

    @Column(name = "actualizado_en", nullable = false)
    private OffsetDateTime actualizadoEn;

    protected ProductoCostoEntity() {
    }

    public ProductoCostoEntity(String clave, String nombre, OffsetDateTime actualizadoEn) {
        this.clave = clave;
        this.nombre = nombre;
        this.actualizadoEn = actualizadoEn;
    }

    public Long getId() {
        return id;
    }

    public String getClave() {
        return clave;
    }

    public String getNombre() {
        return nombre;
    }

    public void setNombre(String nombre) {
        this.nombre = nombre;
    }

    public Long getProductoId() {
        return productoId;
    }

    public Long getCostoCop() {
        return costoCop;
    }

    public void setCostoCop(Long costoCop) {
        this.costoCop = costoCop;
    }

    public OffsetDateTime getActualizadoEn() {
        return actualizadoEn;
    }

    public void setActualizadoEn(OffsetDateTime actualizadoEn) {
        this.actualizadoEn = actualizadoEn;
    }
}
