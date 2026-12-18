package com.foro.moderacion.exception;

import com.foro.moderacion.dto.ErrorResponse;
import com.foro.moderacion.model.TipoSancion;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.http.MockHttpInputMessage;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import tools.jackson.databind.exc.InvalidFormatException;

import java.sql.SQLIntegrityConstraintViolationException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler manejador = new GlobalExceptionHandler();

    private static MockHttpServletRequest solicitud(String metodo, String ruta) {
        return new MockHttpServletRequest(metodo, ruta);
    }

    private static HttpMessageNotReadableException jsonIlegible(Throwable causa) {
        return new HttpMessageNotReadableException("JSON ilegible", causa, new MockHttpInputMessage(new byte[0]));
    }

    @Test
    @DisplayName("Un recurso no encontrado responde 404 con la ruta y sin detalles")
    void recursoNoEncontradoResponde404() {
        ResponseEntity<ErrorResponse> respuesta = manejador.noEncontrado(
                new RecursoNoEncontradoException("No existe la sancion con id 3"), solicitud("GET", "/api/sanciones/3"));

        ErrorResponse cuerpo = respuesta.getBody();
        assertEquals(404, respuesta.getStatusCode().value());
        assertNotNull(cuerpo);
        assertEquals(404, cuerpo.estado());
        assertEquals("Not Found", cuerpo.error());
        assertEquals("No existe la sancion con id 3", cuerpo.mensaje());
        assertEquals("/api/sanciones/3", cuerpo.ruta());
        assertNotNull(cuerpo.fecha());
        assertNull(cuerpo.detalles());
    }

    @Test
    @DisplayName("Una violacion de restriccion de base de datos responde 409 sin exponer el error SQL")
    void violacionDeIntegridadResponde409() {
        DataIntegrityViolationException ex = new DataIntegrityViolationException("fallo",
                new SQLIntegrityConstraintViolationException("restriccion unica violada"));

        ResponseEntity<ErrorResponse> respuesta = manejador.integridad(ex, solicitud("POST", "/api/sanciones"));

        assertEquals(409, respuesta.getStatusCode().value());
        assertEquals("La operacion viola una restriccion de la base de datos", respuesta.getBody().mensaje());
    }

    @Test
    @DisplayName("Una ruta inexistente responde 404")
    void rutaInexistenteResponde404() throws Exception {
        ResponseEntity<ErrorResponse> respuesta = manejador.rutaInexistente(
                new NoResourceFoundException(HttpMethod.GET, "/api/otra", "api/otra"), solicitud("GET", "/api/otra"));

        assertEquals(404, respuesta.getStatusCode().value());
        assertEquals("La ruta solicitada no existe", respuesta.getBody().mensaje());
    }

    @Test
    @DisplayName("Un metodo no permitido responde 405 indicando el metodo")
    void metodoNoPermitidoResponde405() {
        ResponseEntity<ErrorResponse> respuesta = manejador.metodoNoPermitido(
                new HttpRequestMethodNotSupportedException("PATCH"), solicitud("PATCH", "/api/sanciones/1"));

        assertEquals(405, respuesta.getStatusCode().value());
        assertEquals("El metodo PATCH no esta permitido en esta ruta", respuesta.getBody().mensaje());
    }

    @Test
    @DisplayName("Un enum invalido sin ruta de campo usa un nombre generico")
    void enumInvalidoSinRutaUsaNombreGenerico() {
        InvalidFormatException formato = InvalidFormatException.from(null, "valor invalido", "BANEAR", TipoSancion.class);

        ResponseEntity<ErrorResponse> respuesta = manejador.jsonInvalido(jsonIlegible(formato),
                solicitud("POST", "/api/sanciones"));

        assertEquals(400, respuesta.getStatusCode().value());
        assertEquals("El valor 'BANEAR' no es valido para el campo. Valores permitidos: [OCULTAR, ADVERTENCIA, ELIMINAR]",
                respuesta.getBody().mensaje());
    }

    @Test
    @DisplayName("Un formato invalido que no es enum se informa como JSON no valido")
    void formatoInvalidoQueNoEsEnumEsJsonNoValido() {
        InvalidFormatException formato = InvalidFormatException.from(null, "no es numero", "abc", Long.class);

        ResponseEntity<ErrorResponse> respuesta = manejador.jsonInvalido(jsonIlegible(formato),
                solicitud("POST", "/api/reportes"));

        assertEquals(400, respuesta.getStatusCode().value());
        assertEquals("El cuerpo de la solicitud no es un JSON valido", respuesta.getBody().mensaje());
    }

    @Test
    @DisplayName("Un JSON ilegible sin causa conocida responde 400")
    void jsonIlegibleSinCausaResponde400() {
        ResponseEntity<ErrorResponse> respuesta = manejador.jsonInvalido(jsonIlegible(null),
                solicitud("PUT", "/api/reportes/1"));

        assertEquals(400, respuesta.getStatusCode().value());
        assertEquals("El cuerpo de la solicitud no es un JSON valido", respuesta.getBody().mensaje());
    }

    @Test
    @DisplayName("Una solicitud invalida del negocio responde 400 con su mensaje")
    void solicitudInvalidaResponde400() {
        ResponseEntity<ErrorResponse> respuesta = manejador.solicitudInvalida(
                new SolicitudInvalidaException("El reporte no corresponde"), solicitud("POST", "/api/sanciones"));

        assertEquals(400, respuesta.getStatusCode().value());
        assertEquals("Bad Request", respuesta.getBody().error());
        assertEquals("El reporte no corresponde", respuesta.getBody().mensaje());
    }

    @Test
    @DisplayName("Cualquier otro error responde 500 con un mensaje generico")
    void errorGeneralResponde500() {
        ResponseEntity<ErrorResponse> respuesta = manejador.general(new RuntimeException("detalle interno"),
                solicitud("GET", "/api/sanciones"));

        assertEquals(500, respuesta.getStatusCode().value());
        assertEquals("Internal Server Error", respuesta.getBody().error());
        assertEquals("Ocurrio un error interno en el servidor", respuesta.getBody().mensaje());
    }
}
