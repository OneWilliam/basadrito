package org.basadrito.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.basadrito.app.designsystem.LegendItem
import org.basadrito.app.designsystem.LocalGlassPalette
import org.basadrito.app.designsystem.ProgressRing
import org.basadrito.app.designsystem.SettingsCardHeader
import org.basadrito.app.designsystem.SettingsNote
import org.basadrito.app.designsystem.SettingsRowLayout
import org.basadrito.app.designsystem.SettingsSwitch
import org.basadrito.app.designsystem.SunIcon
import org.jetbrains.compose.storytale.story

/** Anillo de progreso con leyenda; `null` = sin datos. */
val `ProgressRing` by
    story(group = "Design System") {
        val dark by parameter(false)
        val withData by parameter(true)
        StoryGallery(dark) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                ProgressRing(
                    if (withData) 0.5905 else null,
                    Modifier.size(98.dp),
                    description = "Avance curricular de ejemplo",
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    LegendItem(LocalGlassPalette.current.accent, "Aprobados", "124")
                    LegendItem(LocalGlassPalette.current.indigo, "En curso", "—")
                    LegendItem(LocalGlassPalette.current.track, "Pendientes", "86")
                }
            }
        }
    }

/** Esqueleto de las tarjetas de Ajustes: encabezado, fila con control y nota. */
val `SettingsPieces` by
    story(group = "Design System") {
        val dark by parameter(false)
        var switched by parameter(true)
        StoryGallery(dark) {
            Column(
                Modifier.fillMaxWidth().padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                SettingsCardHeader("Apariencia", "Tema y fondo de la app") { tint ->
                    SunIcon(Modifier.size(18.dp), tint)
                }
                SettingsRowLayout(
                    "Fondo con degradado",
                    "Dibuja la malla de color detrás del contenido",
                ) {
                    SettingsSwitch(switched, onCheckedChange = { switched = it })
                }
                SettingsRowLayout("Recordatorio de asistencia", "Avisa cuando baje del límite") {
                    SettingsSwitch(true, onCheckedChange = {})
                }
                SettingsNote("El tema se guarda con tu cuenta.", muted = true)
            }
        }
    }
