package org.basadrito.app.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import basadrito.app.shared.generated.resources.Res
import basadrito.app.shared.generated.resources.settings_back
import org.jetbrains.compose.resources.painterResource

val LocalWindowControlsInset = staticCompositionLocalOf { 0.dp }

/** Only the controls stay pinned; the caller scrolls the backdrop and its cards. */
@Composable
fun FeatureScreen(title: String, onBack: (() -> Unit)? = null, subtitle: String? = null,
    scrolled: Boolean = false, home: Boolean = false, onNotifications: (() -> Unit)? = null,
    unreadCount: Int = 0, background: Color = MaterialTheme.colorScheme.background, content: @Composable () -> Unit) {
    val center = LocalNotificationCenter.current
    Box(Modifier.fillMaxSize().background(background)) {
        content()
        Surface(color = if (scrolled) MaterialTheme.colorScheme.background else Color.Transparent,
            shadowElevation = if (scrolled) 2.dp else 0.dp) {
            FeatureHeader(title, onBack, subtitle, scrolled, home, onNotifications ?: center?.let { { it.open = true } },
                if (onNotifications != null) unreadCount else center?.unread ?: 0)
        }
    }
}

@Composable
fun FeatureBackdrop(modifier: Modifier = Modifier, home: Boolean = false) {
    val stops = if (LocalDarkAppearance.current) {
        if (home) arrayOf(0f to Color(0xFF43171C), .54f to Color(0xFF281416), 1f to Color(0xFF171113))
        else arrayOf(0f to Color(0xFF43171C), .30f to Color(0xFF321719), 1f to Color(0xFF171113))
    } else {
        if (home) arrayOf(0f to Color(0xFFFFDDD9), .54f to Color(0xFFFFC5BC), 1f to Color(0xFFF4A99F))
        else arrayOf(0f to Color(0xFFFFDDD9), .30f to Color(0xFFFFC5BC), 1f to Color(0xFFF4A99F))
    }
    Box(modifier.clip(RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp))
        .clipToBounds().background(Brush.verticalGradient(*stops))) {
        Box(Modifier.offset((-70).dp, 0.dp).requiredSize(210.dp).background(Color.White.copy(alpha = .16f), CircleShape))
        Box(Modifier.align(Alignment.TopEnd).offset(60.dp, 0.dp).requiredSize(180.dp).background(Color.White.copy(alpha = .16f), CircleShape))
    }
}

/** Native controls shared by Inicio, Cursos and Ajustes. */
@Composable
fun FeatureHeader(title: String, onBack: (() -> Unit)? = null, subtitle: String? = null, scrolled: Boolean = false,
    home: Boolean = false, onNotifications: (() -> Unit)? = null, unreadCount: Int = 0) {
    val ink = if (scrolled) MaterialTheme.colorScheme.onBackground else if (LocalDarkAppearance.current) Color(0xFFF7F7F8) else BasadritoColors.ink
    val button = Color.White.copy(alpha = if (LocalDarkAppearance.current) .20f else .72f)
    Box(Modifier.fillMaxWidth().heightIn(min = 76.dp)) {
        Row(Modifier.fillMaxWidth().padding(end = LocalWindowControlsInset.current).padding(horizontal = if (home) 24.dp else 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (onBack != null) IconButton(onClick = onBack,
                modifier = Modifier.size(44.dp).background(button, CircleShape)) {
                Icon(painterResource(Res.drawable.settings_back), "Volver", Modifier.size(22.dp), tint = ink)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                subtitle?.let { Text(it, color = ink, style = MaterialTheme.typography.labelMedium) }
                Text(title, color = ink, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            }
            BadgedBox(badge = { if (unreadCount > 0) Badge(containerColor = MaterialTheme.colorScheme.onSurface,
                contentColor = MaterialTheme.colorScheme.surface) { Text(unreadCount.toString()) } }) {
            IconButton(onClick = { onNotifications?.invoke() }, enabled = onNotifications != null,
                modifier = Modifier.size(44.dp).background(button, CircleShape).semantics {
                    contentDescription = if (onNotifications != null) "Notificaciones" else "Notificaciones, próximamente" }) {
                // A native outline avoids a remote image dependency or a fictitious unread count.
                Canvas(Modifier.size(22.dp)) {
                    val w = size.width; val h = size.height
                    val bell = Path().apply {
                        moveTo(.2f*w, .75f*h); lineTo(.28f*w, .6f*h); lineTo(.28f*w, .4f*h)
                        cubicTo(.28f*w, .08f*h, .72f*w, .08f*h, .72f*w, .4f*h)
                        lineTo(.72f*w, .6f*h); lineTo(.8f*w, .75f*h); close()
                    }
                    drawPath(bell, ink, style = Stroke(1.7.dp.toPx()))
                    drawLine(ink, Offset(.43f*w, .9f*h), Offset(.57f*w, .9f*h), 1.7.dp.toPx())
                }
            }
            }
        }
    }
}
