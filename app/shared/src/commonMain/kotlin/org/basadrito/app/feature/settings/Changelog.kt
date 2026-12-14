package org.basadrito.app.feature.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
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

private val versions = listOf("0.1.0-beta.5", "0.1.0-beta.4")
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
    var version by remember { mutableStateOf(initial) }
    Dialog(close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            Modifier.safeDrawingPadding()
                .padding(16.dp)
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .heightIn(max = 720.dp),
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
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    versions.forEach { item ->
                        FilterChip(version == item, { version = item }, { Text(item) })
                    }
                }
                key(version) {
                    val notes by
                        produceState<String?>(null) {
                            value = Res.readBytes("files/changelog/$version.md").decodeToString()
                        }
                    Column(
                        Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        notes?.let { ReleaseNoteContent(it) } ?: LinearProgressIndicator()
                    }
                }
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
                val body =
                    line.trimStart('#').trimStart().let {
                        if (it.startsWith("- ")) "• " + it.drop(2) else it
                    }
                Text(
                    buildAnnotatedString {
                        body.split("**").forEachIndexed { index, part ->
                            if (index % 2 == 1)
                                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(part) }
                            else append(part)
                        }
                    },
                    style =
                        if (heading) MaterialTheme.typography.titleMedium
                        else MaterialTheme.typography.bodyMedium,
                )
            }
        }
}
