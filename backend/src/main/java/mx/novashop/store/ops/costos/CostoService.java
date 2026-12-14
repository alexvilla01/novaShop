package mx.novashop.store.ops.costos;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import mx.novashop.store.ops.pedido.app.CostoLookup;
import mx.novashop.store.ops.pedido.repo.PedidoRepository;
import mx.novashop.store.ops.shared.Textos;
import mx.novashop.store.shared.InvalidRequestException;
import mx.novashop.store.shared.ResourceNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Costos de proveedor y parámetros de costo (FR-013, FR-014, FR-019). Al crear un pedido se
 * congelan el costo vigente de cada línea, la comisión y los fletes por defecto.
 */
@Service
public class CostoService implements CostoLookup {

    private final ProductoCostoRepository productos;
    private final ParametrosCostoRepository parametros;
    private final PedidoRepository pedidos;
    private final Clock clock;

    public CostoService(
        ProductoCostoRepository productos,
        ParametrosCostoRepository parametros,
        PedidoRepository pedidos,
        Clock clock
    ) {
        this.productos = productos;
        this.parametros = parametros;
        this.pedidos = pedidos;
        this.clock = clock;
    }

    @Override
    @Transactional
    public CostoLinea linea(String clave, String nombre) {
        String claveLimpia = Textos.limpio(clave, 60);
        if (claveLimpia == null) {
            return new CostoLinea(null, null);
        }
        String nombreLimpio = Textos.limpio(nombre, 200);
        ProductoCostoEntity producto = productos.findByClave(claveLimpia).orElseGet(() -> productos.save(
            new ProductoCostoEntity(claveLimpia, nombreLimpio == null ? claveLimpia : nombreLimpio,
                OffsetDateTime.now(clock))));
        if (nombreLimpio != null && !nombreLimpio.equals(producto.getNombre())) {
            producto.setNombre(nombreLimpio);
        }
        return new CostoLinea(producto.getId(), producto.getCostoCop());
    }

    @Override
    public long comision(long totalCop, LocalDate fecha) {
        return vigentes(fecha).comision(totalCop);
    }

    @Override
    public long fleteDefecto(LocalDate fecha) {
        return vigentes(fecha).getFleteDefectoCop();
    }

    @Override
    public long fleteDevolucionDefecto(LocalDate fecha) {
        return vigentes(fecha).getFleteDevolucionDefectoCop();
    }

    @Transactional(readOnly = true)
    public List<ProductoCostoEntity> productos(boolean soloPendientes) {
        return soloPendientes
            ? productos.findByCostoCopIsNullOrderByNombreAsc()
            : productos.findAllByOrderByNombreAsc();
    }

    /**
     * Fija el costo de proveedor. Los pedidos ya creados conservan su costo congelado; solo las
     * líneas que estaban "Costo pendiente" (sin costo) toman el nuevo valor.
     */
    @Transactional
    public ProductoCostoEntity actualizarCosto(Long id, Long costoCop) {
        if (costoCop == null || costoCop < 0) {
            throw new InvalidRequestException("El costo debe ser un número de pesos mayor o igual a 0.");
        }
        ProductoCostoEntity producto = productos.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("El producto no existe."));
        producto.setCostoCop(costoCop);
        producto.setActualizadoEn(OffsetDateTime.now(clock));
        pedidos.completarCostoPendiente(id, costoCop);
        return productos.findById(id).orElseThrow();
    }

    @Transactional(readOnly = true)
    public ParametrosCostoEntity vigentes(LocalDate fecha) {
        return parametros.findFirstByVigenteDesdeLessThanEqualOrderByVigenteDesdeDesc(fecha)
            .orElseThrow(() -> new IllegalStateException("No hay parámetros de costo vigentes para " + fecha));
    }

    @Transactional(readOnly = true)
    public List<ParametrosCostoEntity> historial() {
        return parametros.findAllByOrderByVigenteDesdeDesc();
    }

    @Transactional
    public ParametrosCostoEntity crearParametros(
        LocalDate vigenteDesde,
        BigDecimal comisionRecaudoPct,
        Long comisionMinimaCop,
        Long fleteDefectoCop,
        Long fleteDevolucionDefectoCop
    ) {
        if (vigenteDesde == null || comisionRecaudoPct == null || comisionMinimaCop == null
            || fleteDefectoCop == null || fleteDevolucionDefectoCop == null) {
            throw new InvalidRequestException("Completa todos los parámetros de costo.");
        }
        if (comisionRecaudoPct.compareTo(BigDecimal.ZERO) < 0 || comisionRecaudoPct.compareTo(BigDecimal.valueOf(100)) > 0) {
            throw new InvalidRequestException("La comisión de recaudo debe estar entre 0 y 100 %.");
        }
        if (comisionRecaudoPct.scale() > 2 && comisionRecaudoPct.stripTrailingZeros().scale() > 2) {
            throw new InvalidRequestException("La comisión de recaudo admite máximo 2 decimales.");
        }
        if (comisionMinimaCop < 0 || fleteDefectoCop < 0 || fleteDevolucionDefectoCop < 0) {
            throw new InvalidRequestException("Los montos no pueden ser negativos.");
        }
        if (parametros.existsByVigenteDesde(vigenteDesde)) {
            throw new InvalidRequestException("Ya existen parámetros vigentes desde " + vigenteDesde
                + ". Usa otra fecha.");
        }
        return parametros.save(new ParametrosCostoEntity(vigenteDesde, comisionRecaudoPct, comisionMinimaCop,
            fleteDefectoCop, fleteDevolucionDefectoCop));
    }
}
