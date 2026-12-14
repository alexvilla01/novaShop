package mx.novashop.store.ops;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import mx.novashop.store.ContextoCompleto;
import mx.novashop.store.admin.AdminSessionFilter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * Todas las rutas del panel {@code /api/admin/ops/**} exigen sesión de administrador (T065, FR-024).
 * Recorre las rutas registradas en la aplicación real, así una ruta nueva queda cubierta sin tocar la prueba.
 */
@ContextoCompleto
public class OpsAccessContractTest {

    @Autowired
    private WebApplicationContext contexto;

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping rutas;

    @Autowired
    private FilterRegistrationBean<AdminSessionFilter> adminSessionFilter;

    @Test
    @DisplayName("Sin sesión, cada ruta del panel responde 401 y no llega al controlador")
    void sinSesion() throws Exception {
        MockMvc mvc = MockMvcBuilders.webAppContextSetup(contexto)
            .addFilters(adminSessionFilter.getFilter())
            .build();

        List<String> probadas = new ArrayList<>();
        for (RequestMappingInfo info : rutas.getHandlerMethods().keySet()) {
            Set<String> patrones = info.getPatternValues();
            Set<RequestMethod> metodos = info.getMethodsCondition().getMethods();
            for (String patron : patrones) {
                if (!patron.startsWith("/api/admin/ops")) {
                    continue;
                }
                String url = patron.replaceAll("\\{[^}]+}", "1");
                for (RequestMethod metodo : metodos.isEmpty() ? Set.of(RequestMethod.GET) : metodos) {
                    int estado = mvc.perform(request(HttpMethod.valueOf(metodo.name()), url)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{}"))
                        .andReturn().getResponse().getStatus();
                    assertThat(estado).as("%s %s", metodo, url).isEqualTo(401);
                    probadas.add(metodo + " " + url);
                }
            }
        }
        assertThat(probadas).as("rutas del panel encontradas").hasSizeGreaterThan(15)
            .contains("GET /api/admin/ops/revision", "POST /api/admin/ops/importaciones/dropi");
    }

    @Test
    @DisplayName("El webhook de Shopify es la única ruta pública nueva y exige firma: 401 sin HMAC")
    void webhookSinFirma() throws Exception {
        MockMvc mvc = MockMvcBuilders.webAppContextSetup(contexto)
            .addFilters(adminSessionFilter.getFilter())
            .build();
        int estado = mvc.perform(request(HttpMethod.POST, "/api/webhooks/shopify/orders")
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-Shopify-Topic", "orders/create")
                .content("{}"))
            .andReturn().getResponse().getStatus();
        assertThat(estado).isEqualTo(401);
    }
}
