package org.basadrito.app.gallery

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import org.basadrito.app.`BarraInferior`
import org.basadrito.app.`CourseCard`
import org.basadrito.app.`CursosScreen`
import org.basadrito.app.`DesktopStatYFormatos`
import org.basadrito.app.`GlassPieces`
import org.basadrito.app.`GlassStatusChip`
import org.basadrito.app.`GlassSwitch`
import org.basadrito.app.`HomeDesktop`
import org.basadrito.app.`LoginScreen`
import org.basadrito.app.`MoodleTaskWarnings`
import org.basadrito.app.`Onboarding`
import org.basadrito.app.`PrimaryButtonStates`
import org.basadrito.app.`ProgressRing`
import org.basadrito.app.`Promedios`
import org.basadrito.app.`SettingsPieces`
import org.basadrito.app.`TarjetaAsistencia`
import org.basadrito.app.`TarjetaClasesHoy`
import org.basadrito.app.`TarjetaCreditos`
import org.basadrito.app.`TarjetaNotas`
import org.basadrito.app.`TarjetaPendientes`
import org.basadrito.app.`TarjetaPromedio`
import org.basadrito.app.`TarjetaSemana`
import org.basadrito.app.`TarjetaUnidad`
import org.basadrito.app.`TextField`
import org.jetbrains.compose.storytale.Story
import org.jetbrains.compose.storytale.StoryParameter
import org.jetbrains.compose.storytale.storiesStorage

/** Referencias que fuerzan el registro de las historias en [storiesStorage]. */
private val knownStories: List<Story> =
    listOf(
        `PrimaryButtonStates`,
        `TextField`,
        `GlassPieces`,
        `GlassSwitch`,
        `GlassStatusChip`,
        `DesktopStatYFormatos`,
        `ProgressRing`,
        `SettingsPieces`,
        `CursosScreen`,
        `LoginScreen`,
        `Onboarding`,
        `Promedios`,
        `HomeDesktop`,
        `CourseCard`,
        `MoodleTaskWarnings`,
        `BarraInferior`,
        `TarjetaCreditos`,
        `TarjetaSemana`,
        `TarjetaNotas`,
        `TarjetaUnidad`,
        `TarjetaPromedio`,
        `TarjetaAsistencia`,
        `TarjetaClasesHoy`,
        `TarjetaPendientes`,
    )

fun main() {
    knownStories.forEach { it }
    application {
        Window(
            onCloseRequest = ::exitApplication,
            title = "Basadrito · Galería",
            state = rememberWindowState(size = DpSize(1440.dp, 920.dp)),
        ) {
            MaterialTheme(darkColorScheme()) { GalleryApp() }
        }
    }
}

@Composable
private fun GalleryApp() {
    var active by remember { mutableStateOf(storiesStorage.firstOrNull()) }
    var showCode by remember { mutableStateOf(false) }
    var showParameters by remember { mutableStateOf(true) }
    Row(Modifier.fillMaxSize().background(Color(0xFF0E0E10))) {
        StorySidebar(active) { story -> active = story }
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Row(
                Modifier.fillMaxWidth().height(46.dp).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    active?.name ?: "",
                    color = Color(0xFFF7F7F8),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.weight(1f))
                ToggleChip("Parámetros", showParameters) { showParameters = !showParameters }
                ToggleChip("Código", showCode) { showCode = !showCode }
            }
            HorizontalDivider(color = Color(0xFF232326))
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (active != null) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        active!!.content(active!!)
                    }
                }
            }
            if (showCode && active?.code?.isNotBlank() == true) {
                HorizontalDivider(color = Color(0xFF232326))
                Box(Modifier.fillMaxWidth().height(170.dp).background(Color(0xFF131316))) {
                    Text(
                        active!!.code,
                        Modifier.fillMaxSize().padding(12.dp).verticalScroll(rememberScrollState()),
                        color = Color(0xFFB4B4BA),
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        fontFamily = FontFamily.Monospace,
                    )
                }
            }
        }
        if (showParameters && active?.parameters?.isNotEmpty() == true) {
            Column(
                Modifier.width(230.dp)
                    .fillMaxHeight()
                    .background(Color(0xFF131316))
                    .verticalScroll(rememberScrollState())
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                active!!.parameters.forEach { parameter -> ParameterControl(parameter) }
            }
        }
    }
}

@Composable
private fun StorySidebar(active: Story?, onSelect: (Story) -> Unit) {
    val groups = storiesStorage.groupBy { it.group.ifBlank { "Historias" } }
    Column(
        Modifier.width(230.dp)
            .fillMaxHeight()
            .background(Color(0xFF131316))
            .verticalScroll(rememberScrollState())
            .padding(10.dp)
    ) {
        Text(
            "Galería",
            color = Color(0xFFF7F7F8),
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 10.dp),
        )
        groups.forEach { (group, stories) ->
            Text(
                group,
                color = Color(0xFF8D8D94),
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 10.dp, bottom = 4.dp),
            )
            stories.forEach { story ->
                val selected = story.id == active?.id
                Box(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) Color(0xFF5A5CD3) else Color.Transparent)
                        .clickable { onSelect(story) }
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Text(story.name, color = Color.White, fontSize = 12.sp, maxLines = 1)
                }
            }
        }
    }
}

private val Rounded = RoundedCornerShape(50)

@Composable
private fun ToggleChip(label: String, on: Boolean, onToggle: () -> Unit) {
    Text(
        label,
        Modifier.clip(Rounded)
            .background(if (on) Color(0xFF5A5CD3) else Color(0xFF1F1F23))
            .clickable(onClick = onToggle)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        color = Color.White,
        fontSize = 12.sp,
    )
}

@Composable
private fun ParameterControl(parameter: StoryParameter<*>) {
    val state = parameter.state as MutableState<Any?>
    val presetValues = parameter.values
    Column {
        Text(parameter.label ?: parameter.name, color = Color(0xFF8D8D94), fontSize = 10.sp)
        Spacer(Modifier.height(4.dp))
        if (presetValues != null && presetValues.isNotEmpty()) {
            // Un parámetro de lista guarda el ÍNDICE en state (StoryListParameterDelegate);
            // escribir el valor aqui provoca ClassCastException al leerlo el story.
            val selectedIndex = state.value as? Int ?: -1
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                presetValues.forEachIndexed { index, value ->
                    val selected = index == selectedIndex
                    Text(
                        value.toString(),
                        Modifier.clip(Rounded)
                            .background(if (selected) Color(0xFF5A5CD3) else Color(0xFF1F1F23))
                            .clickable { state.value = index }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        color = Color.White,
                        fontSize = 11.sp,
                    )
                }
            }
        } else if (parameter.type == Boolean::class) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(checked = state.value == true, onCheckedChange = { state.value = it })
                Spacer(Modifier.width(8.dp))
                Text(state.value?.toString() ?: "", color = Color(0xFFF7F7F8), fontSize = 12.sp)
            }
        } else {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFF1F1F23),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF2C2C33)),
            ) {
                androidx.compose.foundation.text.BasicTextField(
                    value = state.value?.toString() ?: "",
                    onValueChange = { text ->
                        state.value =
                            when (parameter.type) {
                                Int::class -> text.toIntOrNull()
                                Double::class -> text.toDoubleOrNull()
                                Float::class -> text.toFloatOrNull()
                                else -> text
                            }
                    },
                    singleLine = true,
                    textStyle =
                        androidx.compose.ui.text.TextStyle(
                            color = Color(0xFFF7F7F8),
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                        ),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                )
            }
        }
    }
}
