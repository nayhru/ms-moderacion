package com.foro.moderacion.service;

import com.foro.moderacion.exception.AccesoDenegadoException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PermisosTest {

    private static Jwt token(Object uid, String rol) {
        return Jwt.withTokenValue("token").header("alg", "HS256")
                .subject("usuario").claim("uid", uid).claim("rol", rol).build();
    }

    @Test
    @DisplayName("El id del usuario se lee del claim uid aunque venga como entero")
    void idUsuarioSeLeeDelClaimUid() {
        assertEquals(15L, Permisos.idUsuario(token(15, "USUARIO")));
        assertEquals(16L, Permisos.idUsuario(token(16L, "USUARIO")));
    }

    @Test
    @DisplayName("Solo MODERADOR y ADMIN se consideran gestores")
    void soloModeradorYAdminSonGestores() {
        assertTrue(Permisos.esGestor(token(1L, "ADMIN")));
        assertTrue(Permisos.esGestor(token(1L, "MODERADOR")));
        assertFalse(Permisos.esGestor(token(1L, "USUARIO")));
        // Un token sin el claim rol no es gestor (y no provoca un error interno)
        assertFalse(Permisos.esGestor(Jwt.withTokenValue("token").header("alg", "HS256").subject("usuario").claim("uid", 1L).build()));
    }

    @Test
    @DisplayName("El autor del contenido puede gestionarlo aunque no sea moderador")
    void elAutorPuedeGestionarSuContenido() {
        assertDoesNotThrow(() -> Permisos.validarAutorOGestor(7L, token(7L, "USUARIO")));
    }

    @Test
    @DisplayName("Un moderador puede gestionar contenido ajeno")
    void unGestorPuedeGestionarContenidoAjeno() {
        assertDoesNotThrow(() -> Permisos.validarAutorOGestor(7L, token(2L, "MODERADOR")));
    }

    @Test
    @DisplayName("Un usuario comun no puede gestionar contenido ajeno")
    void unUsuarioNoPuedeGestionarContenidoAjeno() {
        AccesoDenegadoException error = assertThrows(AccesoDenegadoException.class,
                () -> Permisos.validarAutorOGestor(7L, token(3L, "USUARIO")));
        assertEquals("Solo el autor, un MODERADOR o un ADMIN pueden realizar esta accion", error.getMessage());
    }
}
