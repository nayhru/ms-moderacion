package com.foro.moderacion.dto;

import com.foro.moderacion.model.Sancion;
import com.foro.moderacion.model.TipoContenido;

// Resumen publico de un tema o comentario que el foro no debe mostrar
public record ContenidoBaneadoResponse(
        TipoContenido tipoContenido,
        Long idContenido,
        Long sancionId,
        String motivo) {

    public static ContenidoBaneadoResponse desde(Sancion sancion) {
        return new ContenidoBaneadoResponse(
                sancion.getTipoContenido(),
                sancion.getIdContenido(),
                sancion.getId(),
                sancion.getMotivo());
    }
}
