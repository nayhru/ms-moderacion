package com.foro.moderacion.service;

import com.foro.moderacion.dto.EstadoContenidoResponse;
import com.foro.moderacion.dto.SancionRequest;
import com.foro.moderacion.dto.SancionResponse;
import com.foro.moderacion.dto.SancionUpdateRequest;
import com.foro.moderacion.exception.ConflictoException;
import com.foro.moderacion.exception.RecursoNoEncontradoException;
import com.foro.moderacion.exception.SolicitudInvalidaException;
import com.foro.moderacion.model.EstadoReporte;
import com.foro.moderacion.model.Reporte;
import com.foro.moderacion.model.Sancion;
import com.foro.moderacion.model.TipoContenido;
import com.foro.moderacion.model.TipoSancion;
import com.foro.moderacion.repository.ReporteRepository;
import com.foro.moderacion.repository.SancionRepository;
import com.foro.moderacion.service.estrategia.SancionFactory;
import com.foro.moderacion.service.estrategia.SancionStrategy;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SancionServiceImplTest {

    @Mock
    private SancionRepository sancionRepository;

    @Mock
    private ReporteRepository reporteRepository;

    @Mock
    private SancionFactory sancionFactory;

    @Mock
    private SancionStrategy estrategia;

    @InjectMocks
    private SancionServiceImpl sancionService;

    private final Jwt moderador = Jwt.withTokenValue("token").header("alg", "HS256")
            .subject("moderador").claim("uid", 2L).claim("rol", "MODERADOR").build();

    private static Reporte reporte(TipoContenido tipo, long idContenido, EstadoReporte estado) {
        Reporte reporte = new Reporte();
        reporte.setId(7L);
        reporte.setTipoContenido(tipo);
        reporte.setIdContenido(idContenido);
        reporte.setEstado(estado);
        return reporte;
    }

    @Test
    void alSancionarUnReporteQuedaResuelto() {
        Reporte pendiente = reporte(TipoContenido.TEMA, 4, EstadoReporte.PENDIENTE);
        when(reporteRepository.findById(7L)).thenReturn(Optional.of(pendiente));
        when(sancionFactory.obtener(TipoSancion.OCULTAR)).thenReturn(estrategia);
        when(sancionRepository.save(any(Sancion.class))).thenAnswer(llamada -> llamada.getArgument(0));

        sancionService.createSancion(new SancionRequest(TipoContenido.TEMA, 4L, TipoSancion.OCULTAR,
                "Tema repetido varias veces", 7L), moderador);

        assertEquals(EstadoReporte.RESUELTO, pendiente.getEstado());
        verify(estrategia).aplicar(any(Sancion.class), eq(moderador));
    }

    @Test
    void noSeDuplicaUnaSancionActivaDelMismoTipo() {
        when(sancionRepository.existeActiva(eq(TipoContenido.COMENTARIO), anyLong(), anySet(), isNull())).thenReturn(true);

        assertThrows(ConflictoException.class, () -> sancionService.createSancion(new SancionRequest(
                TipoContenido.COMENTARIO, 1L, TipoSancion.OCULTAR, "Publicidad no permitida", null), moderador));
        verify(sancionRepository, never()).save(any());
    }

    @Test
    void elReporteDebeCorresponderAlContenidoSancionado() {
        when(reporteRepository.findById(7L)).thenReturn(Optional.of(reporte(TipoContenido.COMENTARIO, 3, EstadoReporte.PENDIENTE)));

        assertThrows(SolicitudInvalidaException.class, () -> sancionService.createSancion(new SancionRequest(
                TipoContenido.TEMA, 3L, TipoSancion.OCULTAR, "Contenido fuera de las normas", 7L), moderador));
    }

    private static Sancion sancion(long id, TipoContenido tipo, long idContenido, TipoSancion tipoSancion) {
        Sancion sancion = new Sancion();
        sancion.setId(id);
        sancion.setTipoContenido(tipo);
        sancion.setIdContenido(idContenido);
        sancion.setTipoSancion(tipoSancion);
        sancion.setMotivo("Motivo " + id);
        return sancion;
    }

    @Test
    void elListadoDeBaneadosSoloIncluyeSancionesQueBloqueanYSinRepetir() {
        SancionStrategy advertencia = org.mockito.Mockito.mock(SancionStrategy.class);
        when(advertencia.bloqueaContenido()).thenReturn(false);
        when(estrategia.bloqueaContenido()).thenReturn(true);
        when(sancionFactory.obtener(TipoSancion.OCULTAR)).thenReturn(estrategia);
        when(sancionFactory.obtener(TipoSancion.ELIMINAR)).thenReturn(estrategia);
        when(sancionFactory.obtener(TipoSancion.ADVERTENCIA)).thenReturn(advertencia);
        when(sancionRepository.findByActivaTrueOrderByFechaCreacionDesc()).thenReturn(List.of(
                sancion(3, TipoContenido.TEMA, 4, TipoSancion.ELIMINAR),
                sancion(2, TipoContenido.TEMA, 4, TipoSancion.OCULTAR),
                sancion(1, TipoContenido.COMENTARIO, 7, TipoSancion.OCULTAR),
                sancion(4, TipoContenido.COMENTARIO, 8, TipoSancion.ADVERTENCIA)));

        var baneados = sancionService.getContenidoBaneado();

        assertEquals(2, baneados.size());
        assertEquals(3L, baneados.get(0).sancionId());
        assertEquals(TipoContenido.COMENTARIO, baneados.get(1).tipoContenido());
        assertEquals(7L, baneados.get(1).idContenido());
    }

    @Test
    @DisplayName("El listado de sanciones aplica los filtros y mapea cada sancion")
    void listarSancionesConFiltrosDevuelveLasRespuestas() {
        when(sancionRepository.buscar(TipoContenido.TEMA, TipoSancion.OCULTAR, true))
                .thenReturn(List.of(sancion(1, TipoContenido.TEMA, 4, TipoSancion.OCULTAR)));

        List<SancionResponse> sanciones = sancionService.getSanciones(TipoContenido.TEMA, TipoSancion.OCULTAR, true);

        assertEquals(1, sanciones.size());
        assertEquals(1L, sanciones.get(0).id());
        assertEquals("Motivo 1", sanciones.get(0).motivo());
        assertNull(sanciones.get(0).reporteId());
    }

    @Test
    @DisplayName("Buscar una sancion existente incluye el id del reporte que la origino")
    void buscarSancionPorIdIncluyeElReporte() {
        Sancion conReporte = sancion(5, TipoContenido.COMENTARIO, 9, TipoSancion.ADVERTENCIA);
        conReporte.setReporte(reporte(TipoContenido.COMENTARIO, 9, EstadoReporte.RESUELTO));
        conReporte.setModerador("moderador");
        conReporte.setActiva(true);
        when(sancionRepository.findById(5L)).thenReturn(Optional.of(conReporte));

        SancionResponse respuesta = sancionService.getSancionById(5L);

        assertEquals(5L, respuesta.id());
        assertEquals(7L, respuesta.reporteId());
        assertEquals("moderador", respuesta.moderador());
        assertTrue(respuesta.activa());
        assertEquals(TipoSancion.ADVERTENCIA, respuesta.tipoSancion());
    }

    @Test
    @DisplayName("Buscar una sancion que no existe lanza RecursoNoEncontradoException")
    void buscarSancionInexistenteLanzaNoEncontrado() {
        when(sancionRepository.findById(40L)).thenReturn(Optional.empty());

        RecursoNoEncontradoException error = assertThrows(RecursoNoEncontradoException.class,
                () -> sancionService.getSancionById(40L));
        assertEquals("No existe la sancion con id 40", error.getMessage());
    }

    @Test
    @DisplayName("Un contenido con una sancion que bloquea se informa como baneado")
    void estadoDeContenidoConSancionQueBloqueaEsBaneado() {
        when(estrategia.bloqueaContenido()).thenReturn(true);
        when(sancionFactory.obtener(TipoSancion.OCULTAR)).thenReturn(estrategia);
        when(sancionRepository.findByTipoContenidoAndIdContenidoAndActivaTrueOrderByFechaCreacionDesc(TipoContenido.TEMA, 4L))
                .thenReturn(List.of(sancion(2, TipoContenido.TEMA, 4, TipoSancion.OCULTAR)));

        EstadoContenidoResponse estado = sancionService.getEstadoContenido(TipoContenido.TEMA, 4L);

        assertTrue(estado.baneado());
        assertEquals(TipoContenido.TEMA, estado.tipoContenido());
        assertEquals(4L, estado.idContenido());
        assertEquals(1, estado.sancionesActivas().size());
    }

    @Test
    @DisplayName("Un contenido solo con advertencias sigue visible")
    void estadoDeContenidoSoloConAdvertenciaNoEstaBaneado() {
        when(estrategia.bloqueaContenido()).thenReturn(false);
        when(sancionFactory.obtener(TipoSancion.ADVERTENCIA)).thenReturn(estrategia);
        when(sancionRepository.findByTipoContenidoAndIdContenidoAndActivaTrueOrderByFechaCreacionDesc(TipoContenido.COMENTARIO, 3L))
                .thenReturn(List.of(sancion(8, TipoContenido.COMENTARIO, 3, TipoSancion.ADVERTENCIA)));

        EstadoContenidoResponse estado = sancionService.getEstadoContenido(TipoContenido.COMENTARIO, 3L);

        assertFalse(estado.baneado());
        assertEquals(1, estado.sancionesActivas().size());
    }

    @Test
    @DisplayName("Un contenido sin sanciones activas no esta baneado")
    void estadoDeContenidoSinSancionesNoEstaBaneado() {
        when(sancionRepository.findByTipoContenidoAndIdContenidoAndActivaTrueOrderByFechaCreacionDesc(TipoContenido.TEMA, 1L))
                .thenReturn(List.of());

        EstadoContenidoResponse estado = sancionService.getEstadoContenido(TipoContenido.TEMA, 1L);

        assertFalse(estado.baneado());
        assertTrue(estado.sancionesActivas().isEmpty());
    }

    @Test
    @DisplayName("Crear una sancion sin reporte aplica la estrategia y guarda al moderador del token")
    void crearSancionSinReporteAplicaLaEstrategia() {
        when(sancionFactory.obtener(TipoSancion.ADVERTENCIA)).thenReturn(estrategia);
        when(sancionRepository.save(any(Sancion.class))).thenAnswer(llamada -> {
            Sancion guardada = llamada.getArgument(0);
            guardada.setId(11L);
            guardada.setActiva(true);
            return guardada;
        });

        SancionResponse respuesta = sancionService.createSancion(new SancionRequest(TipoContenido.COMENTARIO, 3L,
                TipoSancion.ADVERTENCIA, "Tono agresivo con otros usuarios", null), moderador);

        ArgumentCaptor<Sancion> captor = ArgumentCaptor.forClass(Sancion.class);
        verify(sancionRepository).save(captor.capture());
        assertEquals("moderador", captor.getValue().getModerador());
        assertNull(captor.getValue().getReporte());
        assertEquals(11L, respuesta.id());
        assertNull(respuesta.reporteId());
        verify(reporteRepository, never()).findById(anyLong());
        verify(estrategia).aplicar(any(Sancion.class), eq(moderador));
    }

    @Test
    @DisplayName("Crear una sancion con un reporte inexistente lanza RecursoNoEncontradoException")
    void crearSancionConReporteInexistenteLanzaNoEncontrado() {
        when(reporteRepository.findById(7L)).thenReturn(Optional.empty());

        assertThrows(RecursoNoEncontradoException.class, () -> sancionService.createSancion(new SancionRequest(
                TipoContenido.TEMA, 4L, TipoSancion.OCULTAR, "Contenido fuera de las normas", 7L), moderador));
        verify(sancionRepository, never()).save(any());
    }

    @Test
    @DisplayName("El reporte debe apuntar al mismo id de contenido que se sanciona")
    void crearSancionConReporteDeOtroIdLanzaSolicitudInvalida() {
        when(reporteRepository.findById(7L)).thenReturn(Optional.of(reporte(TipoContenido.TEMA, 99, EstadoReporte.PENDIENTE)));

        SolicitudInvalidaException error = assertThrows(SolicitudInvalidaException.class,
                () -> sancionService.createSancion(new SancionRequest(TipoContenido.TEMA, 4L, TipoSancion.OCULTAR,
                        "Contenido fuera de las normas", 7L), moderador));
        assertEquals("El reporte 7 corresponde al TEMA 99, no al TEMA 4", error.getMessage());
    }

    @Test
    @DisplayName("Solo se pueden sancionar reportes pendientes")
    void crearSancionConReporteYaResueltoLanzaConflicto() {
        when(reporteRepository.findById(7L)).thenReturn(Optional.of(reporte(TipoContenido.TEMA, 4, EstadoReporte.DESCARTADO)));

        ConflictoException error = assertThrows(ConflictoException.class, () -> sancionService.createSancion(
                new SancionRequest(TipoContenido.TEMA, 4L, TipoSancion.OCULTAR, "Contenido fuera de las normas", 7L),
                moderador));
        assertTrue(error.getMessage().contains("ya esta DESCARTADO"));
        verify(sancionRepository, never()).save(any());
    }

    @Test
    @DisplayName("Si la estrategia rechaza la sancion no se guarda nada")
    void crearSancionRechazadaPorLaEstrategiaNoGuarda() {
        when(sancionFactory.obtener(TipoSancion.ELIMINAR)).thenReturn(estrategia);
        org.mockito.Mockito.doThrow(new ConflictoException("rechazada")).when(estrategia).aplicar(any(), any());

        assertThrows(ConflictoException.class, () -> sancionService.createSancion(new SancionRequest(
                TipoContenido.TEMA, 4L, TipoSancion.ELIMINAR, "Contenido ilegal en el foro", null), moderador));
        verify(sancionRepository, never()).save(any());
    }

    @Test
    @DisplayName("Editar solo el motivo no vuelve a aplicar la estrategia")
    void editarSancionConElMismoTipoSoloCambiaElMotivo() {
        Sancion activa = sancion(3, TipoContenido.TEMA, 4, TipoSancion.OCULTAR);
        activa.setActiva(true);
        when(sancionRepository.findById(3L)).thenReturn(Optional.of(activa));

        SancionResponse respuesta = sancionService.updateSancion(3L,
                new SancionUpdateRequest(TipoSancion.OCULTAR, "Motivo corregido por el moderador"), moderador);

        assertEquals("Motivo corregido por el moderador", respuesta.motivo());
        assertEquals(TipoSancion.OCULTAR, respuesta.tipoSancion());
        verify(sancionFactory, never()).obtener(any());
        verify(sancionRepository, never()).existeActiva(any(), anyLong(), anySet(), any());
    }

    @Test
    @DisplayName("Cambiar el tipo de una sancion valida duplicados y aplica la nueva estrategia")
    void editarSancionCambiandoElTipoAplicaLaNuevaEstrategia() {
        Sancion activa = sancion(3, TipoContenido.TEMA, 4, TipoSancion.ADVERTENCIA);
        activa.setActiva(true);
        when(sancionRepository.findById(3L)).thenReturn(Optional.of(activa));
        when(sancionRepository.existeActiva(TipoContenido.TEMA, 4L, java.util.Set.of(TipoSancion.OCULTAR), 3L))
                .thenReturn(false);
        when(sancionFactory.obtener(TipoSancion.OCULTAR)).thenReturn(estrategia);

        SancionResponse respuesta = sancionService.updateSancion(3L,
                new SancionUpdateRequest(TipoSancion.OCULTAR, "Se escala la sancion a ocultar"), moderador);

        assertEquals(TipoSancion.OCULTAR, respuesta.tipoSancion());
        verify(estrategia).aplicar(activa, moderador);
    }

    @Test
    @DisplayName("Cambiar el tipo a uno que ya esta activo sobre el contenido lanza conflicto")
    void editarSancionAUnTipoDuplicadoLanzaConflicto() {
        Sancion activa = sancion(3, TipoContenido.TEMA, 4, TipoSancion.ADVERTENCIA);
        activa.setActiva(true);
        when(sancionRepository.findById(3L)).thenReturn(Optional.of(activa));
        when(sancionRepository.existeActiva(TipoContenido.TEMA, 4L, java.util.Set.of(TipoSancion.OCULTAR), 3L))
                .thenReturn(true);

        assertThrows(ConflictoException.class, () -> sancionService.updateSancion(3L,
                new SancionUpdateRequest(TipoSancion.OCULTAR, "Se escala la sancion a ocultar"), moderador));
        assertEquals(TipoSancion.ADVERTENCIA, activa.getTipoSancion());
    }

    @Test
    @DisplayName("Una sancion revocada no se puede editar")
    void editarSancionRevocadaLanzaConflicto() {
        Sancion revocada = sancion(3, TipoContenido.TEMA, 4, TipoSancion.OCULTAR);
        revocada.setActiva(false);
        when(sancionRepository.findById(3L)).thenReturn(Optional.of(revocada));

        ConflictoException error = assertThrows(ConflictoException.class, () -> sancionService.updateSancion(3L,
                new SancionUpdateRequest(TipoSancion.OCULTAR, "Motivo corregido por el moderador"), moderador));
        assertEquals("La sancion 3 esta revocada y ya no se puede editar", error.getMessage());
    }

    @Test
    @DisplayName("Editar una sancion inexistente lanza RecursoNoEncontradoException")
    void editarSancionInexistenteLanzaNoEncontrado() {
        when(sancionRepository.findById(3L)).thenReturn(Optional.empty());

        assertThrows(RecursoNoEncontradoException.class, () -> sancionService.updateSancion(3L,
                new SancionUpdateRequest(TipoSancion.OCULTAR, "Motivo corregido por el moderador"), moderador));
    }

    @Test
    @DisplayName("Revocar una sancion activa quita el baneo y registra la fecha")
    void revocarSancionActivaQuitaElBaneo() {
        Sancion activa = sancion(3, TipoContenido.COMENTARIO, 7, TipoSancion.OCULTAR);
        activa.setActiva(true);
        when(sancionRepository.findById(3L)).thenReturn(Optional.of(activa));

        SancionResponse respuesta = sancionService.revocarSancion(3L, moderador);

        assertFalse(respuesta.activa());
        assertNotNull(respuesta.fechaRevocacion());
        assertFalse(activa.isActiva());
    }

    @Test
    @DisplayName("Revocar una sancion ya revocada lanza conflicto")
    void revocarSancionYaRevocadaLanzaConflicto() {
        Sancion revocada = sancion(3, TipoContenido.COMENTARIO, 7, TipoSancion.OCULTAR);
        revocada.setActiva(false);
        when(sancionRepository.findById(3L)).thenReturn(Optional.of(revocada));

        ConflictoException error = assertThrows(ConflictoException.class,
                () -> sancionService.revocarSancion(3L, moderador));
        assertEquals("La sancion 3 ya estaba revocada", error.getMessage());
    }

    @Test
    @DisplayName("Revocar una sancion inexistente lanza RecursoNoEncontradoException")
    void revocarSancionInexistenteLanzaNoEncontrado() {
        when(sancionRepository.findById(3L)).thenReturn(Optional.empty());

        assertThrows(RecursoNoEncontradoException.class, () -> sancionService.revocarSancion(3L, moderador));
    }

    @Test
    @DisplayName("Eliminar una sancion existente la borra del repositorio")
    void eliminarSancionExistente() {
        Sancion existente = sancion(3, TipoContenido.TEMA, 4, TipoSancion.ELIMINAR);
        when(sancionRepository.findById(3L)).thenReturn(Optional.of(existente));

        sancionService.deleteSancion(3L, moderador);

        verify(sancionRepository).delete(existente);
    }

    @Test
    @DisplayName("Eliminar una sancion inexistente lanza RecursoNoEncontradoException")
    void eliminarSancionInexistenteLanzaNoEncontrado() {
        when(sancionRepository.findById(3L)).thenReturn(Optional.empty());

        assertThrows(RecursoNoEncontradoException.class, () -> sancionService.deleteSancion(3L, moderador));
        verify(sancionRepository, never()).delete(any());
    }
}
