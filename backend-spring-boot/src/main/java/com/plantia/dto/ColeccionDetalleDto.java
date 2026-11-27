package com.plantia.dto;

import java.util.List;

/** Detalle de un item de la coleccion con sus cuidados. */
public record ColeccionDetalleDto(
        ColeccionItemDto item,
        List<CuidadoSeccionDto> cuidados,
        /** Rasgos para dibujar su gemela pixel (del escaneo guardado); no se envia si no hay. */
        @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
        java.util.Map<String, Object> apariencia
) {
    /** Compatibilidad: detalle sin apariencia. */
    public ColeccionDetalleDto(ColeccionItemDto item, List<CuidadoSeccionDto> cuidados) {
        this(item, cuidados, null);
    }
}
