package org.basadrito.app.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Encabezado de tarjeta de ajustes: icono en placa accent + título y subtítulo. */
@Composable
fun SettingsCardHeader(
    title: String,
    subtitle: String,
    icon: @Composable (Color) -> Unit,
) {
    val palette = LocalGlassPalette.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(38.dp).clip(RoundedCornerShape(13.dp)).background(palette.accentSoft),
            contentAlignment = Alignment.Center,
        ) {
            icon(palette.accent)
        }
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                title,
                color = palette.strong,
                fontSize = 16.sp,
                lineHeight = 21.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(subtitle, color = palette.muted, fontSize = 12.sp, lineHeight = 17.sp)
        }
    }
}

/** Fila de ajuste: título + descripción a la izquierda y control a la derecha. */
@Composable
fun SettingsRowLayout(
    title: String,
    subtitle: String,
    control: @Composable () -> Unit,
) {
    val palette = LocalGlassPalette.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            Modifier.weight(1f).padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                title,
                color = palette.strong,
                fontSize = 14.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.Medium,
            )
            Text(subtitle, color = palette.muted, fontSize = 12.sp, lineHeight = 17.sp)
        }
        control()
    }
}

/** Nota al pie de una tarjeta de ajustes; accent por defecto, atenuada para texto neutro. */
@Composable
fun SettingsNote(text: String, muted: Boolean = false) {
    val palette = LocalGlassPalette.current
    Text(
        text,
        Modifier.fillMaxWidth().padding(top = 4.dp),
        color = if (muted) palette.faint else palette.accent,
        fontSize = 11.sp,
        lineHeight = 15.sp,
    )
}

/** Switch de Material con la paleta glass; para filas de ajustes y tarjetas. */
@Composable
fun SettingsSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalGlassPalette.current
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        colors =
            SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = palette.accent,
                checkedBorderColor = Color.Transparent,
                uncheckedThumbColor = palette.muted,
                uncheckedTrackColor = palette.track,
                uncheckedBorderColor = palette.cardBorder,
            ),
    )
}
