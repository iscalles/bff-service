package ms_bff.bffService;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import ms_bff.bffService.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import javax.crypto.SecretKey;
import java.util.Date;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String SECRET = "clave-secreta-para-tests-de-jwt-minimo-256-bits!!";

    private JwtService jwtService;

    @BeforeEach
    void setUp() {
        jwtService = new JwtService();
        ReflectionTestUtils.setField(jwtService, "secret", SECRET);
    }

    // ── isTokenValid ──────────────────────────────────────────────────────────

    @Test
    void tokenValido_retornaTrue() {
        String token = token("5", List.of("DOCENTE"), 60);
        assertThat(jwtService.isTokenValid(token)).isTrue();
    }

    @Test
    void tokenExpirado_retornaFalse() {
        String token = token("5", List.of(), -1);
        assertThat(jwtService.isTokenValid(token)).isFalse();
    }

    @Test
    void tokenMalformado_retornaFalse() {
        assertThat(jwtService.isTokenValid("esto.no.es.un.jwt")).isFalse();
    }

    @Test
    void tokenVacio_retornaFalse() {
        assertThat(jwtService.isTokenValid("")).isFalse();
    }

    @Test
    void tokenFirmadoConOtroSecret_retornaFalse() {
        SecretKey otraKey = Keys.hmacShaKeyFor("otro-secret-completamente-diferente-256-bits!!".getBytes());
        String tokenAjeno = Jwts.builder()
                .subject("99")
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(otraKey)
                .compact();
        assertThat(jwtService.isTokenValid(tokenAjeno)).isFalse();
    }

    // ── getIdUsuario ──────────────────────────────────────────────────────────

    @Test
    void getIdUsuario_retornaSubjectDelToken() {
        String token = token("42", List.of("ADMIN"), 60);
        assertThat(jwtService.getIdUsuario(token)).isEqualTo("42");
    }

    @Test
    void getIdUsuario_tokenInvalido_lanzaExcepcion() {
        assertThatThrownBy(() -> jwtService.getIdUsuario("token.invalido.aqui"))
                .isInstanceOf(Exception.class);
    }

    // ── getRoles ──────────────────────────────────────────────────────────────

    @Test
    void getRoles_retornaRolesDelClaim() {
        String token = token("1", List.of("DOCENTE", "ADMIN"), 60);
        Set<String> roles = jwtService.getRoles(token);
        assertThat(roles).containsExactlyInAnyOrder("DOCENTE", "ADMIN");
    }

    @Test
    void getRoles_sinRoles_retornaSetVacio() {
        String token = token("1", List.of(), 60);
        assertThat(jwtService.getRoles(token)).isEmpty();
    }

    @Test
    void getRoles_claimRolesAusente_retornaSetVacio() {
        SecretKey key = Keys.hmacShaKeyFor(SECRET.getBytes());
        String token = Jwts.builder()
                .subject("1")
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(key)
                .compact();
        assertThat(jwtService.getRoles(token)).isEmpty();
    }

    // ── helper ────────────────────────────────────────────────────────────────

    private String token(String userId, List<String> roles, int minutosExpiracion) {
        SecretKey key = Keys.hmacShaKeyFor(SECRET.getBytes());
        return Jwts.builder()
                .subject(userId)
                .claim("roles", roles)
                .expiration(new Date(System.currentTimeMillis() + minutosExpiracion * 60_000L))
                .signWith(key)
                .compact();
    }
}
