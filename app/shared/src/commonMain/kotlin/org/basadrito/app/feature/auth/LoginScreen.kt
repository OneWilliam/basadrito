package org.basadrito.app.feature.auth

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
                            Text(
                                "Términos de uso y condiciones · Política de privacidad",
                                Modifier.fillMaxWidth(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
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
    val selected = LocalAppColorPalette.current
    val usesDefault = selected == AppColorPalette.DEFAULT
    val glass = selected.glass(darkMode = true)
    val scheme =
        if (usesDefault) darkColorScheme(primary = Color(0xFFFF6B5E), surface = Color(0xFF0A0A0B))
        else DarkColorScheme.withPalette(glass)
    MaterialTheme(colorScheme = scheme) {
        Box(
            Modifier.fillMaxSize()
                .background(
                    Brush.radialGradient(
                        if (usesDefault) listOf(Color(0xFF321114), Color(0xFF0C0C0C))
                        else listOf(glass.meshWarm, glass.base),
                        center = androidx.compose.ui.geometry.Offset(900f, 0f),
                        radius = 1500f,
                    )
                ),
            contentAlignment = Alignment.Center,
        ) {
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
                            if (usesDefault) Color(0xFF393336) else glass.panelBorder,
                        ),
                ) {
                    Column(
                        Modifier.padding(32.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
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
                        Text(
                            "Términos de uso y condiciones · Política de privacidad",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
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
}

@Composable
private fun LoginHero() {
    // El diseño incluye 44 px de barra de estado: la aplicación usa los insets reales del sistema.
    Box(Modifier.fillMaxWidth().height(293.dp).clipToBounds()) {
        if (LocalDarkAppearance.current) {
            Box(
                Modifier.offset(x = (-70).dp, y = (-24).dp)
                    .size(240.dp)
                    .background(Color.White.copy(alpha = .04f), CircleShape)
            )
            Box(
                Modifier.align(Alignment.TopEnd)
                    .offset(x = 40.dp, y = 66.dp)
                    .size(180.dp)
                    .background(Color.White.copy(alpha = .04f), CircleShape)
            )
            DarkBrandMark(
                Modifier.align(Alignment.TopCenter).offset(y = 36.dp).size(143.dp, 155.dp)
            )
        } else {
            Image(
                painterResource(Res.drawable.login_deco_left),
                null,
                Modifier.offset(x = (-70).dp, y = (-24).dp).size(240.dp),
            )
            Image(
                painterResource(Res.drawable.login_deco_right),
                null,
                Modifier.align(Alignment.TopEnd).offset(x = 40.dp, y = 66.dp).size(180.dp),
            )
            Image(
                painterResource(Res.drawable.login_deco_small),
                null,
                Modifier.align(Alignment.TopEnd).offset(x = (-30).dp, y = (-24).dp).size(60.dp),
            )
            Image(
                painterResource(Res.drawable.login_glow),
                null,
                Modifier.align(Alignment.TopCenter).offset(y = (-54).dp).size(300.dp),
            )
            Image(
                painterResource(Res.drawable.logo),
                "Logo de Basadrito",
                contentScale = ContentScale.FillBounds,
                modifier =
                    Modifier.align(Alignment.TopCenter)
                        .offset(y = 36.dp)
                        .size(width = 154.dp, height = 141.dp),
            )
        }
        Text(
            "Basadrito",
            Modifier.align(Alignment.TopCenter).offset(y = 194.dp),
            style =
                MaterialTheme.typography.displaySmall.copy(
                    fontSize = 36.sp,
                    lineHeight = 44.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.72).sp,
                ),
            color =
                if (LocalDarkAppearance.current) MaterialTheme.colorScheme.onBackground
                else BasadritoColors.ink,
        )
    }
}
