package org.basadrito.app.feature.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import basadrito.app.shared.generated.resources.Res
import basadrito.app.shared.generated.resources.app_icon_black
import basadrito.app.shared.generated.resources.app_icon_blue
import basadrito.app.shared.generated.resources.app_icon_purple
import basadrito.app.shared.generated.resources.app_icon_red
import kotlinx.coroutines.launch
import org.basadrito.app.designsystem.AppIconVariant
import org.basadrito.app.designsystem.LocalAppIconPreferences
import org.jetbrains.compose.resources.painterResource

@Composable
internal fun MobileAppIconChoice() {
    val preferences = LocalAppIconPreferences.current ?: return
    val selected by preferences.icon.collectAsState()
    val scope = rememberCoroutineScope()
    var changing by remember(preferences) { mutableStateOf(false) }
    var failed by remember(preferences) { mutableStateOf(false) }

    Column(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("Icono de la aplicación", style = MaterialTheme.typography.titleSmall)
        Text(
            preferences.description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            preferences.options.forEach { choice ->
                FilterChip(
                    selected = selected == choice,
                    enabled = !changing,
                    onClick = {
                        if (choice != selected && !changing) {
                            failed = false
                            changing = true
                            scope.launch {
                                try {
                                    failed = !preferences.setIcon(choice)
                                } finally {
                                    changing = false
                                }
                            }
                        }
                    },
                    label = { Text(choice.label) },
                    leadingIcon = { AppIconPreview(choice) },
                )
            }
        }
        if (failed) {
            Text(
                "No se pudo cambiar el icono. Inténtalo de nuevo.",
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
private fun AppIconPreview(choice: AppIconVariant) {
    val resource = when (choice) {
        AppIconVariant.ORIGINAL -> return
        AppIconVariant.BLACK -> Res.drawable.app_icon_black
        AppIconVariant.RED -> Res.drawable.app_icon_red
        AppIconVariant.BLUE -> Res.drawable.app_icon_blue
        AppIconVariant.PURPLE -> Res.drawable.app_icon_purple
    }
    Image(
        painter = painterResource(resource),
        contentDescription = null,
        modifier = Modifier.size(22.dp).clip(RoundedCornerShape(5.dp)),
    )
}
