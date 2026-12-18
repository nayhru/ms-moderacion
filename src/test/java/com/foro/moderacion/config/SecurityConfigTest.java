package com.foro.moderacion.config;

import com.foro.moderacion.controller.ReporteController;
import com.foro.moderacion.controller.SancionController;
import com.foro.moderacion.dto.ReporteRequest;
import com.foro.moderacion.dto.ReporteResponse;
import com.foro.moderacion.exception.GlobalExceptionHandler;
import com.foro.moderacion.model.EstadoReporte;
import com.foro.moderacion.model.TipoContenido;
import com.foro.moderacion.service.ReporteService;
import com.foro.moderacion.service.SancionService;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Contexto web minimo: solo seguridad, JWT, controladores y manejador de errores; los servicios son mocks
// y no se levanta el datasource ni se necesita la base de datos
@SpringJUnitWebConfig(SecurityConfigTest.Contexto.class)
@TestPropertySource(properties = {
        "app.jwt.secreto=" + SecurityConfigTest.SECRETO_DE_PRUEBA,
        "app.cors.origenes=http://localhost:4200"
})
class SecurityConfigTest {

    // Clave ficticia usada solo en estas pruebas para firmar tokens
    static final String SECRETO_DE_PRUEBA = "clave-ficticia-solo-para-pruebas-unitarias-0123456789";

    @Configuration
    @EnableWebMvc
    @EnableWebSecurity
    @Import({SecurityConfig.class, JwtConfig.class, ReporteController.class, SancionController.class,
            GlobalExceptionHandler.class})
    static class Contexto {

        @Bean
        ReporteService reporteService() {
            return Mockito.mock(ReporteService.class);
        }

        @Bean
        SancionService sancionService() {
            return Mockito.mock(SancionService.class);
        }
    }

    @Autowired
    private WebApplicationContext contexto;

    @Autowired
    private ReporteService reporteService;

    @Autowired
    private SancionService sancionService;

    private MockMvc mockMvc;

    @BeforeEach
    void configurar() {
        Mockito.reset(reporteService, sancionService);
        mockMvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
    }

    private static String token(String usuario, long uid, String rol, String secreto) {
        NimbusJwtEncoder codificador = new NimbusJwtEncoder(new ImmutableSecret<>(
                new SecretKeySpec(secreto.getBytes(StandardCharsets.UTF_8), "HmacSHA256")));
        Instant ahora = Instant.now();
        JwtClaimsSet datos = JwtClaimsSet.builder()
                .subject(usuario)
                .claim("uid", uid)
                .claim("rol", rol)
                .issuedAt(ahora)
                .expiresAt(ahora.plus(1, ChronoUnit.HOURS))
                .build();
        return codificador.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), datos))
                .getTokenValue();
    }

    private static String bearer(String usuario, long uid, String rol) {
        return "Bearer " + token(usuario, uid, rol, SECRETO_DE_PRUEBA);
    }

    @Test
    @DisplayName("La lista publica de contenido baneado no exige token")
    void contenidoBaneadoEsPublico() throws Exception {
        when(sancionService.getContenidoBaneado()).thenReturn(List.of());

        mockMvc.perform(get("/api/sanciones/baneados"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("La consulta publica del estado de un contenido no exige token")
    void estadoDeContenidoEsPublico() throws Exception {
        mockMvc.perform(get("/api/sanciones/activas").param("tipo", "TEMA").param("id", "4"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Sin token una ruta protegida responde 401 con el error en JSON")
    void sinTokenResponde401EnJson() throws Exception {
        mockMvc.perform(get("/api/reportes"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "application/json;charset=UTF-8"))
                .andExpect(jsonPath("$.estado").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"))
                .andExpect(jsonPath("$.mensaje").value("Debes iniciar sesion con un token valido"))
                .andExpect(jsonPath("$.ruta").value("/api/reportes"));
    }

    @Test
    @DisplayName("Un token firmado con otra clave responde 401")
    void tokenConFirmaInvalidaResponde401() throws Exception {
        String falso = token("intruso", 9L, "ADMIN", "otra-clave-ficticia-que-no-corresponde-0123456789");

        mockMvc.perform(get("/api/reportes").header(HttpHeaders.AUTHORIZATION, "Bearer " + falso))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Un usuario comun no puede listar reportes: responde 403 con el error en JSON")
    void usuarioComunNoPuedeListarReportes() throws Exception {
        mockMvc.perform(get("/api/reportes").header(HttpHeaders.AUTHORIZATION, bearer("lector", 5L, "USUARIO")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.estado").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"))
                .andExpect(jsonPath("$.mensaje").value("Tu rol no tiene permiso para esta operacion"));
    }

    @Test
    @DisplayName("Un moderador puede listar reportes porque el claim rol se convierte en ROLE_MODERADOR")
    void moderadorPuedeListarReportes() throws Exception {
        when(reporteService.getReportes(isNull())).thenReturn(List.of());

        mockMvc.perform(get("/api/reportes").header(HttpHeaders.AUTHORIZATION, bearer("moderador", 2L, "MODERADOR")))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Un admin puede gestionar sanciones")
    void adminPuedeGestionarSanciones() throws Exception {
        when(sancionService.getSanciones(null, null, null)).thenReturn(List.of());

        mockMvc.perform(get("/api/sanciones").header(HttpHeaders.AUTHORIZATION, bearer("admin", 1L, "ADMIN")))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Un usuario comun no puede gestionar sanciones")
    void usuarioComunNoPuedeGestionarSanciones() throws Exception {
        mockMvc.perform(get("/api/sanciones").header(HttpHeaders.AUTHORIZATION, bearer("lector", 5L, "USUARIO")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Cualquier usuario con sesion puede crear un reporte y el servicio recibe su token")
    void usuarioConSesionPuedeReportar() throws Exception {
        when(reporteService.createReporte(any(ReporteRequest.class), any(Jwt.class))).thenReturn(
                new ReporteResponse(1L, TipoContenido.TEMA, 8L, "Spam repetido en el tema", 5L, "lector",
                        EstadoReporte.PENDIENTE, null));

        mockMvc.perform(post("/api/reportes").header(HttpHeaders.AUTHORIZATION, bearer("lector", 5L, "USUARIO"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tipoContenido":"TEMA","idContenido":8,"motivo":"Spam repetido en el tema"}"""))
                .andExpect(status().isCreated());

        ArgumentCaptor<Jwt> captor = ArgumentCaptor.forClass(Jwt.class);
        verify(reporteService).createReporte(any(ReporteRequest.class), captor.capture());
        assertEquals("lector", captor.getValue().getSubject());
        assertEquals("USUARIO", captor.getValue().getClaimAsString("rol"));
    }

    @Test
    @DisplayName("El origen autorizado por CORS recibe los encabezados de acceso")
    void origenAutorizadoPasaElPreflightDeCors() throws Exception {
        mockMvc.perform(options("/api/reportes")
                        .header(HttpHeaders.ORIGIN, "http://localhost:4200")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:4200"));
    }

    @Test
    @DisplayName("Un origen no autorizado es rechazado por CORS")
    void origenNoAutorizadoEsRechazado() throws Exception {
        mockMvc.perform(options("/api/reportes")
                        .header(HttpHeaders.ORIGIN, "http://sitio-externo.com")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isForbidden());
    }
}
