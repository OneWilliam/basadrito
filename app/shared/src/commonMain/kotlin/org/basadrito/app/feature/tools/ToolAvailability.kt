package org.basadrito.app.feature.tools

/**
 * Interfaces que la app todavía no puede sostener con datos reales. Se ocultan de la navegación en
 * lugar de mostrarse deshabilitadas; al cambiar el flag vuelven sin tocar el diseño.
 *
 * - CAMPUS_MAP: el mapa es decorativo hasta que Intranet reporte aulas y laboratorios.
 * - COMMUNITIES: no existe servicio de grupos todavía.
 * - PROGRESS: avance curricular aún no tiene destino en la app.
 */
internal object ToolAvailability {
    const val CAMPUS_MAP = false
    const val COMMUNITIES = false
    const val PROGRESS = false
}
