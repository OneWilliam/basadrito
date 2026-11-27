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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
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
    onBack: (() -> Unit)? = null,
    backLabel: String? = null,
    backgroundGradient: Boolean = false,
    content: @Composable () -> Unit,
) {
    val glass = LocalGlassPalette.current
    val center = LocalNotificationCenter.current
    BoxWithConstraints(Modifier.fillMaxSize().background(glass.base)) {
        val wide = maxWidth >= 840.dp
        MeshBackdrop(Modifier.matchParentSize(), enabled = backgroundGradient)
        if (wide) {
            DesktopShell(selected, onSelect, onProfile, onSearch, onThemeToggle, onThemeSelected, onSignOut, profileName,
                profileInitials, onBack, backLabel, content)
        } else {
            Column(Modifier.fillMaxSize()) {
                CompactHeader(onSearch, onProfile, profileInitials, center?.unread ?: 0,
                    onNotifications = center?.let { { it.open = true } })
                Box(Modifier.weight(1f).fillMaxWidth()) {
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
    onBack: (() -> Unit)?,
    backLabel: String?,
    content: @Composable () -> Unit,
) {
    val center = LocalNotificationCenter.current
    var help by remember { mutableStateOf(false) }
    if (help) AlertDialog(
        onDismissRequest = { help = false },
        title = { Text("Ayuda") },
        text = { Text("Basadrito reúne tus cursos, tareas y calendario académico. Usa los rieles de la izquierda para cambiar de sección y elige el tema con los iconos de sol y luna.") },
        confirmButton = { TextButton({ help = false }) { Text("Entendido") } },
    )
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalShellBackAvailable provides (onBack != null)) {
            Column(Modifier.fillMaxSize()) {
                DesktopHeader(onSearch, onProfile, profileName, profileInitials, center?.unread ?: 0,
                    onNotifications = center?.let { { it.open = true } }, onBack = onBack, backLabel = backLabel)
                Row(
                    Modifier.weight(1f).fillMaxWidth().padding(start = 26.dp, end = 26.dp, bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(26.dp),
                ) {
                    DesktopRails(selected, onSelect, onThemeSelected, onSignOut, { help = true },
                        Modifier.align(Alignment.CenterVertically))
                    Box(Modifier.weight(1f).fillMaxHeight()) { content() }
                }
            }
        }
    }
}

private val HeaderPillRadius = 14.dp

@Composable
private fun DesktopHeader(
    onSearch: () -> Unit,
    onProfile: () -> Unit,
    profileName: String,
    profileInitials: String,
    unread: Int,
    onNotifications: (() -> Unit)?,
    onBack: (() -> Unit)?,
    backLabel: String?,
) {
    val palette = LocalGlassPalette.current
    val caption = LocalWindowCaptionHeight.current
    val controlsInset = LocalWindowControlsInset.current
    val barHeight = if (caption > 0.dp) caption else 88.dp
    Row(
        Modifier.fillMaxWidth().height(barHeight).padding(start = 22.dp, end = controlsInset + 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlassPill(Modifier.width(160.dp), height = 46.dp, radius = HeaderPillRadius) {
            DarkBrandMark(Modifier.size(28.dp))
            Spacer(Modifier.width(8.dp))
            Text("Basadrito", color = palette.strong, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
        if (onBack != null && backLabel != null) {
            Spacer(Modifier.width(10.dp))
            HeaderBackPill(backLabel, onBack)
        }
        Spacer(Modifier.weight(1f))
        Row(
            Modifier.windowHitRegion("header-actions"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val searchShape = RoundedCornerShape(12.dp)
            Box(
                Modifier.size(36.dp).clip(searchShape).background(palette.pill)
                    .border(BorderStroke(1.dp, palette.panelBorder), searchShape)
                    .clickable(onClick = onSearch)
                    .semantics { contentDescription = "Buscar cursos, tareas y docentes" },
                contentAlignment = Alignment.Center,
            ) { SearchIcon(Modifier.size(15.dp), palette.strong) }
            GlassPill(Modifier.width(172.dp).semantics { contentDescription = "Perfil y notificaciones" },
                height = 46.dp, radius = HeaderPillRadius) {
                BadgeBox(unread, size = 13.dp, fontSize = 8.sp, offsetX = 17.dp, offsetY = (-3).dp) {
                    Box(Modifier.size(28.dp).clip(CircleShape).background(palette.glow), contentAlignment = Alignment.Center) {
                        IconButton(onClick = { onNotifications?.invoke() }, enabled = onNotifications != null,
                            modifier = Modifier.size(28.dp)) {
                            BellIcon(Modifier.size(15.dp), palette.strong)
                        }
                    }
                }
                Spacer(Modifier.width(7.dp))
                InitialsAvatar(profileInitials.ifBlank { "B" }, size = 28.dp, fontSize = 11.sp)
                Spacer(Modifier.width(6.dp))
                Column(Modifier.weight(1f)) {
                    Text(profileName.ifBlank { "Mi cuenta" }, color = palette.strong, fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
                IconButton(onClick = onProfile, modifier = Modifier.size(22.dp)) { ChevronDownIcon(Modifier.size(12.dp)) }
            }
        }
    }
}

@Composable
private fun HeaderBackPill(label: String, onClick: () -> Unit) {
    val palette = LocalGlassPalette.current
    val shape = RoundedCornerShape(HeaderPillRadius)
    Row(
        Modifier.windowHitRegion("header-back").height(46.dp).clip(shape).background(palette.pill)
            .border(BorderStroke(1.dp, palette.panelBorder), shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(painterResource(Res.drawable.settings_back), null, Modifier.size(14.dp), tint = palette.strong)
        Text(label, color = palette.strong, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun BadgeBox(
    unread: Int,
    size: Dp = 17.dp,
    fontSize: TextUnit = 10.sp,
    offsetX: Dp = 24.dp,
    offsetY: Dp = (-4).dp,
    content: @Composable () -> Unit,
) {
    Box {
        content()
        if (unread > 0) {
            Box(Modifier.offset(x = offsetX, y = offsetY).size(size).clip(CircleShape).background(LocalGlassPalette.current.accent),
                contentAlignment = Alignment.Center) {
                Text(unread.toString(), color = Color.White, fontSize = fontSize, fontWeight = FontWeight.Bold)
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
                val isSelected = section.isSelectedIn(selected)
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

/** Cabecera del layout compacto: mismas píldoras glass que el escritorio, ajustadas al ancho del teléfono. */
@Composable
private fun CompactHeader(
    onSearch: () -> Unit,
    onProfile: () -> Unit,
    profileInitials: String,
    unread: Int,
    onNotifications: (() -> Unit)?,
) {
    val palette = LocalGlassPalette.current
    val caption = LocalWindowCaptionHeight.current
    val controlsInset = LocalWindowControlsInset.current
    val barHeight = if (caption > 0.dp) caption else 64.dp
    Row(
        Modifier.fillMaxWidth().height(barHeight).padding(start = 16.dp, end = controlsInset + 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlassPill(height = 42.dp, radius = HeaderPillRadius) {
            DarkBrandMark(Modifier.size(24.dp))
            Spacer(Modifier.width(6.dp))
            Text("Basadrito", color = palette.strong, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
        Spacer(Modifier.weight(1f))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val searchShape = RoundedCornerShape(12.dp)
            Box(
                Modifier.size(38.dp).clip(searchShape).background(palette.pill)
                    .border(BorderStroke(1.dp, palette.panelBorder), searchShape)
                    .clickable(onClick = onSearch)
                    .semantics { contentDescription = "Buscar cursos, tareas y docentes" },
                contentAlignment = Alignment.Center,
            ) { SearchIcon(Modifier.size(15.dp), palette.strong) }
            GlassPill(height = 42.dp, radius = HeaderPillRadius) {
                BadgeBox(unread, size = 12.dp, fontSize = 8.sp, offsetX = 14.dp, offsetY = (-3).dp) {
                    Box(Modifier.size(26.dp).clip(CircleShape).background(palette.glow), contentAlignment = Alignment.Center) {
                        IconButton(onClick = { onNotifications?.invoke() }, enabled = onNotifications != null,
                            modifier = Modifier.size(26.dp)) {
                            BellIcon(Modifier.size(14.dp), palette.strong)
                        }
                    }
                }
                IconButton(onClick = onProfile, modifier = Modifier.size(26.dp)) {
                    InitialsAvatar(profileInitials.ifBlank { "B" }, size = 26.dp, fontSize = 10.sp)
                }
            }
        }
    }
}

/** Barra inferior flotante del layout compacto: píldora compacta con selección circular, como el riel de escritorio. */
@Composable
internal fun MainBottomBar(selected: AppDestination, onSelect: (MainSection) -> Unit, modifier: Modifier = Modifier) {
    val palette = LocalGlassPalette.current
    val shape = RoundedCornerShape(60.dp)
    Row(
        modifier.clip(shape).background(palette.pill)
            .border(BorderStroke(1.dp, palette.panelBorder), shape)
            .padding(horizontal = 14.dp, vertical = 8.dp).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MainSection.entries.forEach { section ->
            val enabled = section.destination != null
            val isSelected = section.isSelectedIn(selected)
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
}

/** Los destinos internos pertenecen a la sección de su entrada; se comparte entre riel y barra inferior. */
internal fun MainSection.isSelectedIn(selected: AppDestination): Boolean = when (this) {
    MainSection.COURSES -> selected is AppDestination.CourseDetail || selected is AppDestination.CourseTarget
    MainSection.TOOLS -> selected in setOf(
        AppDestination.Tools, AppDestination.Averages, AppDestination.CampusMap, AppDestination.Consultant,
    )
    else -> destination == selected
}

private fun MainSection.icon(): DrawableResource = when (this) {
    MainSection.HOME -> Res.drawable.nav_home
    MainSection.COURSES -> Res.drawable.nav_courses
    MainSection.CALENDAR -> Res.drawable.nav_calendar
    MainSection.SETTINGS -> Res.drawable.nav_settings
    MainSection.TOOLS -> error("Tools uses native grid shapes")
}
