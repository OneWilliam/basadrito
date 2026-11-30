package org.basadrito.app.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * Interruptor de las pantallas glass (calendario y editor de agenda). Estado deshabilitado con knob
 * atenuado, accesible por descripción.
 */
@Composable
fun GlassSwitch(
    checked: Boolean,
    enabled: Boolean,
    color: Color,
    onChange: (Boolean) -> Unit,
    description: String,
) {
    val palette = LocalGlassPalette.current
    Box(
        Modifier.size(44.dp, 26.dp)
            .clip(RoundedCornerShape(50))
            .background(if (checked) color else palette.track)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = androidx.compose.ui.semantics.Role.Switch,
                onValueChange = onChange,
            )
            .semantics { contentDescription = description }
            .alpha(if (enabled) 1f else .5f),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(
            Modifier.padding(3.dp)
                .size(20.dp)
                .clip(CircleShape)
                .background(if (enabled) Color.White else palette.muted.copy(alpha = .8f))
        )
    }
}
