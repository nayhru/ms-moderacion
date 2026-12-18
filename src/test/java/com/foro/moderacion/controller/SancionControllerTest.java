package com.foro.moderacion.controller;

import com.foro.moderacion.dto.ContenidoBaneadoResponse;
import com.foro.moderacion.dto.EstadoContenidoResponse;
import com.foro.moderacion.dto.SancionRequest;
import com.foro.moderacion.dto.SancionResponse;
import com.foro.moderacion.dto.SancionUpdateRequest;
import com.foro.moderacion.exception.AccesoDenegadoException;
import com.foro.moderacion.exception.ConflictoException;
import com.foro.moderacion.exception.GlobalExceptionHandler;
import com.foro.moderacion.exception.SolicitudInvalidaException;
import com.foro.moderacion.model.TipoContenido;
import com.foro.moderacion.model.TipoSancion;
import com.foro.moderacion.service.SancionService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDateTime;
import java.util.List;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class SancionControllerTest {

    @Mock
    private SancionService sancionService;

    @InjectMocks
    private SancionController sancionController;

    private MockMvc mockMvc;

    private final Jwt moderador = Jwt.withTokenValue("token").header("alg", "HS256")
            .subject("moderador").claim("uid", 2L).claim("rol", "MODERADOR").build();

    @BeforeEach
    void configurar() {
        mockMvc = MockMvcBuilders.standaloneSetup(sancionController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(moderador));
    }

    @AfterEach
    void limpiar() {
        SecurityContextHolder.clearContext();
    }

    private static SancionResponse respuesta(long id, TipoSancion tipo, boolean activa) {
        return new SancionResponse(id, TipoContenido.TEMA, 4L, tipo, "Tema repetido varias veces", "moderador",
                activa, LocalDateTime.of(2026, 12, 2, 9, 0), activa ? null : LocalDateTime.of(2026, 12, 3, 9, 0), 7L);
    }

    @Test
    @DisplayName("GET /api/sanciones devuelve 200 y pasa los filtros al servicio")
    void listarSancionesConFiltrosDevuelve200() throws Exception {
        when(sancionService.getSanciones(TipoContenido.TEMA, TipoSancion.OCULTAR, true))
                .thenReturn(List.of(respuesta(1, TipoSancion.OCULTAR, true)));

        mockMvc.perform(get("/api/sanciones").param("tipoContenido", "TEMA").param("tipoSancion", "OCULTAR")
                        .param("activa", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].tipoSancion").value("OCULTAR"))
                .andExpect(jsonPath("$[0].activa").value(true))
                .andExpect(jsonPath("$[0].reporteId").value(7));
    }

    @Test
    @DisplayName("GET /api/sanciones/activas informa si el contenido esta baneado")
    void consultarEstadoDeContenidoDevuelve200() throws Exception {
        when(sancionService.getEstadoContenido(TipoContenido.TEMA, 4L)).thenReturn(new EstadoContenidoResponse(
                TipoContenido.TEMA, 4L, true, List.of(respuesta(1, TipoSancion.OCULTAR, true))));

        mockMvc.perform(get("/api/sanciones/activas").param("tipo", "TEMA").param("id", "4"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.baneado").value(true))
                .andExpect(jsonPath("$.idContenido").value(4))
                .andExpect(jsonPath("$.sancionesActivas", hasSize(1)));
    }

    @Test
    @DisplayName("GET /api/sanciones/activas sin el parametro id devuelve 400")
    void consultarEstadoSinIdDevuelve400() throws Exception {
        mockMvc.perform(get("/api/sanciones/activas").param("tipo", "TEMA"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").value("Falta el parametro obligatorio id"));
    }

    @Test
    @DisplayName("GET /api/sanciones/baneados devuelve la lista de contenido oculto")
    void listarContenidoBaneadoDevuelve200() throws Exception {
        when(sancionService.getContenidoBaneado()).thenReturn(List.of(
                new ContenidoBaneadoResponse(TipoContenido.COMENTARIO, 9L, 3L, "Publicidad no permitida")));

        mockMvc.perform(get("/api/sanciones/baneados"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].tipoContenido").value("COMENTARIO"))
                .andExpect(jsonPath("$[0].idContenido").value(9))
                .andExpect(jsonPath("$[0].sancionId").value(3));
    }

    @Test
    @DisplayName("GET /api/sanciones/{id} devuelve 200 con la sancion")
    void buscarSancionDevuelve200() throws Exception {
        when(sancionService.getSancionById(5L)).thenReturn(respuesta(5, TipoSancion.ADVERTENCIA, true));

        mockMvc.perform(get("/api/sanciones/5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(5))
                .andExpect(jsonPath("$.tipoSancion").value("ADVERTENCIA"));
    }

    @Test
    @DisplayName("POST /api/sanciones valido devuelve 201")
    void crearSancionDevuelve201() throws Exception {
        SancionRequest esperado = new SancionRequest(TipoContenido.TEMA, 4L, TipoSancion.OCULTAR,
                "Tema repetido varias veces", 7L);
        when(sancionService.createSancion(esperado, moderador)).thenReturn(respuesta(10, TipoSancion.OCULTAR, true));

        mockMvc.perform(post("/api/sanciones").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tipoContenido":"TEMA","idContenido":4,"tipoSancion":"OCULTAR",
                                 "motivo":"Tema repetido varias veces","reporteId":7}"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.moderador").value("moderador"));
    }

    @Test
    @DisplayName("POST /api/sanciones con un tipo de sancion inexistente informa los valores permitidos")
    void crearSancionConTipoInvalidoDevuelve400() throws Exception {
        mockMvc.perform(post("/api/sanciones").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tipoContenido":"TEMA","idContenido":4,"tipoSancion":"BANEAR",
                                 "motivo":"Tema repetido varias veces"}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").value(
                        "El valor 'BANEAR' no es valido para tipoSancion. Valores permitidos: [OCULTAR, ADVERTENCIA, ELIMINAR]"));
        verify(sancionService, never()).createSancion(any(), any());
    }

    @Test
    @DisplayName("POST /api/sanciones sin campos obligatorios devuelve 400 con detalles")
    void crearSancionSinCamposDevuelve400() throws Exception {
        mockMvc.perform(post("/api/sanciones").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detalles.tipoSancion")
                        .value("El tipo de sancion es obligatorio (OCULTAR, ADVERTENCIA o ELIMINAR)"))
                .andExpect(jsonPath("$.detalles.motivo").exists());
    }

    @Test
    @DisplayName("POST /api/sanciones con un reporte de otro contenido devuelve 400")
    void crearSancionConReporteAjenoDevuelve400() throws Exception {
        when(sancionService.createSancion(any(SancionRequest.class), any(Jwt.class)))
                .thenThrow(new SolicitudInvalidaException("El reporte 7 corresponde al COMENTARIO 3, no al TEMA 4"));

        mockMvc.perform(post("/api/sanciones").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tipoContenido":"TEMA","idContenido":4,"tipoSancion":"OCULTAR",
                                 "motivo":"Tema repetido varias veces","reporteId":7}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").value("El reporte 7 corresponde al COMENTARIO 3, no al TEMA 4"));
    }

    @Test
    @DisplayName("POST /api/sanciones ELIMINAR por un moderador devuelve 403")
    void crearSancionEliminarSinSerAdminDevuelve403() throws Exception {
        when(sancionService.createSancion(any(SancionRequest.class), any(Jwt.class)))
                .thenThrow(new AccesoDenegadoException("Solo un ADMIN puede aplicar la sancion ELIMINAR"));

        mockMvc.perform(post("/api/sanciones").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tipoContenido":"TEMA","idContenido":4,"tipoSancion":"ELIMINAR",
                                 "motivo":"Contenido ilegal en el foro"}"""))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.estado").value(403))
                .andExpect(jsonPath("$.mensaje").value("Solo un ADMIN puede aplicar la sancion ELIMINAR"));
    }

    @Test
    @DisplayName("PUT /api/sanciones/{id} actualiza y devuelve 200")
    void actualizarSancionDevuelve200() throws Exception {
        when(sancionService.updateSancion(5L, new SancionUpdateRequest(TipoSancion.OCULTAR,
                "Se escala la sancion a ocultar"), moderador)).thenReturn(respuesta(5, TipoSancion.OCULTAR, true));

        mockMvc.perform(put("/api/sanciones/5").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tipoSancion":"OCULTAR","motivo":"Se escala la sancion a ocultar"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tipoSancion").value("OCULTAR"));
    }

    @Test
    @DisplayName("PUT /api/sanciones/{id}/revocar quita el baneo y devuelve 200")
    void revocarSancionDevuelve200() throws Exception {
        when(sancionService.revocarSancion(5L, moderador)).thenReturn(respuesta(5, TipoSancion.OCULTAR, false));

        mockMvc.perform(put("/api/sanciones/5/revocar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activa").value(false))
                .andExpect(jsonPath("$.fechaRevocacion").exists());
    }

    @Test
    @DisplayName("PUT /api/sanciones/{id}/revocar sobre una sancion revocada devuelve 409")
    void revocarSancionYaRevocadaDevuelve409() throws Exception {
        when(sancionService.revocarSancion(5L, moderador)).thenThrow(new ConflictoException("La sancion 5 ya estaba revocada"));

        mockMvc.perform(put("/api/sanciones/5/revocar"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").value("La sancion 5 ya estaba revocada"));
    }

    @Test
    @DisplayName("DELETE /api/sanciones/{id} devuelve 204")
    void eliminarSancionDevuelve204() throws Exception {
        mockMvc.perform(delete("/api/sanciones/5"))
                .andExpect(status().isNoContent());
        verify(sancionService).deleteSancion(5L, moderador);
    }

    @Test
    @DisplayName("Un error inesperado del servicio devuelve 500 sin exponer detalles")
    void errorInesperadoDevuelve500() throws Exception {
        doThrow(new IllegalStateException("detalle interno")).when(sancionService).deleteSancion(5L, moderador);

        mockMvc.perform(delete("/api/sanciones/5"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.mensaje").value("Ocurrio un error interno en el servidor"));
    }
}
