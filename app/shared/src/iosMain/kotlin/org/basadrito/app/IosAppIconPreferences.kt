package org.basadrito.app

import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.basadrito.app.designsystem.AppIconPreferences
import org.basadrito.app.designsystem.AppIconVariant

/** Swift owns UIKit; Kotlin only reads names and requests icon changes on the main thread. */
interface IosAlternateIconBridge {
    fun supportsIconChoices(): Boolean
    fun currentIconName(): String?
    fun applyIcon(name: String?, completion: IosIconChangeCompletion)
}

/** A protocol keeps the exported Swift callback's types as Bool and Void. */
interface IosIconChangeCompletion {
    fun complete(success: Boolean)
}

/** Read the actual system choice; it survives app restarts without a second preference store. */
internal class IosAppIconPreferences(private val bridge: IosAlternateIconBridge) : AppIconPreferences {
    override val options = iconNames.keys.toList()
    override val description = "Cambia el icono de la pantalla de inicio. iOS mostrará un aviso."
    private val selected = MutableStateFlow(current())
    override val icon = selected.asStateFlow()

    override suspend fun setIcon(icon: AppIconVariant): Boolean = withContext(Dispatchers.Main) {
        if (!bridge.supportsIconChoices() || icon !in options) return@withContext false
        val name = iconNames[icon]
        if (bridge.currentIconName() == name) {
            selected.value = icon
            return@withContext true
        }
        val accepted = suspendCoroutine<Boolean> { continuation ->
            bridge.applyIcon(name, object : IosIconChangeCompletion {
                override fun complete(success: Boolean) {
                    continuation.resume(success)
                }
            })
        }
        selected.value = current()
        accepted && selected.value == icon
    }

    private fun current() =
        iconNames.entries.firstOrNull { it.value == bridge.currentIconName() }?.key
            ?: AppIconVariant.RED

    private companion object {
        val iconNames = linkedMapOf(
            AppIconVariant.ORIGINAL to "AppIconOriginal",
            AppIconVariant.BLACK to "AppIconBlack",
            AppIconVariant.RED to null,
            AppIconVariant.BLUE to "AppIconBlue",
            AppIconVariant.PURPLE to "AppIconPurple",
        )
    }
}
