package org.basadrito.app

import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.basadrito.app.designsystem.AppIconPreferences
import org.basadrito.app.designsystem.AppIconVariant
import platform.UIKit.UIApplication

/** Read the actual system choice; it survives app restarts without a second preference store. */
internal class IosAppIconPreferences(private val application: UIApplication) : AppIconPreferences {
    override val options = iconNames.keys.toList()
    override val description = "Cambia el icono de la pantalla de inicio. iOS mostrará un aviso."
    private val selected = MutableStateFlow(current())
    override val icon = selected.asStateFlow()

    override suspend fun setIcon(icon: AppIconVariant): Boolean = withContext(Dispatchers.Main) {
        if (!application.supportsAlternateIcons || icon !in options) return@withContext false
        val name = iconNames[icon]
        if (application.alternateIconName == name) {
            selected.value = icon
            return@withContext true
        }
        val accepted = suspendCoroutine<Boolean> { continuation ->
            application.setAlternateIconName(name) { error ->
                continuation.resume(error == null)
            }
        }
        selected.value = current()
        accepted && selected.value == icon
    }

    private fun current() =
        iconNames.entries.firstOrNull { it.value == application.alternateIconName }?.key
            ?: AppIconVariant.ORIGINAL

    private companion object {
        val iconNames = linkedMapOf(
            AppIconVariant.ORIGINAL to null,
            AppIconVariant.BLACK to "AppIconBlack",
            AppIconVariant.RED to "AppIconRed",
            AppIconVariant.BLUE to "AppIconBlue",
            AppIconVariant.PURPLE to "AppIconPurple",
        )
    }
}
