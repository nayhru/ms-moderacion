package com.foro.moderacion.service;

import com.foro.moderacion.dto.ReporteEstadoRequest;
import com.foro.moderacion.dto.ReporteRequest;
import com.foro.moderacion.dto.ReporteResponse;
import com.foro.moderacion.exception.ConflictoException;
import com.foro.moderacion.exception.RecursoNoEncontradoException;
import com.foro.moderacion.model.EstadoReporte;
import com.foro.moderacion.model.Reporte;
import com.foro.moderacion.model.TipoContenido;
import com.foro.moderacion.repository.ReporteRepository;
import com.foro.moderacion.repository.SancionRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReporteServiceImplTest {

    @Mock
    private ReporteRepository reporteRepository;

    @Mock
    private SancionRepository sancionRepository;

    @InjectMocks
    private ReporteServiceImpl reporteService;

    private final Jwt usuario = Jwt.withTokenValue("token").header("alg", "HS256")
            .subject("lector").claim("uid", 5L).claim("rol", "USUARIO").build();

    private final Jwt moderador = Jwt.withTokenValue("token").header("alg", "HS256")
            .subject("moderador").claim("uid", 2L).claim("rol", "MODERADOR").build();

    private static Reporte reporte(long id, EstadoReporte estado) {
        Reporte reporte = new Reporte();
        reporte.setId(id);
        reporte.setTipoContenido(TipoContenido.COMENTARIO);
        reporte.setIdContenido(12L);
        reporte.setMotivo("Lenguaje ofensivo contra otro usuario");
        reporte.setUsuarioId(5L);
        reporte.setAutorReporte("lector");
        reporte.setEstado(estado);
        reporte.setFechaCreacion(LocalDateTime.of(2026, 12, 1, 10, 30));
        return reporte;
    }

    @Test
    @DisplayName("Sin filtro de estado lista todos los reportes ordenados por fecha")
    void listarSinFiltroDevuelveTodosLosReportes() {
        when(reporteRepository.findAllByOrderByFechaCreacionDesc())
                .thenReturn(List.of(reporte(1, EstadoReporte.PENDIENTE), reporte(2, EstadoReporte.RESUELTO)));

        List<ReporteResponse> reportes = reporteService.getReportes(null);

        assertEquals(2, reportes.size());
        assertEquals(1L, reportes.get(0).id());
        assertEquals(EstadoReporte.RESUELTO, reportes.get(1).estado());
        verify(reporteRepository, never()).findByEstadoOrderByFechaCreacionDesc(any());
    }

    @Test
    @DisplayName("Con filtro de estado lista solo los reportes de ese estado")
    void listarConFiltroUsaLaConsultaPorEstado() {
        when(reporteRepository.findByEstadoOrderByFechaCreacionDesc(EstadoReporte.PENDIENTE))
                .thenReturn(List.of(reporte(3, EstadoReporte.PENDIENTE)));

        List<ReporteResponse> reportes = reporteService.getReportes(EstadoReporte.PENDIENTE);

        assertEquals(1, reportes.size());
        assertEquals(EstadoReporte.PENDIENTE, reportes.get(0).estado());
        verify(reporteRepository, never()).findAllByOrderByFechaCreacionDesc();
    }

    @Test
    @DisplayName("Buscar un reporte existente devuelve todos sus datos")
    void buscarPorIdDevuelveElReporteMapeado() {
        when(reporteRepository.findById(4L)).thenReturn(Optional.of(reporte(4, EstadoReporte.PENDIENTE)));

        ReporteResponse respuesta = reporteService.getReporteById(4L);

        assertEquals(4L, respuesta.id());
        assertEquals(TipoContenido.COMENTARIO, respuesta.tipoContenido());
        assertEquals(12L, respuesta.idContenido());
        assertEquals("Lenguaje ofensivo contra otro usuario", respuesta.motivo());
        assertEquals(5L, respuesta.usuarioId());
        assertEquals("lector", respuesta.autorReporte());
        assertEquals(LocalDateTime.of(2026, 12, 1, 10, 30), respuesta.fechaCreacion());
    }

    @Test
    @DisplayName("Buscar un reporte que no existe lanza RecursoNoEncontradoException")
    void buscarPorIdInexistenteLanzaNoEncontrado() {
        when(reporteRepository.findById(99L)).thenReturn(Optional.empty());

        RecursoNoEncontradoException error = assertThrows(RecursoNoEncontradoException.class,
                () -> reporteService.getReporteById(99L));
        assertEquals("No existe el reporte con id 99", error.getMessage());
    }

    @Test
    @DisplayName("Un reporte nuevo se guarda con el usuario y el autor tomados del token")
    void crearReporteNuevoGuardaLosDatosDelToken() {
        when(reporteRepository.existsByTipoContenidoAndIdContenidoAndUsuarioIdAndEstado(
                TipoContenido.TEMA, 8L, 5L, EstadoReporte.PENDIENTE)).thenReturn(false);
        when(reporteRepository.save(any(Reporte.class))).thenAnswer(llamada -> {
            Reporte guardado = llamada.getArgument(0);
            guardado.setId(20L);
            guardado.setEstado(EstadoReporte.PENDIENTE);
            return guardado;
        });

        ReporteResponse respuesta = reporteService.createReporte(
                new ReporteRequest(TipoContenido.TEMA, 8L, "Spam repetido en el tema"), usuario);

        ArgumentCaptor<Reporte> captor = ArgumentCaptor.forClass(Reporte.class);
        verify(reporteRepository).save(captor.capture());
        Reporte enviado = captor.getValue();
        assertEquals(TipoContenido.TEMA, enviado.getTipoContenido());
        assertEquals(8L, enviado.getIdContenido());
        assertEquals("Spam repetido en el tema", enviado.getMotivo());
        assertEquals(5L, enviado.getUsuarioId());
        assertEquals("lector", enviado.getAutorReporte());
        assertEquals(20L, respuesta.id());
        assertEquals(EstadoReporte.PENDIENTE, respuesta.estado());
    }

    @Test
    @DisplayName("Un usuario no puede repetir un reporte pendiente sobre el mismo contenido")
    void crearReporteDuplicadoLanzaConflicto() {
        when(reporteRepository.existsByTipoContenidoAndIdContenidoAndUsuarioIdAndEstado(
                TipoContenido.TEMA, 8L, 5L, EstadoReporte.PENDIENTE)).thenReturn(true);

        ConflictoException error = assertThrows(ConflictoException.class, () -> reporteService.createReporte(
                new ReporteRequest(TipoContenido.TEMA, 8L, "Spam repetido en el tema"), usuario));
        assertEquals("Ya tienes un reporte pendiente sobre el TEMA 8", error.getMessage());
        verify(reporteRepository, never()).save(any());
    }

    @Test
    @DisplayName("Resolver un reporte cambia su estado aunque tenga una sancion activa")
    void resolverReporteNoConsultaSanciones() {
        Reporte pendiente = reporte(6, EstadoReporte.PENDIENTE);
        when(reporteRepository.findById(6L)).thenReturn(Optional.of(pendiente));

        ReporteResponse respuesta = reporteService.updateEstado(6L,
                new ReporteEstadoRequest(EstadoReporte.RESUELTO), moderador);

        assertEquals(EstadoReporte.RESUELTO, respuesta.estado());
        assertEquals(EstadoReporte.RESUELTO, pendiente.getEstado());
        verify(sancionRepository, never()).existsByReporteIdAndActivaTrue(anyLong());
    }

    @Test
    @DisplayName("Descartar un reporte sin sanciones activas cambia su estado a DESCARTADO")
    void descartarReporteSinSancionActiva() {
        Reporte pendiente = reporte(6, EstadoReporte.PENDIENTE);
        when(reporteRepository.findById(6L)).thenReturn(Optional.of(pendiente));
        when(sancionRepository.existsByReporteIdAndActivaTrue(6L)).thenReturn(false);

        ReporteResponse respuesta = reporteService.updateEstado(6L,
                new ReporteEstadoRequest(EstadoReporte.DESCARTADO), moderador);

        assertEquals(EstadoReporte.DESCARTADO, respuesta.estado());
    }

    @Test
    @DisplayName("No se puede descartar ni reabrir un reporte con una sancion activa")
    void cambiarReporteConSancionActivaLanzaConflicto() {
        Reporte resuelto = reporte(6, EstadoReporte.RESUELTO);
        when(reporteRepository.findById(6L)).thenReturn(Optional.of(resuelto));
        when(sancionRepository.existsByReporteIdAndActivaTrue(6L)).thenReturn(true);

        ConflictoException error = assertThrows(ConflictoException.class, () -> reporteService.updateEstado(6L,
                new ReporteEstadoRequest(EstadoReporte.PENDIENTE), moderador));
        assertTrue(error.getMessage().contains("tiene una sancion activa"));
        assertEquals(EstadoReporte.RESUELTO, resuelto.getEstado());
    }

    @Test
    @DisplayName("Cambiar el estado de un reporte inexistente lanza RecursoNoEncontradoException")
    void cambiarEstadoDeReporteInexistenteLanzaNoEncontrado() {
        when(reporteRepository.findById(50L)).thenReturn(Optional.empty());

        assertThrows(RecursoNoEncontradoException.class, () -> reporteService.updateEstado(50L,
                new ReporteEstadoRequest(EstadoReporte.DESCARTADO), moderador));
    }

    @Test
    @DisplayName("Un reporte sin sanciones asociadas se elimina")
    void eliminarReporteSinSanciones() {
        Reporte existente = reporte(9, EstadoReporte.DESCARTADO);
        when(reporteRepository.findById(9L)).thenReturn(Optional.of(existente));
        when(sancionRepository.existsByReporteId(9L)).thenReturn(false);

        reporteService.deleteReporte(9L, moderador);

        verify(reporteRepository).delete(existente);
    }

    @Test
    @DisplayName("Un reporte con sanciones asociadas no se puede eliminar")
    void eliminarReporteConSancionesLanzaConflicto() {
        when(reporteRepository.findById(9L)).thenReturn(Optional.of(reporte(9, EstadoReporte.RESUELTO)));
        when(sancionRepository.existsByReporteId(9L)).thenReturn(true);

        assertThrows(ConflictoException.class, () -> reporteService.deleteReporte(9L, moderador));
        verify(reporteRepository, never()).delete(any());
    }

    @Test
    @DisplayName("Eliminar un reporte inexistente lanza RecursoNoEncontradoException")
    void eliminarReporteInexistenteLanzaNoEncontrado() {
        when(reporteRepository.findById(9L)).thenReturn(Optional.empty());

        assertThrows(RecursoNoEncontradoException.class, () -> reporteService.deleteReporte(9L, moderador));
        verify(reporteRepository, never()).delete(any());
    }
}
