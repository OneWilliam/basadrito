package org.basadrito.app.navigation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import basadrito.app.shared.generated.resources.*
import org.basadrito.app.BasadritoLinks
import org.basadrito.app.designsystem.*
import org.basadrito.app.domain.auth.AccountIdentity
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

/**
 * Navegación compartida. En escritorio el diseño usa rieles flotantes y una cabecera propia; en
 * compacto cada pantalla dibuja su FeatureHeader y el shell solo aporta la barra inferior flotante.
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
    accounts: List<AccountIdentity> = emptyList(),
    currentAccountId: String = "",
    onSwitchAccount: (String) -> Unit = {},
    onBack: (() -> Unit)? = null,
    backLabel: String? = null,
    backgroundGradient: Boolean = false,
    /** "Acceso rápido" abierto sobre la página actual, no como destino. */
    toolsOpen: Boolean = false,
    onToolsOpen: (() -> Unit)? = null,
    onToolsClose: () -> Unit = {},
    toolsSheet: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val glass = LocalGlassPalette.current
    BoxWithConstraints(Modifier.fillMaxSize().background(glass.base)) {
        val wide = maxWidth >= 840.dp
        if (backgroundGradient) Dither(Modifier.matchParentSize())
        if (wide) {
            DesktopShell(
                selected,
                onSelect,
                onProfile,
                onSearch,
                onThemeSelected,
                onSignOut,
                profileName,
                profileInitials,
                accounts,
                currentAccountId,
                onSwitchAccount,
                onBack,
                backLabel,
                content,
            )
        } else {
            // En compacto la cabecera es de cada pantalla (FeatureHeader); el shell solo aporta
            // la barra inferior flotante, los insets y la franja de controles nativos si existen.
            CompactShell(
                selected,
                onSelect,
                toolsOpen,
                onToolsOpen,
                onToolsClose,
                toolsSheet,
                content,
            )
        }
    }
}

@Composable
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
private fun CompactShell(
    selected: AppDestination,
    onSelect: (MainSection) -> Unit,
    toolsOpen: Boolean,
    onToolsOpen: (() -> Unit)?,
    onToolsClose: () -> Unit,
    toolsSheet: (@Composable () -> Unit)?,
    content: @Composable () -> Unit,
) {
    // En escritorio compacto los botones nativos de la ventana se dibujan sobre el
    // contenido: se reserva su franja superior. caption = 0 en Android, así que no afecta.
    val caption = LocalWindowCaptionHeight.current
    val imeVisible = WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0
    // Reserve the floating bar (64 dp) plus its two 12 dp margins only in Consultant.
    val consultantBottomSpace = if (selected == AppDestination.Consultant && !imeVisible) 88.dp else 0.dp
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize()
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Top +
                            WindowInsetsSides.Horizontal +
                            WindowInsetsSides.Bottom
                    )
                )
                .padding(top = caption, bottom = consultantBottomSpace)
        ) {
            content()
        }
        // El panel se dibuja sobre la página actual (que sigue montada y atenuada) y bajo la
        // barra: así el contenido de debajo no cambia de destino al abrirlo.
        if (toolsOpen && toolsSheet != null) toolsSheet()
        if (!imeVisible)
            MainBottomBar(
                selected,
                onSelect = { section ->
                    when {
                        section == MainSection.TOOLS && onToolsOpen != null -> onToolsOpen()
                        toolsOpen -> {
                            onToolsClose()
                            onSelect(section)
                        }
                        else -> onSelect(section)
                    }
                },
                modifier =
                    Modifier.align(Alignment.BottomCenter)
                        .windowInsetsPadding(
                            WindowInsets.safeDrawing.only(
                                WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal
                            )
                        )
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                toolsOpen = toolsOpen,
                onToolsClose = onToolsClose,
            )
    }
}

@Composable
private fun DesktopShell(
    selected: AppDestination,
    onSelect: (MainSection) -> Unit,
    onProfile: () -> Unit,
    onSearch: () -> Unit,
    onThemeSelected: (Boolean) -> Unit,
    onSignOut: () -> Unit,
    profileName: String,
    profileInitials: String,
    accounts: List<AccountIdentity>,
    currentAccountId: String,
    onSwitchAccount: (String) -> Unit,
    onBack: (() -> Unit)?,
    backLabel: String?,
    content: @Composable () -> Unit,
) {
    val center = LocalNotificationCenter.current
    val appearance = LocalAppearancePreferences.current
    val sidebarVisible = appearance?.sidebarVisible?.collectAsState()?.value ?: true
    val uriHandler = LocalUriHandler.current
    var helpFailed by remember { mutableStateOf(false) }
    fun openGuide() {
        runCatching { uriHandler.openUri(BasadritoLinks.GUIDE) }.onFailure { helpFailed = true }
    }
    if (helpFailed)
        AlertDialog(
            onDismissRequest = { helpFailed = false },
            title = { Text("Ayuda") },
            text = {
                Text(
                    "No se pudo abrir el navegador. Visita ${BasadritoLinks.GUIDE} para ver la guía, los términos y el aviso de privacidad."
                )
            },
            confirmButton = { TextButton({ helpFailed = false }) { Text("Entendido") } },
        )
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalShellBackAvailable provides (onBack != null)) {
            Column(Modifier.fillMaxSize()) {
                DesktopHeader(
                    onSearch,
                    onProfile,
                    onThemeSelected,
                    onSignOut,
                    profileName,
                    profileInitials,
                    accounts,
                    currentAccountId,
                    onSwitchAccount,
                    center?.unread ?: 0,
                    onNotifications = center?.let { { it.open = true } },
                    onBack = onBack,
                    backLabel = backLabel,
                    sidebarVisible = sidebarVisible,
                    onToggleSidebar = appearance?.let { { it.setSidebarVisible(!sidebarVisible) } },
                )
                Row(
                    Modifier.weight(1f)
                        .fillMaxWidth()
                        .padding(start = 26.dp, end = 26.dp, bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(26.dp),
                ) {
                    if (sidebarVisible) {
                        DesktopRails(selected, onSelect, { openGuide() }, Modifier.fillMaxHeight())
                    }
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
    onThemeSelected: (Boolean) -> Unit,
    onSignOut: () -> Unit,
    profileName: String,
    profileInitials: String,
    accounts: List<AccountIdentity>,
    currentAccountId: String,
    onSwitchAccount: (String) -> Unit,
    unread: Int,
    onNotifications: (() -> Unit)?,
    onBack: (() -> Unit)?,
    backLabel: String?,
    sidebarVisible: Boolean,
    onToggleSidebar: (() -> Unit)?,
) {
    val palette = LocalGlassPalette.current
    val dark = LocalDarkAppearance.current
    val caption = LocalWindowCaptionHeight.current
    val controlsInset = LocalWindowControlsInset.current
    val barHeight = if (caption > 0.dp) caption else 88.dp
    Row(
        Modifier.fillMaxWidth()
            .height(barHeight)
            .padding(start = 22.dp, end = controlsInset + 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlassPill(Modifier.width(160.dp), height = 46.dp, radius = HeaderPillRadius) {
            DarkBrandMark(Modifier.size(28.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                "Basadrito",
                color = palette.strong,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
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
            if (onToggleSidebar != null) {
                HeaderIconButton(
                    description =
                        if (sidebarVisible) "Ocultar barra lateral" else "Mostrar barra lateral",
                    onClick = onToggleSidebar,
                ) {
                    Canvas(Modifier.size(16.dp)) {
                        val line = 1.4.dp.toPx()
                        drawRect(
                            palette.strong,
                            topLeft = Offset(line, line),
                            size = Size(size.width - 2 * line, size.height - 2 * line),
                            style = Stroke(line),
                        )
                        val divider = size.width * 0.37f
                        drawLine(
                            palette.strong,
                            Offset(divider, line),
                            Offset(divider, size.height - line),
                            line,
                        )
                        if (sidebarVisible) {
                            drawRect(
                                palette.accent.copy(alpha = 0.55f),
                                Offset(2 * line, 2 * line),
                                Size(divider - 2 * line, size.height - 4 * line),
                            )
                        }
                    }
                }
            }
            HeaderIconButton(
                description = if (dark) "Cambiar a tema claro" else "Cambiar a tema oscuro",
                onClick = { onThemeSelected(!dark) },
            ) {
                if (dark) SunIcon(Modifier.size(15.dp), palette.strong)
                else MoonIcon(Modifier.size(15.dp), palette.strong)
            }
            HeaderIconButton(description = "Buscar cursos, tareas y docentes", onClick = onSearch) {
                SearchIcon(Modifier.size(15.dp), palette.strong)
            }
            ProfilePill(
                onProfile,
                onSignOut,
                profileName,
                profileInitials,
                accounts,
                currentAccountId,
                onSwitchAccount,
                unread,
                onNotifications,
            )
            WindowControlGroup()
        }
    }
}

@Composable
private fun HeaderIconButton(
    description: String,
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
) {
    val palette = LocalGlassPalette.current
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier.size(36.dp)
            .clip(shape)
            .background(palette.pill)
            .border(BorderStroke(1.dp, palette.panelBorder), shape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        icon()
    }
}

@Composable
private fun ProfilePill(
    onProfile: () -> Unit,
    onSignOut: () -> Unit,
    profileName: String,
    profileInitials: String,
    accounts: List<AccountIdentity>,
    currentAccountId: String,
    onSwitchAccount: (String) -> Unit,
    unread: Int,
    onNotifications: (() -> Unit)?,
) {
    val palette = LocalGlassPalette.current
    var open by remember { mutableStateOf(false) }
    Box {
        GlassPill(
            Modifier.windowHitRegion("header-profile"),
            height = 46.dp,
            radius = HeaderPillRadius,
        ) {
            BadgeBox(unread, size = 13.dp, fontSize = 8.sp, offsetX = 17.dp, offsetY = (-3).dp) {
                Box(
                    Modifier.size(28.dp).clip(CircleShape).background(palette.glow),
                    contentAlignment = Alignment.Center,
                ) {
                    IconButton(
                        onClick = { onNotifications?.invoke() },
                        enabled = onNotifications != null,
                        modifier = Modifier.size(28.dp),
                    ) {
                        BellIcon(Modifier.size(15.dp), palette.strong)
                    }
                }
            }
            Spacer(Modifier.width(7.dp))
            Row(
                Modifier.clip(RoundedCornerShape(10.dp))
                    .clickable(role = Role.Button) { open = true }
                    .semantics { contentDescription = "Cuenta y sesión" }
                    .padding(horizontal = 2.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                InitialsAvatar(profileInitials.ifBlank { "B" }, size = 28.dp, fontSize = 11.sp)
                Spacer(Modifier.width(6.dp))
                Column(Modifier.weight(1f, fill = false)) {
                    Text(
                        profileName.ifBlank { "Mi cuenta" },
                        color = palette.strong,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.width(4.dp))
                ChevronDownIcon(Modifier.size(12.dp))
            }
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            shape = RoundedCornerShape(HeaderPillRadius),
            containerColor = palette.base,
            tonalElevation = 0.dp,
            shadowElevation = 18.dp,
            border = BorderStroke(1.dp, palette.panelBorder),
        ) {
            if (accounts.isNotEmpty()) {
                Text(
                    "Cuentas",
                    color = palette.faint,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
                accounts.forEach { account ->
                    val current = account.id.value == currentAccountId
                    DropdownMenuItem(
                        text = {
                            Text(
                                account.universityCode.value + if (current) "  ·  actual" else "",
                                color = palette.strong,
                                fontWeight =
                                    if (current) FontWeight.SemiBold else FontWeight.Normal,
                            )
                        },
                        onClick = {
                            open = false
                            onSwitchAccount(account.id.value)
                        },
                    )
                }
                HorizontalDivider(color = palette.cardBorder)
            }
            DropdownMenuItem(
                text = { Text("Ajustes de cuenta", color = palette.strong) },
                onClick = {
                    open = false
                    onProfile()
                },
            )
            DropdownMenuItem(
                text = { Text("Cerrar sesión", color = palette.accent) },
                onClick = {
                    open = false
                    onSignOut()
                },
            )
        }
    }
}

/**
 * Controles de ventana dibujados en Compose: contenedor para minimizar/maximizar y cierre aparte.
 */
@Composable
private fun WindowControlGroup() {
    val controls = LocalWindowControls.current ?: return
    val palette = LocalGlassPalette.current
    val shape = RoundedCornerShape(HeaderPillRadius)
    Row(
        Modifier.windowHitRegion("header-window-controls")
            .height(46.dp)
            .clip(shape)
            .background(palette.pill)
            .border(BorderStroke(1.dp, palette.panelBorder), shape)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        WindowControlButton("Minimizar", controls.minimize) { color ->
            Canvas(Modifier.size(12.dp)) {
                drawLine(
                    color,
                    Offset(0f, size.height / 2),
                    Offset(size.width, size.height / 2),
                    strokeWidth = 1.4.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        }
        WindowControlButton(
            if (controls.isMaximized()) "Restaurar" else "Maximizar",
            controls.toggleMaximize,
        ) { color ->
            Canvas(Modifier.size(11.dp)) { drawRect(color, style = Stroke(1.3.dp.toPx())) }
        }
        WindowControlButton(
            description = "Cerrar ventana",
            onClick = controls.close,
            accentWhenActive = true,
        ) { color ->
            Canvas(Modifier.size(12.dp)) {
                val stroke = 1.6.dp.toPx()
                drawLine(
                    color,
                    Offset.Zero,
                    Offset(size.width, size.height),
                    stroke,
                    StrokeCap.Round,
                )
                drawLine(
                    color,
                    Offset(size.width, 0f),
                    Offset(0f, size.height),
                    stroke,
                    StrokeCap.Round,
                )
            }
        }
    }
}

@Composable
private fun WindowControlButton(
    description: String,
    onClick: () -> Unit,
    accentWhenActive: Boolean = false,
    icon: @Composable (Color) -> Unit,
) {
    val palette = LocalGlassPalette.current
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val pressed by interaction.collectIsPressedAsState()
    val active = accentWhenActive && (hovered || pressed)
    Box(
        Modifier.size(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) palette.accent else Color.Transparent)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        icon(if (active) Color.White else palette.strong)
    }
}

@Composable
private fun HeaderBackPill(label: String, onClick: () -> Unit) {
    val palette = LocalGlassPalette.current
    val shape = RoundedCornerShape(HeaderPillRadius)
    Row(
        Modifier.windowHitRegion("header-back")
            .height(46.dp)
            .clip(shape)
            .background(palette.pill)
            .border(BorderStroke(1.dp, palette.panelBorder), shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            painterResource(Res.drawable.settings_back),
            null,
            Modifier.size(14.dp),
            tint = palette.strong,
        )
        Text(
            label,
            color = palette.strong,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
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
            Box(
                Modifier.offset(x = offsetX, y = offsetY)
                    .size(size)
                    .clip(CircleShape)
                    .background(LocalGlassPalette.current.accent),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    unread.toString(),
                    color = Color.White,
                    fontSize = fontSize,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun DesktopRails(
    selected: AppDestination,
    onSelect: (MainSection) -> Unit,
    onHelp: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalGlassPalette.current
    Column(
        modifier.width(64.dp).fillMaxHeight(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))
        RailPanel {
            MainSection.entries.forEach { section ->
                val enabled = section.destination != null
                val isSelected = section.isSelectedIn(selected)
                Box(
                    Modifier.size(42.dp)
                        .clip(RoundedCornerShape(HeaderPillRadius))
                        .background(if (isSelected) palette.accent else Color.Transparent)
                        .selectable(
                            isSelected,
                            enabled = enabled,
                            role = Role.Tab,
                            onClick = { onSelect(section) },
                        )
                        .semantics {
                            contentDescription =
                                if (enabled) section.label else "${section.label}, próximamente"
                        }
                        .alpha(if (enabled) 1f else 0.45f),
                    contentAlignment = Alignment.Center,
                ) {
                    val tint = if (isSelected) Color.White else palette.strong
                    if (section == MainSection.TOOLS) GridIcon(Modifier.size(19.dp), tint)
                    else
                        Icon(
                            painterResource(section.icon()),
                            null,
                            Modifier.size(19.dp),
                            tint = tint,
                        )
                }
            }
        }
        Spacer(Modifier.weight(1f))
        RailPanel {
            RailCircle(selected = false, description = "Ayuda", onClick = onHelp) { color ->
                HelpIcon(Modifier.size(18.dp), color)
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun RailPanel(content: @Composable ColumnScope.() -> Unit) {
    val palette = LocalGlassPalette.current
    // Figma: riel como píldora completa (rounded-60 sobre 72 px), con el mismo
    // gradiente de las tarjetas y sin contorno.
    val shape = RoundedCornerShape(percent = 50)
    Column(
        Modifier.clip(shape)
            .background(Brush.verticalGradient(listOf(palette.pillTop, palette.pillBottom)))
            .padding(vertical = 10.dp, horizontal = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

@Composable
private fun RailCircle(
    selected: Boolean,
    description: String,
    onClick: () -> Unit,
    icon: @Composable (Color) -> Unit,
) {
    val palette = LocalGlassPalette.current
    Box(
        Modifier.size(42.dp)
            .clip(RoundedCornerShape(HeaderPillRadius))
            .background(if (selected) palette.accent else Color.Transparent)
            .selectable(selected, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        icon(if (selected) Color.White else palette.strong)
    }
}

/**
 * Barra inferior flotante del layout compacto: píldora compacta con selección circular, como el
 * riel de escritorio. Con "Acceso rápido" abierto, la sección Herramientas se vuelve la X que
 * cierra el panel.
 */
@Composable
internal fun MainBottomBar(
    selected: AppDestination,
    onSelect: (MainSection) -> Unit,
    modifier: Modifier = Modifier,
    toolsOpen: Boolean = false,
    onToolsClose: () -> Unit = {},
) {
    val palette = LocalGlassPalette.current
    val shape = RoundedCornerShape(60.dp)
    Row(
        modifier
            .clip(shape)
            .background(palette.pill)
            .border(BorderStroke(1.dp, palette.panelBorder), shape)
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MainSection.entries.forEach { section ->
            // Con el panel abierto, la sección Herramientas pasa a ser el botón de cerrar (la X).
            val closesTools = toolsOpen && section == MainSection.TOOLS
            val enabled = section.destination != null
            val isSelected = !toolsOpen && section.isSelectedIn(selected)
            Box(
                Modifier.size(48.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) palette.accent else Color.Transparent)
                    .selectable(
                        isSelected,
                        enabled = enabled || closesTools,
                        role = Role.Tab,
                        onClick = { if (closesTools) onToolsClose() else onSelect(section) },
                    )
                    .semantics {
                        contentDescription =
                            when {
                                closesTools -> "Cerrar acceso rápido"
                                section == MainSection.TOOLS -> "Buscar y abrir herramientas"
                                enabled -> section.label
                                else -> "${section.label}, próximamente"
                            }
                    }
                    .alpha(if (enabled || closesTools) 1f else 0.45f),
                contentAlignment = Alignment.Center,
            ) {
                val tint = if (isSelected) Color.White else palette.strong
                when {
                    closesTools -> DeskIcon(DeskIconKind.CLOSE, Modifier.size(22.dp), tint)
                    section == MainSection.TOOLS -> SearchIcon(Modifier.size(22.dp), tint)
                    else ->
                        Icon(
                            painterResource(section.icon()),
                            null,
                            Modifier.size(22.dp),
                            tint = tint,
                        )
                }
            }
        }
    }
}

/**
 * Los destinos internos pertenecen a la sección de su entrada; se comparte entre riel y barra
 * inferior.
 */
internal fun MainSection.isSelectedIn(selected: AppDestination): Boolean =
    when (this) {
        // La sección Cursos abarca el listado y sus pantallas hijas; antes solo
        // contemplaba las hijas, así que en el listado no se marcaba nada.
        MainSection.COURSES ->
            selected == AppDestination.Courses ||
                selected is AppDestination.CourseDetail ||
                selected is AppDestination.CourseTarget
        MainSection.TOOLS ->
            selected in
                setOf(
                    AppDestination.Tools,
                    AppDestination.Averages,
                    AppDestination.CampusMap,
                    AppDestination.Consultant,
                )
        else -> destination == selected
    }

private fun MainSection.icon(): DrawableResource =
    when (this) {
        MainSection.HOME -> Res.drawable.nav_home
        MainSection.COURSES -> Res.drawable.nav_courses
        MainSection.CALENDAR -> Res.drawable.nav_calendar
        MainSection.SETTINGS -> Res.drawable.nav_settings
        MainSection.TOOLS -> error("Tools uses native grid shapes")
    }
