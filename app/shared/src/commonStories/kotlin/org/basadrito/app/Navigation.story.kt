package org.basadrito.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.basadrito.app.navigation.AppDestination
import org.basadrito.app.navigation.MainBottomBar
import org.jetbrains.compose.storytale.story

/** Barra inferior flotante del layout compacto; el knob elige la sección marcada. */
val `BarraInferior` by
    story(group = "Navegación") {
        val dark by parameter(false)
        val sectionName by
            parameter(
                values = listOf("Inicio", "Cursos", "Herramientas", "Calendario", "Ajustes"),
                defaultValueIndex = 0,
                label = "Sección",
            )
        val selected =
            when (sectionName) {
                "Cursos" -> AppDestination.Courses
                "Herramientas" -> AppDestination.Tools
                "Calendario" -> AppDestination.Calendar
                "Ajustes" -> AppDestination.Settings
                else -> AppDestination.Home
            }
        StoryGallery(dark) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                MainBottomBar(selected, {}, Modifier.padding(18.dp))
            }
        }
    }
