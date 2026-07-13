package ms_bff.bffService;

import ms_bff.bffService.proxy.MicroserviceProxy;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.*;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestTemplate;

import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MicroserviceProxyTest {

    @Mock private RestTemplate restTemplate;

    private MicroserviceProxy proxy;

    @BeforeEach
    void setUp() {
        proxy = new MicroserviceProxy(restTemplate);
        SecurityContextHolder.clearContext();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    // ── forward — happy path ──────────────────────────────────────────────────

    @Test
    void forward_respuesta200_retornaCuerpoYContentType() {
        HttpHeaders responseHeaders = new HttpHeaders();
        responseHeaders.setContentType(MediaType.APPLICATION_JSON);
        ResponseEntity<String> msResponse = new ResponseEntity<>(
                "{\"ok\":true}", responseHeaders, HttpStatus.OK);
        when(restTemplate.exchange(any(String.class), any(), any(), eq(String.class)))
                .thenReturn(msResponse);

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/auth/validate");
        ResponseEntity<String> result = proxy.forward(request, "http://localhost:8082", "/auth/validate");

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(result.getBody()).isEqualTo("{\"ok\":true}");
        assertThat(result.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_JSON);
    }

    @Test
    void forward_construyeUrlConQueryString() {
        when(restTemplate.exchange(any(String.class), any(), any(), eq(String.class)))
                .thenReturn(ResponseEntity.ok("[]"));

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/cursos");
        request.setQueryString("page=0&size=10");

        proxy.forward(request, "http://localhost:8083", "/cursos");

        verify(restTemplate).exchange(
                eq("http://localhost:8083/cursos?page=0&size=10"),
                eq(HttpMethod.GET),
                any(),
                eq(String.class));
    }

    @Test
    void forward_sinQueryString_noAgregaInterrogacion() {
        when(restTemplate.exchange(any(String.class), any(), any(), eq(String.class)))
                .thenReturn(ResponseEntity.ok("[]"));

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/cursos");

        proxy.forward(request, "http://localhost:8083", "/cursos");

        verify(restTemplate).exchange(
                eq("http://localhost:8083/cursos"),
                eq(HttpMethod.GET),
                any(),
                eq(String.class));
    }

    // ── forward — errores del microservicio ───────────────────────────────────

    @Test
    void forward_microservicioRetorna404_pasaStatusCodigo() {
        when(restTemplate.exchange(any(String.class), any(), any(), eq(String.class)))
                .thenThrow(new HttpClientErrorException(HttpStatus.NOT_FOUND, "Not Found",
                        "{\"error\":\"no encontrado\"}".getBytes(), null));

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/cursos/999");
        ResponseEntity<String> result = proxy.forward(request, "http://localhost:8083", "/cursos/999");

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(result.getBody()).contains("no encontrado");
    }

    @Test
    void forward_microservicioRetorna500_pasaStatusCodigo() {
        when(restTemplate.exchange(any(String.class), any(), any(), eq(String.class)))
                .thenThrow(new HttpServerErrorException(HttpStatus.INTERNAL_SERVER_ERROR,
                        "Error interno", "{\"error\":\"fallo interno\"}".getBytes(), null));

        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/asistencia/lote");
        ResponseEntity<String> result = proxy.forward(request, "http://localhost:8084", "/asistencia/lote");

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
    }

    @Test
    void forward_microservicioCaido_retorna503() {
        when(restTemplate.exchange(any(String.class), any(), any(), eq(String.class)))
                .thenThrow(new RuntimeException("Connection refused"));

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/usuario");
        ResponseEntity<String> result = proxy.forward(request, "http://localhost:8085", "/usuario");

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(result.getBody()).contains("Microservicio no disponible");
    }

    // ── inyección de X-User-Id ────────────────────────────────────────────────

    @Test
    void forward_usuarioAutenticado_inyectaXUserId() {
        autenticar("42");
        when(restTemplate.exchange(any(String.class), any(), any(), eq(String.class)))
                .thenAnswer(inv -> {
                    HttpEntity<?> entity = inv.getArgument(2);
                    assertThat(entity.getHeaders().getFirst("X-User-Id")).isEqualTo("42");
                    return ResponseEntity.ok("ok");
                });

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/usuario/perfil");
        proxy.forward(request, "http://localhost:8085", "/usuario/perfil");
    }

    @Test
    void forward_sinAutenticar_noAgregaXUserId() {
        when(restTemplate.exchange(any(String.class), any(), any(), eq(String.class)))
                .thenAnswer(inv -> {
                    HttpEntity<?> entity = inv.getArgument(2);
                    assertThat(entity.getHeaders().containsKey("X-User-Id")).isFalse();
                    return ResponseEntity.ok("ok");
                });

        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/auth/login");
        proxy.forward(request, "http://localhost:8082", "/auth/login");
    }

    // ── filtrado de headers ───────────────────────────────────────────────────

    @Test
    void forward_excluye_host_y_contentLength() {
        when(restTemplate.exchange(any(String.class), any(), any(), eq(String.class)))
                .thenAnswer(inv -> {
                    HttpEntity<?> entity = inv.getArgument(2);
                    assertThat(entity.getHeaders().containsKey("host")).isFalse();
                    assertThat(entity.getHeaders().containsKey("content-length")).isFalse();
                    assertThat(entity.getHeaders().getFirst("Authorization")).isEqualTo("Bearer token");
                    return ResponseEntity.ok("ok");
                });

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/cursos");
        request.addHeader("Authorization", "Bearer token");
        request.addHeader("Host", "localhost:4200");
        request.addHeader("Content-Length", "0");

        proxy.forward(request, "http://localhost:8083", "/cursos");
    }

    // ── body POST ─────────────────────────────────────────────────────────────

    @Test
    void forward_post_enviaBodyCorrectamente() {
        when(restTemplate.exchange(any(String.class), any(), any(), eq(String.class)))
                .thenAnswer(inv -> {
                    HttpEntity<?> entity = inv.getArgument(2);
                    assertThat(entity.getBody()).isNotNull();
                    return ResponseEntity.ok("{\"idCuenta\":1}");
                });

        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/auth/inicializar");
        request.setContent("{\"idUsuario\":5,\"password\":\"abc\"}".getBytes());
        request.setContentType("application/json");

        ResponseEntity<String> result = proxy.forward(request, "http://localhost:8082", "/auth/inicializar");
        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    // ── helper ────────────────────────────────────────────────────────────────

    private void autenticar(String userId) {
        var auth = new UsernamePasswordAuthenticationToken(userId, null, Collections.emptyList());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }
}
