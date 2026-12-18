package com.foro.moderacion.service.estrategia;

import com.foro.moderacion.exception.AccesoDenegadoException;
import com.foro.moderacion.model.Sancion;
import com.foro.moderacion.model.TipoContenido;
import com.foro.moderacion.model.TipoSancion;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EliminarSancionStrategyTest {

    private final EliminarSancionStrategy estrategia = new EliminarSancionStrategy();

    private static Jwt token(String rol) {
        Jwt.Builder builder = Jwt.withTokenValue("token").header("alg", "HS256").subject("usuario").claim("uid", 1L);
        return rol == null ? builder.build() : builder.claim("rol", rol).build();
    }

    private static Sancion sancionSobreComentario() {
        Sancion sancion = new Sancion();
        sancion.setTipoContenido(TipoContenido.COMENTARIO);
        sancion.setIdContenido(2L);
        return sancion;
    }

    @Test
    @DisplayName("Eliminar corresponde al tipo ELIMINAR y bloquea el contenido")
    void eliminarEsDelTipoEliminarYBloquea() {
        assertEquals(TipoSancion.ELIMINAR, estrategia.tipo());
        assertTrue(estrategia.bloqueaContenido());
    }

    @Test
    @DisplayName("Un ADMIN puede aplicar la sancion ELIMINAR")
    void unAdminPuedeEliminar() {
        assertDoesNotThrow(() -> estrategia.aplicar(sancionSobreComentario(), token("ADMIN")));
    }

    @Test
    @DisplayName("Un MODERADOR no puede aplicar la sancion ELIMINAR")
    void unModeradorNoPuedeEliminar() {
        AccesoDenegadoException error = assertThrows(AccesoDenegadoException.class,
                () -> estrategia.aplicar(sancionSobreComentario(), token("MODERADOR")));
        assertEquals("Solo un ADMIN puede aplicar la sancion ELIMINAR", error.getMessage());
    }

    @Test
    @DisplayName("Un token sin rol no puede aplicar la sancion ELIMINAR")
    void unTokenSinRolNoPuedeEliminar() {
        assertThrows(AccesoDenegadoException.class, () -> estrategia.aplicar(sancionSobreComentario(), token(null)));
    }
}
