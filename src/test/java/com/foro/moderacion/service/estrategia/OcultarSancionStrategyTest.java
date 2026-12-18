package com.foro.moderacion.service.estrategia;

import com.foro.moderacion.exception.ConflictoException;
import com.foro.moderacion.model.Sancion;
import com.foro.moderacion.model.TipoContenido;
import com.foro.moderacion.model.TipoSancion;
import com.foro.moderacion.repository.SancionRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OcultarSancionStrategyTest {

    @Mock
    private SancionRepository sancionRepository;

    @InjectMocks
    private OcultarSancionStrategy estrategia;

    private final Jwt moderador = Jwt.withTokenValue("token").header("alg", "HS256")
            .subject("moderador").claim("uid", 2L).claim("rol", "MODERADOR").build();

    private static Sancion sancionSobreComentario() {
        Sancion sancion = new Sancion();
        sancion.setId(10L);
        sancion.setTipoContenido(TipoContenido.COMENTARIO);
        sancion.setIdContenido(6L);
        return sancion;
    }

    @Test
    @DisplayName("Ocultar corresponde al tipo OCULTAR y bloquea el contenido")
    void ocultarEsDelTipoOcultarYBloquea() {
        assertEquals(TipoSancion.OCULTAR, estrategia.tipo());
        assertTrue(estrategia.bloqueaContenido());
    }

    @Test
    @DisplayName("Se puede ocultar un contenido que no esta marcado para eliminacion")
    void ocultarContenidoSinEliminacionActiva() {
        when(sancionRepository.existeActiva(TipoContenido.COMENTARIO, 6L, Set.of(TipoSancion.ELIMINAR), 10L))
                .thenReturn(false);

        assertDoesNotThrow(() -> estrategia.aplicar(sancionSobreComentario(), moderador));
    }

    @Test
    @DisplayName("Ocultar un contenido ya marcado para eliminacion lanza conflicto")
    void ocultarContenidoYaEliminadoLanzaConflicto() {
        when(sancionRepository.existeActiva(TipoContenido.COMENTARIO, 6L, Set.of(TipoSancion.ELIMINAR), 10L))
                .thenReturn(true);

        ConflictoException error = assertThrows(ConflictoException.class,
                () -> estrategia.aplicar(sancionSobreComentario(), moderador));
        assertEquals("El COMENTARIO 6 ya esta marcado para eliminacion; ocultarlo no tiene efecto", error.getMessage());
    }
}
