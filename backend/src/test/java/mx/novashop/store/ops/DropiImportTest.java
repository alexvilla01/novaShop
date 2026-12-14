package mx.novashop.store.ops;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.List;
import mx.novashop.store.ops.ads.MetaSpendImportService;
import mx.novashop.store.ops.logistica.DropiImportService;
import mx.novashop.store.ops.pedido.app.PedidoUpsert;
import mx.novashop.store.ops.pedido.app.PedidoUpsertService;
import mx.novashop.store.ops.pedido.domain.Canal;
import mx.novashop.store.ops.pedido.domain.EstadoConfirmacion;
import mx.novashop.store.ops.pedido.domain.EstadoLogistico;
import mx.novashop.store.ops.pedido.domain.PedidoEntity;
import mx.novashop.store.ops.pedido.repo.PedidoRepository;
import mx.novashop.store.ops.shared.ImportacionController;
import mx.novashop.store.ops.shared.ImportacionRepository;
import mx.novashop.store.ops.shared.ResumenImportacion;
import mx.novashop.store.shared.ApiExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** Importación del archivo de Dropi (FR-011, FR-012, research R-006, contracts/api.md). */
@OpsJpaTest
public class DropiImportTest {

    @Autowired
    private DropiImportService service;

    @Autowired
    private MetaSpendImportService metaService;

    @Autowired
    private PedidoUpsertService upsertService;

    @Autowired
    private PedidoRepository pedidoRepository;

    @Autowired
    private ImportacionRepository importacionRepository;

    private MockMvc mockMvc;

    @BeforeEach
    void escenario() {
        mockMvc = MockMvcBuilders
            .standaloneSetup(new ImportacionController(service, metaService, importacionRepository))
            .setControllerAdvice(new ApiExceptionHandler())
            .build();
        pedido("1001", "2026-12-02T10:00:00-05:00", "300 123 4567");
        pedido("1002", "2026-12-03T10:00:00-05:00", "3009998877");
        pedido("1003", "2026-12-02T09:00:00-05:00", "3011112222");
        pedido("1004", "2026-12-04T10:00:00-05:00", "3105556677");
        PedidoEntity entregado = buscar("1003");
        entregado.setEstadoLogistico(EstadoLogistico.ENTREGADO);
        pedidoRepository.flush();
    }

    private void pedido(String numero, String creadoEn, String telefono) {
        upsertService.upsert(new PedidoUpsert(
            Canal.SHOPIFY, "id-" + numero, "#" + numero, OffsetDateTime.parse(creadoEn), "Cliente " + numero,
            telefono, "Cali", "Valle", "Calle 1", 79_900L, true, false, PedidoUpsert.Atribucion.VACIA,
            List.of(new PedidoUpsert.Linea("SKU-1", "Masajeador", 1, 79_900L))));
        PedidoEntity p = buscar(numero);
        p.setEstadoConfirmacion(EstadoConfirmacion.CONFIRMADO);
    }

    private PedidoEntity buscar(String numero) {
        return pedidoRepository.findByCanalAndExternoId(Canal.SHOPIFY, "id-" + numero).orElseThrow();
    }

    private ResumenImportacion importar() {
        return service.importar("dropi-export.csv",
            OpsTestConfig.fixture("dropi-export.csv").getBytes(StandardCharsets.UTF_8), "admin");
    }

    @Test
    @DisplayName("Empareja por número, respalda por teléfono + fecha y reporta filas con problema")
    void importa() {
        ResumenImportacion r = importar();

        assertThat(r.filasTotal()).isEqualTo(6);
        assertThat(r.filasOk()).isEqualTo(3);
        assertThat(r.filasSinCoincidencia()).isEqualTo(1);
        assertThat(r.filasError()).isEqualTo(2);

        PedidoEntity p1 = buscar("1001");
        assertThat(p1.getEstadoLogistico()).isEqualTo(EstadoLogistico.ENTREGADO);
        assertThat(p1.getGuia()).isEqualTo("GUIA-1");
        assertThat(p1.getFleteCop()).isEqualTo(14_500L);
        assertThat(p1.isRevisionManual()).isFalse();

        PedidoEntity p2 = buscar("1002");
        assertThat(p2.getEstadoLogistico()).isEqualTo(EstadoLogistico.DEVUELTO);
        assertThat(p2.getFleteCop()).isEqualTo(12_000L);
        assertThat(p2.getFleteDevolucionCop()).isEqualTo(9_500L);

        assertThat(buscar("1003").getEstadoLogistico()).isEqualTo(EstadoLogistico.ENTREGADO);

        PedidoEntity p4 = buscar("1004");
        assertThat(p4.getEstadoLogistico()).isEqualTo(EstadoLogistico.EN_TRANSITO);
        assertThat(p4.getGuia()).isEqualTo("GUIA-4");
        assertThat(p4.isRevisionManual()).isTrue();

        assertThat(r.problemas()).extracting(ResumenImportacion.Problema::motivo).anySatisfy(m ->
            assertThat(m).contains("ya está entregado"));
        assertThat(r.problemas()).extracting(ResumenImportacion.Problema::motivo).anySatisfy(m ->
            assertThat(m).contains("sin mapear").contains("Siniestrado"));
        assertThat(r.problemas()).extracting(ResumenImportacion.Problema::motivo).anySatisfy(m ->
            assertThat(m).contains("aproximada"));
        assertThat(r.problemas()).anySatisfy(p -> {
            assertThat(p.referencia()).isEqualTo("9999");
            assertThat(p.motivo()).contains("Sin pedido");
        });
    }

    @Test
    @DisplayName("El resumen y el detalle guardado no llevan nombres ni teléfonos")
    void sinDatosPersonales() {
        ResumenImportacion r = importar();
        String detalle = importacionRepository.findById(r.id()).orElseThrow().getDetalle();
        String todo = r.problemas().toString() + detalle;
        for (String dato : List.of("Laura", "Pedro", "Ana", "Mario", "Luis", "Sara", "300 123", "3009998877",
            "310 555", "3105556677", "3000000000")) {
            assertThat(todo).doesNotContain(dato);
        }
    }

    @Test
    @DisplayName("Reimportar el mismo archivo da el mismo resultado")
    void idempotente() {
        ResumenImportacion primera = importar();
        pedidoRepository.flush();
        ResumenImportacion segunda = importar();

        assertThat(segunda.filasOk()).isEqualTo(primera.filasOk());
        assertThat(segunda.filasSinCoincidencia()).isEqualTo(primera.filasSinCoincidencia());
        assertThat(segunda.filasError()).isEqualTo(primera.filasError());
        assertThat(buscar("1001").getFleteCop()).isEqualTo(14_500L);
        assertThat(buscar("1002").getEstadoLogistico()).isEqualTo(EstadoLogistico.DEVUELTO);
        assertThat(importacionRepository.count()).isEqualTo(2);
    }

    @Test
    @DisplayName("POST multipart: 200 con resumen; 400 encabezados irreconocibles, vacío o Excel; 413 > 10 MB")
    void contrato() throws Exception {
        byte[] csv = OpsTestConfig.fixture("dropi-export.csv").getBytes(StandardCharsets.UTF_8);
        mockMvc.perform(multipart("/api/admin/ops/importaciones/dropi")
                .file(new MockMultipartFile("file", "dropi.csv", "text/csv", csv)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.tipo").value("DROPI"))
            .andExpect(jsonPath("$.filasOk").value(3))
            .andExpect(jsonPath("$.problemas.length()").value(4));

        mockMvc.perform(multipart("/api/admin/ops/importaciones/dropi")
                .file(new MockMultipartFile("file", "x.csv", "text/csv", "a;b\n1;2\n".getBytes(StandardCharsets.UTF_8))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("estado")));

        mockMvc.perform(multipart("/api/admin/ops/importaciones/dropi")
                .file(new MockMultipartFile("file", "x.csv", "text/csv", new byte[0])))
            .andExpect(status().isBadRequest());

        mockMvc.perform(multipart("/api/admin/ops/importaciones/dropi")
                .file(new MockMultipartFile("file", "x.xlsx", "application/octet-stream",
                    new byte[] { 'P', 'K', 3, 4, 0 })))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("CSV")));

        byte[] grande = new byte[10 * 1024 * 1024 + 1];
        java.util.Arrays.fill(grande, (byte) 'a');
        mockMvc.perform(multipart("/api/admin/ops/importaciones/dropi")
                .file(new MockMultipartFile("file", "grande.csv", "text/csv", grande)))
            .andExpect(status().isContentTooLarge());

        mockMvc.perform(get("/api/admin/ops/importaciones").param("tipo", "dropi"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content.length()").value(1))
            .andExpect(jsonPath("$.content[0].archivoNombre").value("dropi.csv"))
            .andExpect(jsonPath("$.content[0].usuario").value("admin"));

        mockMvc.perform(get("/api/admin/ops/importaciones").param("tipo", "otro"))
            .andExpect(status().isBadRequest());
    }
}
