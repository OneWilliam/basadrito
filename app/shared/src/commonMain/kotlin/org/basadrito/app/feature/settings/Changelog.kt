package org.basadrito.app.feature.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import basadrito.app.shared.generated.resources.*
import org.basadrito.app.feature.onboarding.OnboardingPreferences
import org.jetbrains.compose.resources.*

private val versions = listOf("0.1.0-beta.10", "0.1.0-beta.8", "0.1.0-beta.7", "0.1.0-beta.6", "0.1.0-beta.5", "0.1.0-beta.4")
private val imagePattern = Regex("""!\[(.*?)\]\(([^)]+)\)""")

@Composable
internal fun ReleaseWelcome(preferences: OnboardingPreferences) {
    val version =
        LocalAppUpdateControls.current?.version?.removePrefix("v")?.substringBefore('+') ?: return
    var visible by
        remember(version, preferences) {
            mutableStateOf(version in versions && preferences.lastRelease() != version)
        }
    if (visible)
        ReleaseHistory(version) {
            preferences.markRelease(version)
            visible = false
        }
}

@Composable
internal fun ReleaseHistoryButton() {
    var visible by remember { mutableStateOf(false) }
    TextButton(onClick = { visible = true }) { Text("Ver novedades") }
    if (visible) ReleaseHistory(versions.first()) { visible = false }
}

@OptIn(ExperimentalResourceApi::class)
@Composable
private fun ReleaseHistory(initial: String, close: () -> Unit) {
    Dialog(close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        ReleasePanel(initial, close)
    }
}

@OptIn(ExperimentalResourceApi::class)
@Composable
internal fun ReleasePanel(initial: String, close: () -> Unit) {
    var version by remember { mutableStateOf(initial) }
    Surface(
        Modifier.safeDrawingPadding()
            .padding(16.dp)
            .widthIn(max = 860.dp)
            .fillMaxWidth()
            .heightIn(max = 720.dp)
            .fillMaxHeight(),
        shape = MaterialTheme.shapes.extraLarge,
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Novedades", style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = close) { Text("Cerrar") }
            }
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                val wide = maxWidth >= 580.dp
                Column {
                    if (!wide) {
                        var menu by remember { mutableStateOf(false) }
                        Box {
                            OutlinedButton({ menu = true }, Modifier.fillMaxWidth()) {
                                Text("Versión $version · Cambiar")
                            }
                            DropdownMenu(menu, { menu = false }) {
                                versions.forEach { item ->
                                    DropdownMenuItem(
                                        { Text(item) },
                                        {
                                            version = item
                                            menu = false
                                        },
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                    Row(
                        Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        if (wide) {
                            LazyColumn(Modifier.width(156.dp)) {
                                items(versions) { item ->
                                    NavigationDrawerItem(
                                        label = { Text(item) },
                                        selected = version == item,
                                        onClick = { version = item },
                                    )
                                }
                            }
                            VerticalDivider()
                        }
                        key(version) {
                            val notes by
                                produceState<String?>(null) {
                                    value =
                                        Res.readBytes("files/changelog/$version.md")
                                            .decodeToString()
                                }
                            Column(
                                Modifier.weight(1f).verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                ReleaseCover(version)
                                notes?.let { ReleaseNoteContent(it) } ?: LinearProgressIndicator()
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ReleaseCover(version: String) {
    val label =
        when (version) {
            "0.1.0-beta.10" -> "Iconos y avisos en móvil"
            "0.1.0-beta.8" -> "Tu semana y tu aula"
            "0.1.0-beta.7" -> "Consultor académico"
            "0.1.0-beta.6" -> "Búsqueda global"
            "0.1.0-beta.5" -> "Personas y mensajes"
            else -> "Tu aula virtual"
        }
    val colors = MaterialTheme.colorScheme
    Surface(
        Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = colors.surfaceContainerHigh,
    ) {
        Box {
            org.basadrito.app.designsystem.Dither(Modifier.matchParentSize(), hero = true)
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                Surface(shape = MaterialTheme.shapes.large, color = colors.surface) {
                    Text(
                        "v$version",
                        Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
                Text(
                    label,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.onSurface,
                )
            }
        }
    }
}

@Composable
internal fun ReleaseNoteContent(markdown: String) {
    markdown
        .lineSequence()
        .filter { it.isNotBlank() }
        .forEach { line ->
            val match = imagePattern.matchEntire(line)
            val asset =
                when (match?.groupValues?.get(2)) {
                    "tour_search.png" -> Res.drawable.tour_search
                    "tour_mcp.png" -> Res.drawable.tour_mcp
                    "tour_course_desktop.png" -> Res.drawable.tour_course_desktop
                    "tour_settings_mobile.png" -> Res.drawable.tour_settings_mobile
                    else -> null
                }
            if (asset != null && match != null) {
                val painter = painterResource(asset)
                val label = match.groupValues[1]
                var expanded by remember { mutableStateOf(false) }
                Image(
                    painter,
                    label,
                    Modifier.fillMaxWidth().heightIn(max = 260.dp).clickable { expanded = true },
                )
                if (expanded)
                    Dialog(
                        { expanded = false },
                        properties = DialogProperties(usePlatformDefaultWidth = false),
                    ) {
                        Image(painter, label, Modifier.fillMaxSize().clickable { expanded = false })
                    }
            } else {
                val heading = line.startsWith("#")
                val bullet = line.startsWith("- ")
                val body = line.removePrefix("- ").trimStart('#').trimStart()
                Row(
                    Modifier.fillMaxWidth().padding(top = if (heading) 10.dp else 0.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (bullet)
                        Text(
                            "•",
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.titleMedium,
                        )
                    Text(
                        buildAnnotatedString {
                            body.split("**").forEachIndexed { index, part ->
                                if (index % 2 == 0) append(part)
                                else
                                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                                        append(part)
                                    }
                            }
                        },
                        Modifier.weight(1f),
                        style =
                            if (heading) MaterialTheme.typography.titleLarge
                            else MaterialTheme.typography.bodyMedium,
                        fontWeight = if (heading) FontWeight.SemiBold else null,
                    )
                }
            }
        }
}
