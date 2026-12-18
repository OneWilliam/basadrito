package org.basadrito.app.feature.auth

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import basadrito.app.shared.generated.resources.*
import org.basadrito.app.BasadritoLinks
import org.basadrito.app.designsystem.*
import org.jetbrains.compose.resources.painterResource

/** Se conserva el formulario real de Moodle e Intranet. */
@Composable
fun LoginScreen(
    state: AuthUiState,
    onUsernameChange: (String) -> Unit,
    onMoodlePasswordChange: (String) -> Unit,
    onIntranetPasswordChange: (String) -> Unit,
    onLogin: () -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    val canSubmit =
        state.username.isNotBlank() && state.moodlePassword.isNotBlank() && !state.isLoading
    val dark = LocalDarkAppearance.current
    val palette = LocalGlassPalette.current
    val usesDefault = LocalAppColorPalette.current == AppColorPalette.DEFAULT
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= 760.dp) {
            DesktopLogin(
                state,
                onUsernameChange,
                onMoodlePasswordChange,
                onIntranetPasswordChange,
                onLogin,
                canSubmit,
            )
        } else {
            Box(
                Modifier.fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            if (!usesDefault)
                                listOf(palette.meshWarm, palette.meshRed, palette.base)
                            else if (dark)
                                listOf(Color(0xFF0B0B0B), Color(0xFF141416), Color(0xFF1B1C20))
                            else
                                listOf(
                                    BasadritoColors.loginStart,
                                    BasadritoColors.loginMiddle,
                                    BasadritoColors.loginEnd,
                                )
                        )
                    ),
                contentAlignment = Alignment.TopCenter,
            ) {
                org.basadrito.app.designsystem.Dither(Modifier.matchParentSize(), hero = true)
                Column(
                    Modifier.widthIn(max = 480.dp)
                        .fillMaxWidth()
                        .fillMaxHeight()
                        .imePadding()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .verticalScroll(rememberScrollState())
                ) {
                    LoginHero()
                    Surface(
                        Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.surface,
                        shape =
                            RoundedCornerShape(
                                topStart = BasadritoTokens.sheetRadius,
                                topEnd = BasadritoTokens.sheetRadius,
                            ),
                    ) {
                        Column(
                            Modifier.fillMaxWidth()
                                .padding(horizontal = BasadritoTokens.formPadding)
                                .padding(top = 28.dp, bottom = 30.dp),
                            verticalArrangement = Arrangement.spacedBy(BasadritoTokens.fieldGap),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    "Inicia sesión",
                                    style =
                                        MaterialTheme.typography.headlineSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = (-0.24).sp,
                                        ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    "Usa tus credenciales institucionales",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            BasadritoTextField(
                                state.username,
                                onUsernameChange,
                                "Código universitario",
                                "Ingresa tu código",
                                Res.drawable.icon_user,
                                !state.isLoading,
                            )
                            BasadritoTextField(
                                state.moodlePassword,
                                onMoodlePasswordChange,
                                "Contraseña Moodle",
                                "Ingresa tu contraseña",
                                Res.drawable.icon_lock,
                                !state.isLoading,
                                isPassword = true,
                            )
                            BasadritoTextField(
                                state.intranetPassword,
                                onIntranetPasswordChange,
                                "Contraseña Intranet",
                                "Vacía: usar la de Moodle",
                                Res.drawable.icon_lock,
                                !state.isLoading,
                                isPassword = true,
                                imeAction = ImeAction.Done,
                                onSubmit = { if (canSubmit) onLogin() },
                            )
                            TextButton(
                                onClick = { uriHandler.openUri("https://campus.unjbg.edu.pe/") },
                                modifier = Modifier.align(Alignment.End),
                                enabled = !state.isLoading,
                                contentPadding = PaddingValues(0.dp),
                                colors =
                                    ButtonDefaults.textButtonColors(
                                        contentColor = MaterialTheme.colorScheme.onSurface
                                    ),
                            ) {
                                Text(
                                    "¿Olvidaste tu contraseña?",
                                    style =
                                        MaterialTheme.typography.labelMedium.copy(
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                )
                            }
                            state.errorMessage?.let { error ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.errorContainer,
                                ) {
                                    Text(
                                        error,
                                        Modifier.fillMaxWidth().padding(12.dp),
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            }
                            BasadritoPrimaryButton(
                                canSubmit,
                                state.isLoading,
                                state.loadingMessage,
                                onLogin,
                            )
                            LegalLinks { url -> runCatching { uriHandler.openUri(url) } }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopLogin(
    state: AuthUiState,
    onUsernameChange: (String) -> Unit,
    onMoodlePasswordChange: (String) -> Unit,
    onIntranetPasswordChange: (String) -> Unit,
    onLogin: () -> Unit,
    canSubmit: Boolean,
) {
    val uriHandler = LocalUriHandler.current
    val glass = LocalGlassPalette.current
    Box(
        Modifier.fillMaxSize().background(glass.base),
        contentAlignment = Alignment.Center,
    ) {
        Dither(Modifier.matchParentSize(), hero = true)
        Column(
            Modifier.fillMaxHeight().verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Surface(
                Modifier.widthIn(max = 440.dp).fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                border =
                    androidx.compose.foundation.BorderStroke(
                        1.dp,
                        glass.panelBorder,
                    ),
            ) {
                Column(
                    Modifier.padding(32.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Image(
                        painterResource(
                            if (LocalDarkAppearance.current) Res.drawable.basadrito_red
                            else Res.drawable.logo
                        ),
                        null,
                        Modifier.size(52.dp),
                    )
                    Text(
                        "Inicia sesión",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        "Usa tus credenciales institucionales",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    BasadritoTextField(
                        state.username,
                        onUsernameChange,
                        "Código universitario",
                        "Ingresa tu código",
                        Res.drawable.icon_user,
                        !state.isLoading,
                    )
                    BasadritoTextField(
                        state.moodlePassword,
                        onMoodlePasswordChange,
                        "Contraseña Moodle",
                        "Ingresa tu contraseña",
                        Res.drawable.icon_lock,
                        !state.isLoading,
                        isPassword = true,
                    )
                    BasadritoTextField(
                        state.intranetPassword,
                        onIntranetPasswordChange,
                        "Contraseña Intranet",
                        "Vacía: usar la de Moodle",
                        Res.drawable.icon_lock,
                        !state.isLoading,
                        isPassword = true,
                        imeAction = ImeAction.Done,
                        onSubmit = { if (canSubmit) onLogin() },
                    )
                    TextButton(
                        onClick = { uriHandler.openUri("https://campus.unjbg.edu.pe/") },
                        enabled = !state.isLoading,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    ) {
                        Text("¿Olvidaste tu contraseña?")
                    }
                    state.errorMessage?.let {
                        Text(it, color = MaterialTheme.colorScheme.error)
                    }
                    LegalLinks { url -> runCatching { uriHandler.openUri(url) } }
                }
            }
            Spacer(Modifier.height(20.dp))
            Box(Modifier.widthIn(max = 360.dp).fillMaxWidth()) {
                BasadritoPrimaryButton(
                    canSubmit,
                    state.isLoading,
                    state.loadingMessage,
                    onLogin,
                )
            }
        }
    }
}

@Composable
private fun LoginHero() {
    // El diseño incluye 44 px de barra de estado: la aplicación usa los insets reales del sistema.
    Box(Modifier.fillMaxWidth().height(254.dp).clipToBounds()) {
        Image(
            painterResource(
                if (LocalDarkAppearance.current) Res.drawable.basadrito_red else Res.drawable.logo
            ),
            null,
            modifier = Modifier.align(Alignment.TopCenter).offset(y = 32.dp).size(132.dp),
            contentScale = ContentScale.Fit,
        )
        Text(
            "Basadrito",
            Modifier.align(Alignment.TopCenter).offset(y = 168.dp),
            style =
                MaterialTheme.typography.displaySmall.copy(
                    fontSize = 36.sp,
                    lineHeight = 44.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.72).sp,
                ),
            color = LocalGlassPalette.current.strong,
        )
    }
}

@Composable
private fun LegalLinks(open: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf(
            "Términos de uso" to BasadritoLinks.TERMS,
            "Privacidad" to BasadritoLinks.PRIVACY,
            "Guía" to BasadritoLinks.GUIDE,
        ).forEachIndexed { index, (label, url) ->
            if (index > 0)
                Text(
                    "·",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            TextButton(
                onClick = { open(url) },
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                modifier = Modifier.heightIn(min = 32.dp),
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
