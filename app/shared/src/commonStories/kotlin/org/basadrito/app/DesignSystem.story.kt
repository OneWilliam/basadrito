package org.basadrito.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import basadrito.app.shared.generated.resources.Res
import basadrito.app.shared.generated.resources.icon_lock
import basadrito.app.shared.generated.resources.icon_user
import org.basadrito.app.designsystem.BasadritoMascot
import org.basadrito.app.designsystem.BasadritoPrimaryButton
import org.basadrito.app.designsystem.BasadritoTextField
import org.basadrito.app.designsystem.DeskIconKind
import org.basadrito.app.designsystem.DesktopPill
import org.basadrito.app.designsystem.DesktopStat
import org.basadrito.app.designsystem.GlassCard
import org.basadrito.app.designsystem.GlassLabel
import org.basadrito.app.designsystem.GlassPill
import org.basadrito.app.designsystem.GlassSectionTitle
import org.basadrito.app.designsystem.GlassStatusChip
import org.basadrito.app.designsystem.GlassSwitch
import org.basadrito.app.designsystem.InitialsAvatar
import org.basadrito.app.designsystem.LocalGlassPalette
import org.basadrito.app.designsystem.compactText
import org.basadrito.app.designsystem.decimalText
import org.basadrito.app.designsystem.fixedText
import org.basadrito.app.designsystem.signedDecimal
import org.basadrito.app.designsystem.wholeText
import org.jetbrains.compose.storytale.story

/** Botón primario del diseño móvil (Login). Estados apilados. */
val `PrimaryButtonStates` by
    story(group = "Design System") {
        val dark by parameter(false)
        StoryGallery(dark) {
            Column(Modifier.width(320.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                BasadritoPrimaryButton(enabled = true, loading = false, loadingMessage = "") {}
                BasadritoPrimaryButton(enabled = false, loading = false, loadingMessage = "") {}
                BasadritoPrimaryButton(
                    enabled = true,
                    loading = true,
                    loadingMessage = "Verificando acceso…",
                ) {}
            }
        }
    }

/** Campo de texto del diseño móvil (Login). Prueba foco, contraseña y deshabilitado. */
val `TextField` by
    story(group = "Design System") {
        val dark by parameter(false)
        var value by parameter("202112345")
        var password by parameter("secreto")
        StoryGallery(dark) {
            Column(Modifier.width(360.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                BasadritoTextField(
                    value,
                    { value = it },
                    "Usuario Moodle",
                    "202112345",
                    Res.drawable.icon_user,
                    enabled = true,
                )
                BasadritoTextField(
                    password,
                    { password = it },
                    "Contraseña",
                    "••••••••",
                    Res.drawable.icon_lock,
                    enabled = true,
                    isPassword = true,
                )
            }
        }
    }

/** Interruptor glass compartido por calendario y editor de agenda. */
val `GlassSwitch` by
    story(group = "Design System") {
        val dark by parameter(false)
        val checked by parameter(true)
        val enabled by parameter(true)
        StoryGallery(dark) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                GlassSwitch(checked, enabled, Color(0xFF6656D9), {}, "Interruptor de ejemplo")
                GlassSwitch(!checked, enabled, Color(0xFF6656D9), {}, "Interruptor opuesto")
            }
        }
    }

/** Chip de estado glass con icono opcional. */
val `GlassStatusChip` by
    story(group = "Design System") {
        val dark by parameter(false)
        StoryGallery(dark) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassStatusChip(
                    "Al día",
                    foreground = Color(0xFF2FA97C),
                    icon = DeskIconKind.CHECK_CIRCLE,
                )
                GlassStatusChip(
                    "2 pendientes",
                    foreground = LocalGlassPalette.current.accent,
                    icon = DeskIconKind.CLOCK,
                )
                GlassStatusChip("Sin datos", foreground = LocalGlassPalette.current.muted)
            }
        }
    }

/** Métrica compacta de escritorio y formatos de nota compartidos. */
val `DesktopStatYFormatos` by
    story(group = "Design System") {
        val dark by parameter(false)
        StoryGallery(dark) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    DesktopStat(decimalText(65.4545), "Promedio", "/ 20")
                    DesktopStat(wholeText(144.0), "Créditos", labelMaxLines = 2)
                    DesktopStat(signedDecimal(0.75, 2), "vs. Unidad 1")
                }
                org.basadrito.app.designsystem.GlassLabel(
                    "decimalText(65.4545) = \"${decimalText(65.4545)}\" · fixedText(14.7, 2) = \"${fixedText(14.7, 2)}\" · " +
                        "compactText(13.0) = \"${compactText(13.0)}\""
                )
            }
        }
    }

/** Piezas translúcidas de la paleta Glass, sobre la base real de cada tema. */
val `GlassPieces` by
    story(group = "Design System") {
        val dark by parameter(false)
        StoryGallery(dark) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                GlassCard {
                    Column(Modifier.padding(16.dp)) {
                        GlassSectionTitle("GlassCard")
                        GlassLabel("Tarjeta translúcida con borde ajustado por tema.")
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    DesktopPill("Hoy", selected = true)
                    DesktopPill("Semana", selected = false)
                    DesktopPill("Todo", enabled = false)
                }
                GlassPill {
                    InitialsAvatar("BR", size = 30.dp, fontSize = 12.sp)
                    GlassLabel("Panel flotante estilo escritorio")
                }
            }
        }
    }

/** Mascota de Basadrito; el knob cambia el estado de ánimo para revisar cada pose. */
val `Mascota` by
    story(group = "Design System") {
        val dark by parameter(false)
        val mood by parameter("Idle")
        StoryGallery(dark) {
            Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                BasadritoMascot(
                    modifier = Modifier.width(180.dp),
                    mood =
                        when (mood) {
                            "Thinking" -> org.basadrito.app.designsystem.MascotMood.Thinking
                            "Listening" -> org.basadrito.app.designsystem.MascotMood.Listening
                            "Happy" -> org.basadrito.app.designsystem.MascotMood.Happy
                            else -> org.basadrito.app.designsystem.MascotMood.Idle
                        },
                )
            }
        }
    }
