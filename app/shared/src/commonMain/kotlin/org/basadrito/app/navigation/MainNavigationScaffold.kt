package org.basadrito.app.navigation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import basadrito.app.shared.generated.resources.*
import org.basadrito.app.designsystem.*
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

/**
 * Navegación compartida. En escritorio el diseño usa rieles flotantes y una cabecera
 * propia; en compacto se conserva la barra inferior nativa.
 */
@Composable
internal fun MainNavigationScaffold(
    selected: AppDestination,
    onSelect: (MainSection) -> Unit,
    onProfile: () -> Unit = {},
    onSearch: () -> Unit = {},
    onThemeToggle: () -> Unit = {},
    onThemeSelected: (Boolean) -> Unit = { onThemeToggle() },
    onSignOut: () -> Unit = {},
    profileName: String = "",
    profileInitials: String = "",
    content: @Composable () -> Unit,
) {
    val glass = LocalGlassPalette.current
    val caption = LocalWindowCaptionHeight.current
    BoxWithConstraints(Modifier.fillMaxSize().background(glass.base)) {
        val wide = maxWidth >= 840.dp
        // La malla vive detrás de todo, incluida la franja de botones nativos.
        MeshBackdrop(Modifier.matchParentSize())
        Column(Modifier.fillMaxSize()) {
            // La franja de botones nativos nunca contiene otra UI.
            if (caption > 0.dp) Spacer(Modifier.height(caption))
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (wide) {
                    DesktopShell(selected, onSelect, onProfile, onSearch, onThemeToggle, onThemeSelected, onSignOut, profileName, profileInitials, content)
                } else {
                    CompactShell(selected, onSelect, content)
                }
            }
        }
    }
}

@Composable
private fun CompactShell(selected: AppDestination, onSelect: (MainSection) -> Unit, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                .padding(bottom = 92.dp),
        ) { content() }
        MainBottomBar(
            selected,
            onSelect,
            Modifier.align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                .padding(horizontal = 18.dp, vertical = 12.dp),
        )
    }
}

@Composable
private fun DesktopShell(
    selected: AppDestination,
    onSelect: (MainSection) -> Unit,
    onProfile: () -> Unit,
    onSearch: () -> Unit,
    onThemeToggle: () -> Unit,
    onThemeSelected: (Boolean) -> Unit,
    onSignOut: () -> Unit,
    profileName: String,
    profileInitials: String,
    content: @Composable () -> Unit,
) {
    val center = LocalNotificationCenter.current
    val caption = LocalWindowCaptionHeight.current
    val edge = if (caption > 0.dp) caption else 24.dp
    var help by remember { mutableStateOf(false) }
    if (help) AlertDialog(
        onDismissRequest = { help = false },
        title = { Text("Ayuda") },
        text = { Text("Basadrito reúne tus cursos, tareas y calendario académico. Usa los rieles de la izquierda para cambiar de sección y elige el tema con los iconos de sol y luna.") },
        confirmButton = { TextButton({ help = false }) { Text("Entendido") } },
    )
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            DesktopHeader(onSearch, onProfile, profileName, profileInitials, center?.unread ?: 0,
                onNotifications = center?.let { { it.open = true } })
            Row(
                Modifier.weight(1f).fillMaxWidth()
                    .padding(start = edge, end = edge, bottom = edge.coerceAtLeast(20.dp)),
                horizontalArrangement = Arrangement.spacedBy(26.dp),
            ) {
                DesktopRails(selected, onSelect, onThemeSelected, onSignOut, { help = true },
                    Modifier.align(Alignment.CenterVertically))
                Box(Modifier.weight(1f).fillMaxHeight()) { content() }
            }
        }
    }
}

@Composable
private fun DesktopHeader(
    onSearch: () -> Unit,
    onProfile: () -> Unit,
    profileName: String,
    profileInitials: String,
    unread: Int,
    onNotifications: (() -> Unit)?,
) {
    val palette = LocalGlassPalette.current
    Row(
        Modifier.fillMaxWidth().padding(start = 26.dp, end = 26.dp, top = 6.dp, bottom = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlassPill(Modifier.width(229.dp)) {
            DarkBrandMark(Modifier.size(38.dp))
            Spacer(Modifier.width(10.dp))
            Text("Basadrito", color = palette.strong, fontSize = 19.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.weight(1f))
        Box(
            Modifier.size(48.dp).clip(CircleShape).background(palette.pill)
                .border(BorderStroke(1.dp, palette.panelBorder), CircleShape)
                .clickable(onClick = onSearch)
                .semantics { contentDescription = "Buscar cursos, tareas y docentes" },
            contentAlignment = Alignment.Center,
        ) { SearchIcon(Modifier.size(19.dp), palette.strong) }
        Spacer(Modifier.width(14.dp))
        GlassPill(Modifier.width(229.dp).semantics { contentDescription = "Perfil y notificaciones" }) {
            BadgeBox(unread) {
                Box(Modifier.size(38.dp).clip(CircleShape).background(palette.glow), contentAlignment = Alignment.Center) {
                    IconButton(onClick = { onNotifications?.invoke() }, enabled = onNotifications != null, modifier = Modifier.size(38.dp)) {
                        BellIcon(Modifier.size(20.dp), palette.strong)
                    }
                }
            }
            Spacer(Modifier.width(10.dp))
            InitialsAvatar(profileInitials.ifBlank { "B" })
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(profileName.ifBlank { "Mi cuenta" }, color = palette.strong, fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
            IconButton(onClick = onProfile, modifier = Modifier.size(28.dp)) { ChevronDownIcon(Modifier.size(16.dp)) }
        }
    }
}

@Composable
private fun BadgeBox(unread: Int, content: @Composable () -> Unit) {
    Box {
        content()
        if (unread > 0) {
            Box(Modifier.offset(x = 24.dp, y = (-4).dp).size(17.dp).clip(CircleShape).background(LocalGlassPalette.current.accent),
                contentAlignment = Alignment.Center) {
                Text(unread.toString(), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun DesktopRails(
    selected: AppDestination,
    onSelect: (MainSection) -> Unit,
    onThemeSelected: (Boolean) -> Unit,
    onSignOut: () -> Unit,
    onHelp: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalGlassPalette.current
    Column(modifier.width(77.dp), verticalArrangement = Arrangement.spacedBy(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        RailPanel {
            RailCircle(selected = !LocalDarkAppearance.current, description = "Tema claro", onClick = { onThemeSelected(false) }) { color ->
                SunIcon(Modifier.size(20.dp), color)
            }
            RailCircle(selected = LocalDarkAppearance.current, description = "Tema oscuro", onClick = { onThemeSelected(true) }) { color ->
                MoonIcon(Modifier.size(20.dp), color)
            }
        }
        RailPanel {
            MainSection.entries.forEach { section ->
                val enabled = section.destination != null
                val isSelected = section.destination == selected ||
                    (section == MainSection.COURSES && selected is AppDestination.CourseDetail) ||
                    (section == MainSection.COURSES && selected is AppDestination.CourseTarget) ||
                    (section == MainSection.TOOLS && selected in setOf(
                        AppDestination.Tools, AppDestination.Averages, AppDestination.CampusMap, AppDestination.Consultant,
                    ))
                Box(
                    Modifier.size(48.dp).clip(CircleShape)
                        .background(if (isSelected) palette.accent else Color.Transparent)
                        .selectable(isSelected, enabled = enabled, role = Role.Tab, onClick = { onSelect(section) })
                        .semantics { contentDescription = if (enabled) section.label else "${section.label}, próximamente" }
                        .alpha(if (enabled) 1f else 0.45f),
                    contentAlignment = Alignment.Center,
                ) {
                    val tint = if (isSelected) Color.White else palette.strong
                    if (section == MainSection.TOOLS) GridIcon(Modifier.size(22.dp), tint)
                    else Icon(painterResource(section.icon()), null, Modifier.size(22.dp), tint = tint)
                }
            }
        }
        RailPanel {
            RailCircle(selected = false, description = "Ayuda", onClick = onHelp) { color -> HelpIcon(Modifier.size(20.dp), color) }
            RailCircle(selected = false, description = "Cerrar sesión", onClick = onSignOut) { color -> LogoutIcon(Modifier.size(20.dp), color) }
        }
    }
}

@Composable
private fun RailPanel(content: @Composable ColumnScope.() -> Unit) {
    val palette = LocalGlassPalette.current
    val shape = RoundedCornerShape(60.dp)
    Column(
        Modifier.clip(shape).background(palette.pill).border(BorderStroke(1.dp, palette.panelBorder), shape)
            .padding(vertical = 18.dp, horizontal = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp),
        content = content,
    )
}

@Composable
private fun RailCircle(selected: Boolean, description: String, onClick: () -> Unit, icon: @Composable (Color) -> Unit) {
    val palette = LocalGlassPalette.current
    Box(
        Modifier.size(44.dp).clip(CircleShape)
            .background(if (selected) palette.accent else Color.Transparent)
            .selectable(selected, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { icon(if (selected) Color.White else palette.strong) }
}

/** Barra inferior flotante del layout compacto; se separa del borde como en escritorio. */
@Composable
private fun MainBottomBar(selected: AppDestination, onSelect: (MainSection) -> Unit, modifier: Modifier = Modifier) {
    val palette = LocalGlassPalette.current
    val shape = RoundedCornerShape(32.dp)
    Row(
        modifier.fillMaxWidth().height(64.dp).clip(shape).background(palette.pill)
            .border(BorderStroke(1.dp, palette.panelBorder), shape)
            .padding(horizontal = 6.dp).selectableGroup(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MainSection.entries.forEach { section ->
            val enabled = section.destination != null
            val isSelected = section.destination == selected ||
                (section == MainSection.COURSES && selected is AppDestination.CourseDetail)
            val tint = if (isSelected) palette.accent else palette.muted
            Column(
                Modifier.weight(1f).heightIn(min = 52.dp).clip(RoundedCornerShape(24.dp))
                    .background(if (isSelected) palette.accentSoft else Color.Transparent)
                    .selectable(isSelected, enabled = enabled, role = Role.Tab, onClick = { onSelect(section) })
                    .semantics { contentDescription = if (enabled) section.label else "${section.label}, próximamente" }
                    .padding(vertical = 8.dp).alpha(if (enabled) 1f else 0.45f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                if (section == MainSection.TOOLS) GridIcon(Modifier.size(18.dp), tint)
                else Icon(painterResource(section.icon()), null, Modifier.size(18.dp), tint = tint)
                Spacer(Modifier.height(3.dp))
                Text(section.label, fontSize = 10.sp, lineHeight = 12.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    color = tint, maxLines = 1)
            }
        }
    }
}

private fun MainSection.icon(): DrawableResource = when (this) {
    MainSection.HOME -> Res.drawable.nav_home
    MainSection.COURSES -> Res.drawable.nav_courses
    MainSection.CALENDAR -> Res.drawable.nav_calendar
    MainSection.SETTINGS -> Res.drawable.nav_settings
    MainSection.TOOLS -> error("Tools uses native grid shapes")
}
