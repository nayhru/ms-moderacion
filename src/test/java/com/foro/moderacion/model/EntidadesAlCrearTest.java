package com.foro.moderacion.model;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Valores por defecto que asignan las entidades justo antes de guardarse (@PrePersist)
class EntidadesAlCrearTest {

    @Test
    @DisplayName("Un reporte nuevo sin estado queda PENDIENTE y con fecha de creacion")
    void reporteNuevoQuedaPendiente() {
        Reporte reporte = new Reporte();

        reporte.alCrear();

        assertEquals(EstadoReporte.PENDIENTE, reporte.getEstado());
        assertNotNull(reporte.getFechaCreacion());
    }

    @Test
    @DisplayName("Un reporte que ya trae estado lo conserva al guardarse")
    void reporteConEstadoLoConserva() {
        Reporte reporte = new Reporte();
        reporte.setEstado(EstadoReporte.RESUELTO);

        reporte.alCrear();

        assertEquals(EstadoReporte.RESUELTO, reporte.getEstado());
    }

    @Test
    @DisplayName("Una sancion nueva queda activa y con fecha de creacion")
    void sancionNuevaQuedaActiva() {
        Sancion sancion = new Sancion();

        sancion.alCrear();

        assertTrue(sancion.isActiva());
        assertNotNull(sancion.getFechaCreacion());
    }
}
