package com.foro.moderacion.controller;

import com.foro.moderacion.dto.ReporteEstadoRequest;
import com.foro.moderacion.dto.ReporteRequest;
import com.foro.moderacion.dto.ReporteResponse;
import com.foro.moderacion.exception.ConflictoException;
import com.foro.moderacion.exception.GlobalExceptionHandler;
import com.foro.moderacion.exception.RecursoNoEncontradoException;
import com.foro.moderacion.model.EstadoReporte;
import com.foro.moderacion.model.TipoContenido;
import com.foro.moderacion.service.ReporteService;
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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class ReporteControllerTest {

    @Mock
    private ReporteService reporteService;

    @InjectMocks
    private ReporteController reporteController;

    private MockMvc mockMvc;

    private final Jwt usuario = Jwt.withTokenValue("token").header("alg", "HS256")
            .subject("lector").claim("uid", 5L).claim("rol", "USUARIO").build();

    @BeforeEach
    void configurar() {
        mockMvc = MockMvcBuilders.standaloneSetup(reporteController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(usuario));
    }

    @AfterEach
    void limpiar() {
        SecurityContextHolder.clearContext();
    }

    private static ReporteResponse respuesta(long id, EstadoReporte estado) {
        return new ReporteResponse(id, TipoContenido.TEMA, 8L, "Spam repetido en el tema", 5L, "lector", estado,
                LocalDateTime.of(2026, 12, 1, 10, 30));
    }

    @Test
    @DisplayName("GET /api/reportes devuelve 200 con la lista de reportes")
    void listarReportesDevuelve200() throws Exception {
        when(reporteService.getReportes(null)).thenReturn(List.of(respuesta(1, EstadoReporte.PENDIENTE)));

        mockMvc.perform(get("/api/reportes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].tipoContenido").value("TEMA"))
                .andExpect(jsonPath("$[0].autorReporte").value("lector"));
    }

    @Test
    @DisplayName("GET /api/reportes?estado=PENDIENTE pasa el filtro al servicio")
    void listarReportesConFiltroDeEstado() throws Exception {
        when(reporteService.getReportes(EstadoReporte.PENDIENTE)).thenReturn(List.of());

        mockMvc.perform(get("/api/reportes").param("estado", "PENDIENTE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    @DisplayName("Un estado inexistente en el filtro devuelve 400")
    void listarReportesConEstadoInvalidoDevuelve400() throws Exception {
        mockMvc.perform(get("/api/reportes").param("estado", "CERRADO"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").value("El valor 'CERRADO' no es valido para el parametro estado"))
                .andExpect(jsonPath("$.ruta").value("/api/reportes"));
    }

    @Test
    @DisplayName("GET /api/reportes/{id} devuelve 200 con el reporte")
    void buscarReporteDevuelve200() throws Exception {
        when(reporteService.getReporteById(3L)).thenReturn(respuesta(3, EstadoReporte.RESUELTO));

        mockMvc.perform(get("/api/reportes/3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(3))
                .andExpect(jsonPath("$.estado").value("RESUELTO"));
    }

    @Test
    @DisplayName("GET /api/reportes/{id} de un reporte inexistente devuelve 404")
    void buscarReporteInexistenteDevuelve404() throws Exception {
        when(reporteService.getReporteById(99L)).thenThrow(new RecursoNoEncontradoException("No existe el reporte con id 99"));

        mockMvc.perform(get("/api/reportes/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.estado").value(404))
                .andExpect(jsonPath("$.error").value("Not Found"))
                .andExpect(jsonPath("$.mensaje").value("No existe el reporte con id 99"));
    }

    @Test
    @DisplayName("Un id que no es numero devuelve 400")
    void buscarReporteConIdNoNumericoDevuelve400() throws Exception {
        mockMvc.perform(get("/api/reportes/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").value("El valor 'abc' no es valido para el parametro id"));
    }

    @Test
    @DisplayName("POST /api/reportes valido devuelve 201 y usa el token del usuario")
    void crearReporteDevuelve201() throws Exception {
        when(reporteService.createReporte(any(ReporteRequest.class), eq(usuario)))
                .thenReturn(respuesta(20, EstadoReporte.PENDIENTE));

        mockMvc.perform(post("/api/reportes").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tipoContenido":"TEMA","idContenido":8,"motivo":"Spam repetido en el tema"}"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(20))
                .andExpect(jsonPath("$.estado").value("PENDIENTE"));
        verify(reporteService).createReporte(new ReporteRequest(TipoContenido.TEMA, 8L, "Spam repetido en el tema"), usuario);
    }

    @Test
    @DisplayName("POST /api/reportes con datos invalidos devuelve 400 con el detalle por campo")
    void crearReporteInvalidoDevuelve400ConDetalles() throws Exception {
        mockMvc.perform(post("/api/reportes").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"idContenido":-1,"motivo":"corto"}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").value("Los datos enviados no son validos"))
                .andExpect(jsonPath("$.detalles.tipoContenido")
                        .value("El tipo de contenido es obligatorio (TEMA o COMENTARIO)"))
                .andExpect(jsonPath("$.detalles.idContenido").value("El id del contenido debe ser mayor que cero"))
                .andExpect(jsonPath("$.detalles.motivo").value("El motivo debe tener entre 10 y 500 caracteres"));
        verify(reporteService, never()).createReporte(any(), any());
    }

    @Test
    @DisplayName("POST /api/reportes con un tipo de contenido inexistente informa los valores permitidos")
    void crearReporteConEnumInvalidoDevuelve400() throws Exception {
        mockMvc.perform(post("/api/reportes").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tipoContenido":"FOTO","idContenido":8,"motivo":"Spam repetido en el tema"}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").value(
                        "El valor 'FOTO' no es valido para tipoContenido. Valores permitidos: [TEMA, COMENTARIO]"));
    }

    @Test
    @DisplayName("POST /api/reportes con JSON mal formado devuelve 400")
    void crearReporteConJsonMalFormadoDevuelve400() throws Exception {
        mockMvc.perform(post("/api/reportes").contentType(MediaType.APPLICATION_JSON).content("{\"tipoContenido\":"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").value("El cuerpo de la solicitud no es un JSON valido"));
    }

    @Test
    @DisplayName("POST /api/reportes duplicado devuelve 409")
    void crearReporteDuplicadoDevuelve409() throws Exception {
        when(reporteService.createReporte(any(ReporteRequest.class), eq(usuario)))
                .thenThrow(new ConflictoException("Ya tienes un reporte pendiente sobre el TEMA 8"));

        mockMvc.perform(post("/api/reportes").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tipoContenido":"TEMA","idContenido":8,"motivo":"Spam repetido en el tema"}"""))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").value("Ya tienes un reporte pendiente sobre el TEMA 8"));
    }

    @Test
    @DisplayName("PUT /api/reportes/{id} cambia el estado y devuelve 200")
    void cambiarEstadoDevuelve200() throws Exception {
        when(reporteService.updateEstado(4L, new ReporteEstadoRequest(EstadoReporte.DESCARTADO), usuario))
                .thenReturn(respuesta(4, EstadoReporte.DESCARTADO));

        mockMvc.perform(put("/api/reportes/4").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"estado\":\"DESCARTADO\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("DESCARTADO"));
    }

    @Test
    @DisplayName("PUT /api/reportes/{id} sin estado devuelve 400")
    void cambiarEstadoSinEstadoDevuelve400() throws Exception {
        mockMvc.perform(put("/api/reportes/4").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detalles.estado")
                        .value("El estado es obligatorio (PENDIENTE, RESUELTO o DESCARTADO)"));
    }

    @Test
    @DisplayName("DELETE /api/reportes/{id} devuelve 204")
    void eliminarReporteDevuelve204() throws Exception {
        mockMvc.perform(delete("/api/reportes/4"))
                .andExpect(status().isNoContent());
        verify(reporteService).deleteReporte(4L, usuario);
    }

    @Test
    @DisplayName("DELETE /api/reportes/{id} con sanciones asociadas devuelve 409")
    void eliminarReporteConSancionesDevuelve409() throws Exception {
        doThrow(new ConflictoException("No se puede eliminar el reporte 4 porque tiene sanciones asociadas"))
                .when(reporteService).deleteReporte(4L, usuario);

        mockMvc.perform(delete("/api/reportes/4"))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("Un metodo HTTP no soportado devuelve 405")
    void metodoNoSoportadoDevuelve405() throws Exception {
        mockMvc.perform(patch("/api/reportes/4"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.mensaje").value("El metodo PATCH no esta permitido en esta ruta"));
    }
}
