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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdvertenciaSancionStrategyTest {

    @Mock
    private SancionRepository sancionRepository;

    @InjectMocks
    private AdvertenciaSancionStrategy estrategia;

    private final Jwt moderador = Jwt.withTokenValue("token").header("alg", "HS256")
            .subject("moderador").claim("uid", 2L).claim("rol", "MODERADOR").build();

    private static Sancion sancionSobreTema() {
        Sancion sancion = new Sancion();
        sancion.setTipoContenido(TipoContenido.TEMA);
        sancion.setIdContenido(4L);
        return sancion;
    }

    @Test
    @DisplayName("La advertencia corresponde al tipo ADVERTENCIA y deja visible el contenido")
    void advertenciaEsDelTipoAdvertenciaYNoBloquea() {
        assertEquals(TipoSancion.ADVERTENCIA, estrategia.tipo());
        assertFalse(estrategia.bloqueaContenido());
    }

    @Test
    @DisplayName("Se puede advertir un contenido visible")
    void advertirContenidoVisible() {
        when(sancionRepository.existeActiva(TipoContenido.TEMA, 4L,
                Set.of(TipoSancion.OCULTAR, TipoSancion.ELIMINAR), null)).thenReturn(false);

        assertDoesNotThrow(() -> estrategia.aplicar(sancionSobreTema(), moderador));
    }

    @Test
    @DisplayName("Advertir un contenido ya oculto o eliminado lanza conflicto")
    void advertirContenidoOcultoLanzaConflicto() {
        when(sancionRepository.existeActiva(TipoContenido.TEMA, 4L,
                Set.of(TipoSancion.OCULTAR, TipoSancion.ELIMINAR), null)).thenReturn(true);

        ConflictoException error = assertThrows(ConflictoException.class,
                () -> estrategia.aplicar(sancionSobreTema(), moderador));
        assertEquals("El TEMA 4 ya esta oculto o eliminado; una advertencia no tiene efecto", error.getMessage());
    }
}
