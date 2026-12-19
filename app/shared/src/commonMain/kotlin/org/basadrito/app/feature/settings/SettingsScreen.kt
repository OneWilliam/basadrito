package org.basadrito.app.feature.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import org.basadrito.app.designsystem.*
import org.basadrito.app.domain.auth.AccessMode
import org.basadrito.app.domain.auth.AccountIdentity
import org.basadrito.app.domain.auth.PortalAccess
import org.basadrito.app.feature.onboarding.OnboardingScreen
import org.basadrito.app.feature.onboarding.OnboardingViewModel

/** Secciones del menú de ajustes; las no disponibles solo anuncian su estado. */
private enum class SettingsSection(val label: String, val available: Boolean) {
    APPEARANCE("Apariencia", true),
    NOTIFICATIONS("Notificaciones", true),
    ACCOUNTS("Cuentas vinculadas", true),
    MCP("Integraciones", true),
    DATA("Datos y caché", true),
    PRIVACY("Privacidad y seguridad", false),
    ABOUT("Acerca de Basadrito", false),
}

private const val AppearanceSubtitle = "Tema, paleta y aspecto de la aplicación"
private const val SilentHoursPending =
    "El horario silencioso se aplicará cuando el sistema de notificaciones lo admita."

@Composable
fun SettingsScreen(
    access: PortalAccess,
    onBack: () -> Unit,
    themeMode: ThemeMode,
    onThemeChange: (ThemeMode) -> Unit,
    onReconnect: () -> Unit,
    backgroundGradient: Boolean = false,
    onBackgroundGradientChange: (Boolean) -> Unit = {},
    accounts: List<AccountIdentity> = emptyList(),
    accountsError: String? = null,
    accountOperationInProgress: Boolean = false,
    onLoadAccounts: () -> Unit = {},
    onSwitchAccount: (String) -> Unit = {},
    onDeleteAccount: () -> Unit = {},
    systemNotificationsAvailable: Boolean = false,
    gradeNotificationsAvailable: Boolean = false,
    gradeNotificationsStatus: String? = null,
    onSignOut: () -> Unit,
) {
    var tour by rememberSaveable(access.accountId.value) { mutableIntStateOf(-1) }
    if (tour >= 0) {
        val closeTour = { tour = -1 }
        val nextTour = {
            if (tour == OnboardingViewModel.COMPLETE - 1) closeTour() else tour += 1
        }
        val previousTour = { if (tour > 0) tour -= 1 }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            if (maxWidth < 840.dp) {
                // The compact shell draws its floating navigation over route content. The tour
                // must have its own modal layer so all controls are visible and receive taps.
                Dialog(
                    onDismissRequest = closeTour,
                    properties = DialogProperties(
                        dismissOnClickOutside = false,
                        usePlatformDefaultWidth = false,
                    ),
                ) {
                    Box(Modifier.fillMaxSize().background(LocalGlassPalette.current.base)) {
                        OnboardingScreen(tour, nextTour, previousTour, onClose = closeTour)
                    }
                }
            } else {
                OnboardingScreen(tour, nextTour, previousTour, onClose = closeTour)
            }
        }
        return
    }
    val colors = MaterialTheme.colorScheme
    val updates = LocalAppUpdateControls.current
    var showAppearance by rememberSaveable { mutableStateOf(false) }
    var showAccounts by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(access.accountId) { onLoadAccounts() }
    if (showAccounts)
        AccountSwitchDialog(access, accounts, { showAccounts = false }, onSwitchAccount)
    if (confirmDelete)
        DeleteDataDialog(accountOperationInProgress, onDeleteAccount) { confirmDelete = false }
    if (showAppearance)
        AppearanceDialog(themeMode, onThemeChange, backgroundGradient, onBackgroundGradientChange) {
            showAppearance = false
        }
    val scroll = rememberScrollState()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= 840.dp) {
            SettingsDesktop(
                onTour = { tour = 0 },
                gradeNotificationsAvailable = gradeNotificationsAvailable,
                gradeNotificationsStatus = gradeNotificationsStatus,
                access = access,
                accounts = accounts,
                themeMode = themeMode,
                onThemeChange = onThemeChange,
                backgroundGradient = backgroundGradient,
                onBackgroundGradientChange = onBackgroundGradientChange,
                onAccounts = { showAccounts = true },
                onDelete = { confirmDelete = true },
                onReconnect = onReconnect,
                onSignOut = onSignOut,
                accountsError = accountsError,
                accountOperationInProgress = accountOperationInProgress,
            )
        } else {
            FeatureScreen("Ajustes", onBack, scrolled = scroll.value > 0) {
                Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(bottom = 92.dp)) {
                    Box(Modifier.fillMaxWidth().heightIn(min = 152.dp)) {
                        Column(
                            Modifier.widthIn(max = 640.dp)
                                .fillMaxWidth()
                                .align(Alignment.TopCenter)
                                .padding(start = 16.dp, end = 16.dp, top = 84.dp, bottom = 4.dp)
                        ) {
                            ProfileCard(access)
                            if (access.mode == AccessMode.LOCAL_ONLY)
                                Text("Sin conexión · Solo lectura", Modifier.padding(8.dp))
                        }
                    }
                    Column(
                        Modifier.widthIn(max = 640.dp)
                            .fillMaxWidth()
                            .align(Alignment.CenterHorizontally)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        TourButton { tour = 0 }
                        if (updates != null) UpdatesCard(updates)
                        Text(
                            "APARIENCIA",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.onSurfaceVariant,
                        )
                        Surface(
                            onClick = { showAppearance = true },
                            shape = RoundedCornerShape(18.dp),
                            color = colors.surface,
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        "Tema, paleta y textura",
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                    Text(
                                        "Claro, oscuro o según el sistema",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.onSurfaceVariant,
                                    )
                                }
                                Text(themeMode.label, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        if (LocalAppIconPreferences.current != null) {
                            Surface(shape = RoundedCornerShape(18.dp), color = colors.surface) {
                                Column(Modifier.fillMaxWidth().padding(16.dp)) { MobileAppIconChoice() }
                            }
                        }
                        LocalDesktopPreferences.current?.let { prefs ->
                            Surface(shape = RoundedCornerShape(18.dp), color = colors.surface) {
                                Column(Modifier.fillMaxWidth().padding(16.dp)) { IconChoice(prefs) }
                            }
                        }
                        if (systemNotificationsAvailable) {
                            NotificationsCard(gradeNotificationsAvailable, gradeNotificationsStatus, compact = true)
                        }
                        LocalMcp.current?.let { McpSettings(it) }
                        Text(
                            "CUENTAS VINCULADAS",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.onSurfaceVariant,
                        )
                        Surface(shape = RoundedCornerShape(18.dp), color = colors.surface) {
                            Column(Modifier.fillMaxWidth()) {
                                LinkedAccount(
                                    "Moodle (Aula Virtual)",
                                    access.mode != AccessMode.LOCAL_ONLY,
                                )
                                HorizontalDivider(color = colors.outlineVariant)
                                LinkedAccount(
                                    "Intranet UNJBG",
                                    access.mode != AccessMode.LOCAL_ONLY && access.intranetAvailable,
                                )
                                if (access.mode != AccessMode.LOCAL_ONLY) {
                                    TextButton(
                                        onClick = onReconnect,
                                        enabled = !accountOperationInProgress,
                                        modifier = Modifier.padding(horizontal = 8.dp),
                                    ) { Text("Comprobar conexión") }
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = { showAccounts = true },
                            enabled = !accountOperationInProgress,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Cambiar de cuenta")
                        }
                        Text(
                            "DATOS",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.onSurfaceVariant,
                        )
                        Surface(shape = RoundedCornerShape(20.dp), color = colors.surface) {
                            Column(
                                Modifier.fillMaxWidth().padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    if (access.mode == AccessMode.LOCAL_ONLY)
                                        "Lectura local sin conexión. El acceso a los portales aún no se ha comprobado."
                                    else if (access.sessionRemembered)
                                        "Tu acceso está guardado en este dispositivo."
                                    else
                                        "No se pudo guardar el acceso. Tendrás que iniciar sesión al volver a abrir la app."
                                )
                                if (access.mode == AccessMode.LOCAL_ONLY)
                                    TextButton(onClick = onReconnect) { Text("Comprobar conexión") }
                                Text(
                                    "Al cerrar sesión se conserva lo descargado de esta cuenta, bloqueado hasta que vuelvas a identificarte.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                )
                                accountsError?.let {
                                    Text(
                                        it,
                                        color = colors.error,
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                                TextButton(
                                    onClick = { confirmDelete = true },
                                    enabled = !accountOperationInProgress,
                                ) {
                                    Text("Borrar datos de esta cuenta")
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = onSignOut,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors =
                                ButtonDefaults.outlinedButtonColors(contentColor = colors.error),
                        ) {
                            Text("Cerrar sesión", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

/* ------------------------------- Diálogos ------------------------------- */

@Composable
private fun AccountSwitchDialog(
    access: PortalAccess,
    accounts: List<AccountIdentity>,
    onDismiss: () -> Unit,
    onSwitchAccount: (String) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cambiar de cuenta") },
        text = {
            Column {
                Text("Para abrir otra cuenta tendrás que volver a iniciar sesión.")
                accounts
                    .filter { it.id != access.accountId }
                    .forEach { account ->
                        TextButton(
                            onClick = {
                                onDismiss()
                                onSwitchAccount(account.universityCode.value)
                            }
                        ) {
                            Text(account.universityCode.value)
                        }
                    }
                TextButton(
                    onClick = {
                        onDismiss()
                        onSwitchAccount("")
                    }
                ) {
                    Text("Usar otra cuenta")
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text("Cancelar") } },
    )
}

@Composable
private fun DeleteDataDialog(enabled: Boolean, onDeleteAccount: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Borrar datos de esta cuenta") },
        text = {
            Text(
                "Se eliminarán los cursos, la agenda y los archivos descargados de esta cuenta en el dispositivo."
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onDismiss()
                    onDeleteAccount()
                },
                enabled = enabled,
            ) {
                Text("Borrar datos")
            }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancelar") } },
    )
}

@Composable
private fun AppearanceDialog(
    themeMode: ThemeMode,
    onThemeChange: (ThemeMode) -> Unit,
    backgroundGradient: Boolean,
    onBackgroundGradientChange: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Apariencia") },
        confirmButton = { TextButton(onDismiss) { Text("Listo") } },
        text = {
            Column(Modifier.selectableGroup().verticalScroll(rememberScrollState())) {
                ThemeMode.entries.forEach { mode ->
                    Row(
                        Modifier.fillMaxWidth()
                            .selectable(
                                themeMode == mode,
                                role = Role.RadioButton,
                                onClick = {
                                    onThemeChange(mode)
                                    onDismiss()
                                },
                            )
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = themeMode == mode, onClick = null)
                        Text(mode.label, Modifier.padding(start = 12.dp))
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                PalettePicker()
                if (backgroundGradient) TexturePicker()
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Fondo degradado")
                        Text(
                            "Textura de pantalla y tarjetas con los colores de tu paleta",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = backgroundGradient,
                        onCheckedChange = onBackgroundGradientChange,
                    )
                }
            }
        },
    )
}

/* ------------------------------ Escritorio ------------------------------ */

@Composable
private fun SettingsDesktop(
    onTour: () -> Unit,
    gradeNotificationsAvailable: Boolean,
    gradeNotificationsStatus: String?,
    access: PortalAccess,
    accounts: List<AccountIdentity>,
    themeMode: ThemeMode,
    onThemeChange: (ThemeMode) -> Unit,
    backgroundGradient: Boolean,
    onBackgroundGradientChange: (Boolean) -> Unit,
    onAccounts: () -> Unit,
    onDelete: () -> Unit,
    onReconnect: () -> Unit,
    onSignOut: () -> Unit,
    accountsError: String?,
    accountOperationInProgress: Boolean,
) {
    val updates = LocalAppUpdateControls.current
    val scope = rememberCoroutineScope()
    var selected by remember { mutableStateOf(SettingsSection.APPEARANCE) }
    var unavailable by remember { mutableStateOf<SettingsSection?>(null) }
    val appearanceCard = remember { BringIntoViewRequester() }
    val notificationsCard = remember { BringIntoViewRequester() }
    val accountsCard = remember { BringIntoViewRequester() }
    val mcpCard = remember { BringIntoViewRequester() }
    val dataCard = remember { BringIntoViewRequester() }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val panelWidth = if (maxWidth < 1080.dp) 264.dp else 296.dp
        Column(Modifier.fillMaxSize()) {
            DesktopPageHeader(
                title = "Ajustes",
                subtitle = "Personaliza tu experiencia en Basadrito",
            )
            Spacer(Modifier.height(18.dp))
            Row(
                Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                ProfilePanel(
                    access = access,
                    accounts = accounts,
                    selected = selected,
                    unavailable = unavailable,
                    onSection = { section ->
                        if (section.available) {
                            selected = section
                            unavailable = null
                            scope.launch {
                                val target =
                                    when (section) {
                                        SettingsSection.APPEARANCE -> appearanceCard
                                        SettingsSection.NOTIFICATIONS -> notificationsCard
                                        SettingsSection.ACCOUNTS -> accountsCard
                                        SettingsSection.DATA -> dataCard
                                        SettingsSection.MCP -> mcpCard
                                        else -> null
                                    }
                                target?.bringIntoView()
                            }
                        } else {
                            unavailable = section
                        }
                    },
                    onSignOut = onSignOut,
                    modifier = Modifier.width(panelWidth).fillMaxHeight(),
                )
                Column(
                    Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    if (access.mode == AccessMode.LOCAL_ONLY)
                        Text("Sin conexión · Solo lectura", color = LocalGlassPalette.current.muted)
                    if (updates != null) UpdatesCard(updates)
                    Box(Modifier.fillMaxWidth().bringIntoViewRequester(appearanceCard)) {
                        AppearanceCard(
                            themeMode,
                            onThemeChange,
                            backgroundGradient,
                            onBackgroundGradientChange,
                        )
                    }
                    TourButton(onTour)
                    Box(Modifier.fillMaxWidth().bringIntoViewRequester(notificationsCard)) {
                        NotificationsCard(gradeNotificationsAvailable, gradeNotificationsStatus)
                    }
                    Box(Modifier.fillMaxWidth().bringIntoViewRequester(accountsCard)) {
                        LinkedAccountsCard(
                            access,
                            accountOperationInProgress,
                            onReconnect,
                            onAccounts,
                        )
                    }
                    LocalMcp.current?.let {
                        Box(Modifier.fillMaxWidth().bringIntoViewRequester(mcpCard)) {
                            McpSettings(it)
                        }
                    }
                    Box(Modifier.fillMaxWidth().bringIntoViewRequester(dataCard)) {
                        DataCard(
                            access,
                            accountsError,
                            accountOperationInProgress,
                            onReconnect,
                            onDelete,
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                }
            }
        }
    }
}

@Composable
private fun TourButton(onClick: () -> Unit) {
    OutlinedButton(onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        DeskIcon(DeskIconKind.HELP, Modifier.size(18.dp), MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(8.dp))
        Text("Ver recorrido de bienvenida")
    }
}

@Composable
private fun UpdatesCard(updates: AppUpdateControls) {
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = colors.surface) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Actualizaciones", style = MaterialTheme.typography.titleMedium)
            Text(
                "Versión instalada ${updates.version}",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
            ReleaseHistoryButton()
            val progress = updates.progress
            if (progress != null) {
                Text("Descargando actualización · $progress %")
                androidx.compose.material3.LinearProgressIndicator(
                    progress = { progress / 100f },
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                updates.status?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                if (updates.checking)
                    androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            if (updates.onRestart != null)
                androidx.compose.material3.Button(onClick = updates.onRestart) {
                    Text("Reiniciar e instalar")
                }
            else
                OutlinedButton(onClick = updates.onCheck, enabled = !updates.checking) {
                    Text("Buscar actualizaciones")
                }
        }
    }
}

@Composable
private fun ProfilePanel(
    access: PortalAccess,
    accounts: List<AccountIdentity>,
    selected: SettingsSection,
    unavailable: SettingsSection?,
    onSection: (SettingsSection) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalGlassPalette.current
    val initials =
        remember(access.student.fullName) {
            access.student.fullName
                .trim()
                .split(Regex("\\s+"))
                .filter(String::isNotBlank)
                .take(2)
                .mapNotNull { it.firstOrNull()?.uppercase() }
                .joinToString("")
        }
    val universityCode =
        remember(accounts, access.accountId) {
            accounts.firstOrNull { it.id == access.accountId }?.universityCode?.value
        }
    GlassPanel(modifier, radius = 28.dp) {
        Column(Modifier.fillMaxSize().padding(22.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    Modifier.size(56.dp).clip(CircleShape).background(palette.indigo),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        initials.ifBlank { "B" },
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        access.student.fullName,
                        color = palette.strong,
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        access.student.username,
                        color = palette.muted,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Box(
                Modifier.clip(RoundedCornerShape(50))
                    .background(palette.card)
                    .border(BorderStroke(1.dp, palette.cardBorder), RoundedCornerShape(50))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    "UNJBG",
                    color = palette.faint,
                    fontSize = 10.sp,
                    lineHeight = 13.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
            if (universityCode != null && universityCode != access.student.username.trim()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "Código universitario $universityCode",
                    color = palette.faint,
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                )
            }
            Spacer(Modifier.height(14.dp))
            DesktopDivider()
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Spacer(Modifier.height(8.dp))
                SettingsSection.entries
                    .filter {
                        it.available && (it != SettingsSection.MCP || LocalMcp.current != null)
                    }
                    .forEach { section ->
                        SettingsMenuOption(
                            section = section,
                            selected = selected == section,
                            onClick = { onSection(section) },
                        )
                    }
                Spacer(Modifier.height(8.dp))
            }
            if (unavailable != null) {
                Text(
                    "${unavailable.label} · En preparación",
                    color = palette.faint,
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                )
                Spacer(Modifier.height(8.dp))
            }
            DesktopDivider()
            Spacer(Modifier.height(12.dp))
            GlassPill(
                Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onSignOut),
                height = 42.dp,
                color = palette.accentSoft,
                borderColor = Color.Transparent,
            ) {
                Spacer(Modifier.weight(1f))
                LogoutIcon(Modifier.size(17.dp), palette.accent)
                Spacer(Modifier.width(8.dp))
                Text(
                    "Cerrar sesión",
                    color = palette.accent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            val updateVersion = LocalAppUpdateControls.current?.version
            Text(
                if (updateVersion == null) "Basadrito" else "Basadrito $updateVersion",
                Modifier.fillMaxWidth(),
                color = palette.faint,
                fontSize = 10.sp,
                lineHeight = 13.sp,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun SettingsMenuOption(section: SettingsSection, selected: Boolean, onClick: () -> Unit) {
    val palette = LocalGlassPalette.current
    Row(
        Modifier.fillMaxWidth()
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(if (selected) palette.accentSoft else Color.Transparent)
            .selectable(selected = selected, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SettingsMenuIcon(section, if (selected) palette.accent else palette.muted)
        Text(
            section.label,
            color = if (selected) palette.accent else palette.strong,
            fontSize = 13.sp,
            lineHeight = 17.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun SettingsMenuIcon(section: SettingsSection, tint: Color) {
    when (section) {
        SettingsSection.APPEARANCE -> PaletteIcon(Modifier.size(18.dp), tint)
        SettingsSection.NOTIFICATIONS -> DeskIcon(DeskIconKind.BELL, Modifier.size(18.dp), tint)
        SettingsSection.ACCOUNTS -> LinkIcon(Modifier.size(18.dp), tint)
        SettingsSection.MCP -> DeskIcon(DeskIconKind.LINK, Modifier.size(18.dp), tint)
        SettingsSection.DATA -> DeskIcon(DeskIconKind.LAYERS, Modifier.size(18.dp), tint)
        SettingsSection.PRIVACY -> DeskIcon(DeskIconKind.LOCK, Modifier.size(18.dp), tint)
        SettingsSection.ABOUT -> DeskIcon(DeskIconKind.HELP, Modifier.size(18.dp), tint)
    }
}

/* ------------------------------- Tarjetas ------------------------------- */

@Composable
private fun AppearanceCard(
    themeMode: ThemeMode,
    onThemeChange: (ThemeMode) -> Unit,
    backgroundGradient: Boolean,
    onBackgroundGradientChange: (Boolean) -> Unit,
) {
    val palette = LocalGlassPalette.current
    val appearance = LocalAppearancePreferences.current
    val sidebarVisible = appearance?.sidebarVisible?.collectAsState()?.value ?: true
    DesktopCard(
        Modifier.fillMaxWidth(),
        radius = 24.dp,
        padding = 22.dp,
        color = palette.panel,
        borderColor = palette.panelBorder,
    ) {
        SettingsCardHeader("Apariencia", AppearanceSubtitle) { tint ->
            SunIcon(Modifier.size(19.dp), tint)
        }
        Spacer(Modifier.height(14.dp))
        DesktopDivider()
        SettingsRowLayout("Tema", "Claro, oscuro o según el sistema") {
            ThemeSegmented(themeMode, onThemeChange)
        }
        DesktopDivider()
        SettingsRowLayout(
            "Fondo degradado",
            "Textura de pantalla y tarjetas con los colores de tu paleta",
        ) {
            SettingsSwitch(backgroundGradient, onCheckedChange = onBackgroundGradientChange)
        }
        DesktopDivider()
        if (backgroundGradient) TexturePicker()
        SettingsRowLayout("Paleta de colores", "Colores de toda la interfaz") {
            PalettePicker()
        }
        if (appearance != null) {
            DesktopDivider()
            SettingsRowLayout("Barra lateral", "Muestra u oculta la navegación de escritorio") {
                SettingsSwitch(sidebarVisible, onCheckedChange = appearance::setSidebarVisible)
            }
        }
        if (LocalAppIconPreferences.current != null) {
            DesktopDivider()
            MobileAppIconChoice()
        }
        val desktopPreferences = LocalDesktopPreferences.current
        if (desktopPreferences != null) {
            DesktopDivider()
            IconChoice(desktopPreferences)
            DesktopDivider()
            SettingsRowLayout("Avatar en 2D", "Usa la mascota ilustrada en el consultor") {
                val prefer2D by desktopPreferences.prefer2D.collectAsState()
                SettingsSwitch(prefer2D, onCheckedChange = desktopPreferences::setPrefer2D)
            }
            DesktopDivider()
            SettingsRowLayout(
                "Mantener en la bandeja",
                "Mantiene las notificaciones al cerrar la ventana",
            ) {
                val stayInTray by desktopPreferences.stayInTray.collectAsState()
                SettingsSwitch(stayInTray, onCheckedChange = desktopPreferences::setStayInTray)
            }
        }
    }
}

@Composable
private fun IconChoice(preferences: DesktopPreferences) {
    val selected by preferences.icon.collectAsState()
    Column(
        Modifier.fillMaxWidth().padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("Icono de la aplicación", style = MaterialTheme.typography.titleSmall)
        Text(
            "Rojo en modo oscuro y negro en modo claro. Los accesos directos se actualizan al salir de la aplicación.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DesktopIcon.entries.forEach { choice ->
                FilterChip(
                    selected == choice,
                    { preferences.setIcon(choice) },
                    label = { Text(choice.label) },
                    leadingIcon =
                        if (choice == selected) {
                            {
                                DeskIcon(
                                    DeskIconKind.CHECK_CIRCLE,
                                    Modifier.size(16.dp),
                                    MaterialTheme.colorScheme.primary,
                                )
                            }
                        } else null,
                )
            }
        }
    }
}

@Composable
private fun NotificationsCard(
    gradeNotificationsAvailable: Boolean,
    gradeNotificationsStatus: String?,
    compact: Boolean = false,
) {
    val palette = LocalGlassPalette.current
    val prefs = LocalNotificationPreferences.current
    val settings = prefs.settings.collectAsState().value
    @Composable
    fun chip(label: String, onClick: () -> Unit) {
        val shape = RoundedCornerShape(50)
        Row(
            Modifier.height(if (compact) 48.dp else 34.dp).clip(shape).background(palette.card)
                .border(BorderStroke(1.dp, palette.cardBorder), shape)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(label, color = palette.muted, fontSize = 12.sp, lineHeight = 16.sp)
            DeskIcon(DeskIconKind.CHEVRON_RIGHT, Modifier.size(12.dp), palette.faint)
        }
    }
    DesktopCard(
        Modifier.fillMaxWidth(),
        radius = 24.dp,
        padding = 22.dp,
        color = palette.panel,
        borderColor = palette.panelBorder,
    ) {
        SettingsCardHeader("Notificaciones", "Elige qué avisos recibir y cuándo") { tint ->
            DeskIcon(DeskIconKind.BELL, Modifier.size(19.dp), tint)
        }
        Spacer(Modifier.height(14.dp))
        DesktopDivider()
        SettingsRowLayout("Mensajes nuevos", "Avisa cuando tengas mensajes sin leer en el aula") {
            SettingsSwitch(settings.messages, onCheckedChange = { v -> prefs.update { it.copy(messages = v) } })
        }
        if (settings.messages) {
            DesktopDivider()
            SettingsRowLayout("Frecuencia de mensajes", "Con la app cerrada; Android puede retrasarla") {
                chip("${settings.messagesIntervalMinutes} min") {
                    val list = messageIntervalChoices
                    val index = list.indexOf(settings.messagesIntervalMinutes).takeIf { it >= 0 } ?: 0
                    prefs.update { it.copy(messagesIntervalMinutes = list[(index + 1) % list.size]) }
                }
            }
            DesktopDivider()
            SettingsRowLayout("Modo instantáneo", "Servicio en primer plano: consulta cada 30 s con notificación fija") {
                SettingsSwitch(settings.instantMessages, onCheckedChange = { v -> prefs.update { it.copy(instantMessages = v) } })
            }
        }
        DesktopDivider()
        if (gradeNotificationsAvailable) {
            SettingsRowLayout(
                "Notas nuevas",
                gradeNotificationsStatus ?: "Revisa Intranet también en segundo plano, aproximadamente cada 15 min. Android puede retrasarlo.",
            ) {
                SettingsSwitch(settings.newGrades, onCheckedChange = { v -> prefs.update { it.copy(newGrades = v) } })
            }
            DesktopDivider()
        }
        SettingsRowLayout("Tareas nuevas", "Cuando un docente publica una tarea") {
            SettingsSwitch(settings.newTasks, onCheckedChange = { v -> prefs.update { it.copy(newTasks = v) } })
        }
        DesktopDivider()
        SettingsRowLayout("Tareas por vencer", "Aviso antes de la fecha de entrega") {
            SettingsSwitch(settings.dueTasks, onCheckedChange = { v -> prefs.update { it.copy(dueTasks = v) } })
        }
        DesktopDivider()
        if (!gradeNotificationsAvailable) {
            SettingsRowLayout("Avisarme antes", "Antelación para tareas y exámenes") {
                chip(dueLeadLabel(settings.dueLeadMinutes)) {
                    val list = dueLeadChoices
                    val index = list.indexOf(settings.dueLeadMinutes).takeIf { it >= 0 } ?: 0
                    prefs.update { it.copy(dueLeadMinutes = list[(index + 1) % list.size]) }
                }
            }
            DesktopDivider()
        }
        SettingsRowLayout("Exámenes", "Semanas de exámenes del calendario académico") {
            SettingsSwitch(settings.exams, onCheckedChange = { v -> prefs.update { it.copy(exams = v) } })
        }
        DesktopDivider()
        SettingsRowLayout("Avisos de curso", "Cambios y fechas de tus cursos") {
            SettingsSwitch(settings.courseNotices, onCheckedChange = { v -> prefs.update { it.copy(courseNotices = v) } })
        }
        DesktopDivider()
        SettingsRowLayout("Otros", "Recordatorios de asistencia y clases") {
            SettingsSwitch(settings.others, onCheckedChange = { v -> prefs.update { it.copy(others = v) } })
        }
        DesktopDivider()
        SettingsRowLayout(
            "Horario silencioso",
            if (gradeNotificationsAvailable) "Pausa los avisos de mensajes y notas" else "No interrumpir en este rango de horas",
        ) {
            SettingsSwitch(settings.quietEnabled, onCheckedChange = { v -> prefs.update { it.copy(quietEnabled = v) } })
        }
        if (settings.quietEnabled) {
            SettingsRowLayout("Desde", "Inicio del horario silencioso") {
                chip(settings.quietStart.toString().padStart(2, '0') + ":00") {
                    prefs.update { it.copy(quietStart = (it.quietStart + 1) % 24) }
                }
            }
            SettingsRowLayout("Hasta", "Fin del horario silencioso") {
                chip(settings.quietEnd.toString().padStart(2, '0') + ":00") {
                    prefs.update { it.copy(quietEnd = (it.quietEnd + 1) % 24) }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        SettingsNote(
            "Moodle no envía push en la UNJBG: los avisos salen de revisar la app o de consultas periódicas. " +
                "El modo instantáneo gasta más batería. Las preferencias se guardan en este dispositivo.",
            muted = true,
        )
    }
}

@Composable
private fun LinkedAccountsCard(
    access: PortalAccess,
    accountOperationInProgress: Boolean,
    onReconnect: () -> Unit,
    onAccounts: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    val online = access.mode != AccessMode.LOCAL_ONLY
    val moodleConnected = online
    val intranetConnected = online && access.intranetAvailable
    val canSync = online && !accountOperationInProgress
    DesktopCard(
        Modifier.fillMaxWidth(),
        radius = 24.dp,
        padding = 22.dp,
        color = palette.panel,
        borderColor = palette.panelBorder,
    ) {
        SettingsCardHeader("Cuentas vinculadas", "Moodle e Intranet se sincronizan por separado") {
            tint ->
            LinkIcon(Modifier.size(19.dp), tint)
        }
        Spacer(Modifier.height(14.dp))
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            if (maxWidth < 720.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    AccountTile(
                        "Moodle (Aula Virtual)",
                        DeskIconKind.BOOK,
                        moodleConnected,
                        canSync,
                        onReconnect,
                    )
                    AccountTile(
                        "Intranet UNJBG",
                        DeskIconKind.USER,
                        intranetConnected,
                        canSync,
                        onReconnect,
                    )
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AccountTile(
                        "Moodle (Aula Virtual)",
                        DeskIconKind.BOOK,
                        moodleConnected,
                        canSync,
                        onReconnect,
                        Modifier.weight(1f),
                    )
                    AccountTile(
                        "Intranet UNJBG",
                        DeskIconKind.USER,
                        intranetConnected,
                        canSync,
                        onReconnect,
                        Modifier.weight(1f),
                    )
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        DesktopDivider()
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "Cuentas en este dispositivo",
                    color = palette.strong,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    access.student.username,
                    color = palette.faint,
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            DesktopOutlinePill(
                label = "Cambiar de cuenta",
                onClick = onAccounts,
                enabled = !accountOperationInProgress,
                leading = { DeskIcon(DeskIconKind.USERS, Modifier.size(14.dp), palette.muted) },
            )
        }
    }
}

@Composable
private fun AccountTile(
    title: String,
    icon: DeskIconKind,
    connected: Boolean,
    canSync: Boolean,
    onSync: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalGlassPalette.current
    GlassCard(modifier, radius = 18.dp, color = palette.card, borderColor = palette.cardBorder) {
        Row(
            Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(palette.accentSoft),
                contentAlignment = Alignment.Center,
            ) {
                DeskIcon(icon, Modifier.size(20.dp), palette.accent)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    title,
                    color = palette.strong,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        Modifier.size(6.dp)
                            .clip(CircleShape)
                            .background(if (connected) palette.info else palette.warning)
                    )
                    Text(
                        if (connected) "Conectado" else "Sin conexión",
                        color = palette.muted,
                        fontSize = 10.sp,
                        lineHeight = 13.sp,
                    )
                }
            }
            DesktopOutlinePill(
                label = "Sincronizar",
                onClick = onSync,
                enabled = canSync,
                leading = {
                    RefreshIcon(Modifier.size(14.dp), if (canSync) palette.muted else palette.faint)
                },
            )
        }
    }
}

@Composable
private fun DataCard(
    access: PortalAccess,
    accountsError: String?,
    accountOperationInProgress: Boolean,
    onReconnect: () -> Unit,
    onDelete: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    DesktopCard(
        Modifier.fillMaxWidth(),
        radius = 24.dp,
        padding = 22.dp,
        color = palette.panel,
        borderColor = palette.panelBorder,
    ) {
        SettingsCardHeader("Datos y caché", "Almacenamiento local de esta cuenta") { tint ->
            DeskIcon(DeskIconKind.LAYERS, Modifier.size(19.dp), tint)
        }
        Spacer(Modifier.height(14.dp))
        DesktopDivider()
        Spacer(Modifier.height(12.dp))
        Text(
            if (access.mode == AccessMode.LOCAL_ONLY)
                "Lectura local sin conexión. El acceso a los portales aún no se ha comprobado."
            else if (access.sessionRemembered) "Tu acceso está guardado en este dispositivo."
            else
                "No se pudo guardar el acceso. Tendrás que iniciar sesión al volver a abrir la app.",
            color = palette.strong,
            fontSize = 13.sp,
            lineHeight = 19.sp,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "Al cerrar sesión se conserva lo descargado de esta cuenta, bloqueado hasta que vuelvas a identificarte.",
            color = palette.faint,
            fontSize = 11.sp,
            lineHeight = 16.sp,
        )
        accountsError?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = palette.warning, fontSize = 11.sp, lineHeight = 16.sp)
        }
        Spacer(Modifier.height(14.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (access.mode == AccessMode.LOCAL_ONLY) {
                DesktopOutlinePill(
                    label = "Comprobar conexión",
                    onClick = onReconnect,
                    leading = { RefreshIcon(Modifier.size(14.dp), palette.muted) },
                )
            }
            GlassPill(
                Modifier.clickable(
                    enabled = !accountOperationInProgress,
                    role = Role.Button,
                    onClick = onDelete,
                ),
                height = 38.dp,
                color = palette.warningSoft,
                borderColor = Color.Transparent,
            ) {
                DeskIcon(DeskIconKind.ALERT, Modifier.size(14.dp), palette.warning)
                Spacer(Modifier.width(7.dp))
                Text(
                    "Borrar datos de esta cuenta",
                    color = palette.warning,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

/* ---------------------------- Piezas internas ---------------------------- */

@Composable
private fun ThemeSegmented(themeMode: ThemeMode, onThemeChange: (ThemeMode) -> Unit) {
    val palette = LocalGlassPalette.current
    val shape = RoundedCornerShape(50)
    val options = listOf(ThemeMode.LIGHT, ThemeMode.DARK, ThemeMode.SYSTEM)
    Row(
        Modifier.height(38.dp)
            .clip(shape)
            .background(palette.card)
            .border(BorderStroke(1.dp, palette.cardBorder), shape)
            .padding(4.dp)
            .selectableGroup(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEach { mode ->
            val selected = themeMode == mode
            Row(
                Modifier.height(30.dp)
                    .clip(shape)
                    .background(if (selected) palette.panel else Color.Transparent)
                    .border(
                        BorderStroke(1.dp, if (selected) palette.cardBorder else Color.Transparent),
                        shape,
                    )
                    .selectable(
                        selected = selected,
                        role = Role.RadioButton,
                        onClick = { onThemeChange(mode) },
                    )
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                when (mode) {
                    ThemeMode.LIGHT ->
                        SunIcon(
                            Modifier.size(14.dp),
                            if (selected) palette.strong else palette.muted,
                        )
                    ThemeMode.DARK ->
                        MoonIcon(
                            Modifier.size(14.dp),
                            if (selected) palette.strong else palette.muted,
                        )
                    ThemeMode.SYSTEM ->
                        MonitorIcon(
                            Modifier.size(14.dp),
                            if (selected) palette.strong else palette.muted,
                        )
                }
                Text(
                    themeLabel(mode),
                    color = if (selected) palette.strong else palette.muted,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                )
            }
        }
    }
}

private fun themeLabel(mode: ThemeMode): String =
    when (mode) {
        ThemeMode.LIGHT -> "Claro"
        ThemeMode.DARK -> "Oscuro"
        ThemeMode.SYSTEM -> "Sistema"
    }

@Composable
private fun TexturePicker() {
    val appearance = LocalAppearancePreferences.current ?: return
    val current by appearance.texture.collectAsState()
    Column(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Textura de fondo", style = MaterialTheme.typography.titleSmall)
        Box(Modifier.fillMaxWidth().height(68.dp).clip(RoundedCornerShape(14.dp))) {
            Dither(Modifier.matchParentSize(), hero = true)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextureStyle.entries.forEach { style ->
                FilterChip(
                    current == style,
                    { appearance.setTexture(style) },
                    label = { Text(style.title) },
                )
            }
        }
    }
}

@Composable
private fun PalettePicker() {
    val appearance = LocalAppearancePreferences.current
    val selected = appearance?.colorPalette?.collectAsState()?.value ?: AppColorPalette.DEFAULT
    val dark = LocalDarkAppearance.current
    var expanded by remember { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf(false) }
    if (editing && appearance != null) {
        CustomPaletteDialog(appearance.savedCustom ?: selected, { editing = false }) {
            appearance.setColorPalette(it)
            editing = false
        }
    }
    Box {
        OutlinedButton(onClick = { expanded = true }, enabled = appearance != null) {
            Text(selected.label)
            Spacer(Modifier.width(6.dp))
            ChevronDownIcon(Modifier.size(12.dp))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            (AppColorPalette.entries + listOfNotNull(appearance?.savedCustom)).forEach { palette ->
                DropdownMenuItem(
                    text = { Text(palette.label) },
                    leadingIcon = {
                        Box(
                            Modifier.size(16.dp)
                                .clip(CircleShape)
                                .background(if (dark) palette.dark else palette.light)
                        )
                    },
                    onClick = {
                        expanded = false
                        appearance?.setColorPalette(palette)
                    },
                )
            }
            DropdownMenuItem(
                text = {
                    Text(
                        if (appearance?.savedCustom == null) "Crear paleta"
                        else "Editar personalizada"
                    )
                },
                leadingIcon = { DeskIcon(DeskIconKind.SETTINGS, Modifier.size(18.dp)) },
                onClick = {
                    expanded = false
                    editing = true
                },
            )
        }
    }
}

@Composable
private fun LanguageChip(onClick: () -> Unit) {
    val palette = LocalGlassPalette.current
    val shape = RoundedCornerShape(50)
    Row(
        Modifier.height(34.dp)
            .clip(shape)
            .background(palette.card)
            .border(BorderStroke(1.dp, palette.cardBorder), shape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Idioma: Español" }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        GlobeIcon(Modifier.size(15.dp), palette.faint)
        Text("Español", color = palette.faint, fontSize = 12.sp, lineHeight = 16.sp)
        ChevronGlyph(Modifier.size(12.dp), palette.faint)
    }
}

/* ------------------------------ Iconos propios ------------------------------ */

@Composable
private fun PaletteIcon(
    modifier: Modifier = Modifier,
    color: Color = LocalGlassPalette.current.strong,
) {
    Canvas(modifier) {
        val stroke = 1.5.dp.toPx()
        drawCircle(color, size.minDimension * 0.38f, style = Stroke(stroke))
        val dot = size.minDimension * 0.055f
        drawCircle(color, dot, Offset(size.width * 0.36f, size.height * 0.36f))
        drawCircle(color, dot, Offset(size.width * 0.61f, size.height * 0.34f))
        drawCircle(color, dot, Offset(size.width * 0.58f, size.height * 0.60f))
        drawCircle(color, dot, Offset(size.width * 0.36f, size.height * 0.60f))
    }
}

@Composable
private fun LinkIcon(
    modifier: Modifier = Modifier,
    color: Color = LocalGlassPalette.current.strong,
) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round)
        rotate(degrees = -40f) {
            drawRoundRect(
                color,
                Offset(w * 0.10f, h * 0.42f),
                Size(w * 0.34f, h * 0.17f),
                CornerRadius(w * 0.085f),
                style = stroke,
            )
            drawRoundRect(
                color,
                Offset(w * 0.56f, h * 0.42f),
                Size(w * 0.34f, h * 0.17f),
                CornerRadius(w * 0.085f),
                style = stroke,
            )
        }
    }
}

@Composable
private fun MonitorIcon(
    modifier: Modifier = Modifier,
    color: Color = LocalGlassPalette.current.strong,
) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round)
        drawRoundRect(
            color,
            Offset(w * 0.15f, h * 0.22f),
            Size(w * 0.70f, h * 0.48f),
            CornerRadius(w * 0.08f),
            style = stroke,
        )
        drawLine(
            color,
            Offset(w * 0.50f, h * 0.70f),
            Offset(w * 0.50f, h * 0.82f),
            1.5.dp.toPx(),
            cap = StrokeCap.Round,
        )
        drawLine(
            color,
            Offset(w * 0.34f, h * 0.84f),
            Offset(w * 0.66f, h * 0.84f),
            1.5.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}

@Composable
private fun GlobeIcon(
    modifier: Modifier = Modifier,
    color: Color = LocalGlassPalette.current.strong,
) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(color, size.minDimension * 0.36f, style = stroke)
        drawLine(
            color,
            Offset(w * 0.14f, h * 0.50f),
            Offset(w * 0.86f, h * 0.50f),
            1.5.dp.toPx(),
            cap = StrokeCap.Round,
        )
        drawOval(
            color,
            topLeft = Offset(w * 0.31f, h * 0.14f),
            size = Size(w * 0.38f, h * 0.72f),
            style = stroke,
        )
    }
}

@Composable
private fun RefreshIcon(
    modifier: Modifier = Modifier,
    color: Color = LocalGlassPalette.current.strong,
) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = 1.5.dp.toPx()
        drawArc(
            color,
            startAngle = -60f,
            sweepAngle = 280f,
            useCenter = false,
            style = Stroke(stroke, cap = StrokeCap.Round),
        )
        drawPath(
            Path().apply {
                moveTo(w * 0.58f, h * 0.10f)
                lineTo(w * 0.84f, h * 0.22f)
                lineTo(w * 0.68f, h * 0.40f)
            },
            color,
            style = Stroke(stroke, cap = StrokeCap.Round),
        )
    }
}

@Composable
private fun ChevronGlyph(
    modifier: Modifier = Modifier,
    color: Color = LocalGlassPalette.current.faint,
) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        drawPath(
            Path().apply {
                moveTo(w * 0.24f, h * 0.38f)
                lineTo(w * 0.50f, h * 0.64f)
                lineTo(w * 0.76f, h * 0.38f)
            },
            color,
            style = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round),
        )
    }
}

/* -------------------------------- Móvil -------------------------------- */

@Composable
private fun LinkedAccount(title: String, connected: Boolean) {
    Row(
        Modifier.fillMaxWidth().padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surfaceVariant) {
            Text(
                if (connected) "Conectado" else "Sin conexión",
                Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

@Composable
private fun ProfileCard(access: PortalAccess) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(20.dp), color = colors.surface, shadowElevation = 6.dp) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val initials =
                access.student.fullName
                    .trim()
                    .split(Regex("\\s+"))
                    .filter(String::isNotBlank)
                    .take(2)
                    .mapNotNull { it.firstOrNull()?.uppercase() }
                    .joinToString("")
            Box(
                Modifier.size(46.dp).background(BasadritoColors.profileAvatar, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(initials, color = BasadritoColors.ink, fontWeight = FontWeight.Bold)
            }
            Column(Modifier.weight(1f)) {
                Text(access.student.fullName, fontWeight = FontWeight.SemiBold)
                Text(
                    access.student.username,
                    color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun CustomPaletteDialog(
    initial: AppColorPalette,
    close: () -> Unit,
    save: (AppColorPalette) -> Unit,
) {
    var hue by rememberSaveable { mutableIntStateOf(initial.hue) }
    var saturation by rememberSaveable { mutableIntStateOf(initial.saturation) }
    var tint by rememberSaveable { mutableIntStateOf(initial.tint) }
    val draft = remember(hue, saturation, tint) { AppColorPalette.custom(hue, saturation, tint) }
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Paleta personalizada") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (dark in listOf(false, true)) {
                        val colors = draft.glass(dark)
                        CompositionLocalProvider(
                            LocalDarkAppearance provides dark,
                            LocalAppColorPalette provides draft,
                            LocalGlassPalette provides colors,
                        ) {
                            Box(
                                Modifier.weight(1f).height(100.dp).clip(RoundedCornerShape(14.dp))
                            ) {
                                Dither(Modifier.matchParentSize(), hero = true)
                                Text(
                                    if (dark) "Oscuro" else "Claro",
                                    Modifier.padding(8.dp)
                                        .background(colors.panel, CircleShape)
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                    color = colors.accent,
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                PaletteSlider("Tono", hue, 359, "°") { hue = it }
                PaletteSlider("Saturación", saturation, 100, "%") { saturation = it }
                PaletteSlider("Tinte del fondo", tint, 12, "%") { tint = it }
                Text(
                    "La luminosidad se ajusta para mantener el contraste en ambos temas.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = { TextButton({ save(draft) }) { Text("Guardar") } },
        dismissButton = { TextButton(close) { Text("Cancelar") } },
    )
}

@Composable
private fun PaletteSlider(
    label: String,
    value: Int,
    limit: Int,
    suffix: String,
    update: (Int) -> Unit,
) {
    Text("$label · $value$suffix", style = MaterialTheme.typography.labelLarge)
    Slider(
        value.toFloat(),
        { update(kotlin.math.round(it).toInt()) },
        modifier = Modifier.semantics { contentDescription = label },
        valueRange = 0f..limit.toFloat(),
    )
}
