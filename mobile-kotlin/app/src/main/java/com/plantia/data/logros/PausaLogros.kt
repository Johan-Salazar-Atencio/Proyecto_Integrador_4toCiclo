package com.plantia.data.logros

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/**
 * Pausa las celebraciones de logros mientras algo ocupa toda la pantalla (el escaneo y su revelacion), como
 * `pausarCelebraciones` de la web. Los logros siguen en la cola de [GestorLogros]: solo esperan.
 *
 * Cada pantalla pausa con su propio [motivo] y lo suelta al salir: asi el paso del escaner a la revelacion no
 * deja un hueco (la ficha pausa antes de que el escaner suelte su motivo).
 */
object PausaLogros {
    private val motivos = MutableStateFlow<Set<Any>>(emptySet())

    /** Motivos activos; vacio = sin pausa. */
    val activos: StateFlow<Set<Any>> = motivos

    fun pausar(motivo: Any) = motivos.update { it + motivo }

    fun reanudar(motivo: Any) = motivos.update { it - motivo }

    val pausada: Boolean get() = motivos.value.isNotEmpty()
}
