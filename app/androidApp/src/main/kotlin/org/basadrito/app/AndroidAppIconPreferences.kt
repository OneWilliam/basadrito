package org.basadrito.app

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.annotation.RequiresApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.basadrito.app.designsystem.AppIconPreferences
import org.basadrito.app.designsystem.AppIconVariant

/** El gestor de paquetes conserva la elección incluso al cerrar o actualizar la app. */
internal class AndroidAppIconPreferences(context: Context) : AppIconPreferences {
    private val manager = context.packageManager
    private val components = linkedMapOf(
        AppIconVariant.ORIGINAL to ComponentName(context.packageName, "org.basadrito.app.LauncherOriginal"),
        AppIconVariant.BLACK to ComponentName(context.packageName, "org.basadrito.app.LauncherBlack"),
        AppIconVariant.RED to ComponentName(context.packageName, "org.basadrito.app.LauncherRed"),
        AppIconVariant.BLUE to ComponentName(context.packageName, "org.basadrito.app.LauncherBlue"),
        AppIconVariant.PURPLE to ComponentName(context.packageName, "org.basadrito.app.LauncherPurple"),
    )
    override val options = components.keys.toList()
    override val description =
        "Cambia el icono de inicio. Tu lanzador puede tardar en mostrarlo o quitar un acceso fijado."
    private val selected = MutableStateFlow(selectedIcon())
    override val icon = selected.asStateFlow()

    override suspend fun setIcon(icon: AppIconVariant): Boolean {
        val component = components[icon] ?: return false
        val success = runCatching {
            val before = components.values.associateWith(manager::getComponentEnabledSetting)
            val changes = components.values
                .filter { candidate -> isEnabled(candidate, before.getValue(candidate)) != (candidate == component) }
                .associateWith { candidate ->
                    if (candidate == component) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                    else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                }
            if (changes.isNotEmpty()) {
                if (Build.VERSION.SDK_INT >= 33) applyAtomically(changes)
                else applyOnOlderAndroid(component, before, changes)
            }
        }.isSuccess
        selected.value = selectedIcon()
        return success && selected.value == icon
    }

    private fun selectedIcon(): AppIconVariant =
        components.entries.firstOrNull { (_, component) ->
            isEnabled(component, manager.getComponentEnabledSetting(component))
        }?.key ?: AppIconVariant.ORIGINAL

    private fun isEnabled(component: ComponentName, state: Int): Boolean =
        state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
            (state == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT &&
                component == components.getValue(AppIconVariant.ORIGINAL))

    @RequiresApi(33)
    private fun applyAtomically(changes: Map<ComponentName, Int>) {
        manager.setComponentEnabledSettings(
            changes.map { (component, state) ->
                PackageManager.ComponentEnabledSetting(component, state, PackageManager.DONT_KILL_APP)
            },
        )
    }

    private fun applyOnOlderAndroid(
        chosen: ComponentName,
        before: Map<ComponentName, Int>,
        changes: Map<ComponentName, Int>,
    ) {
        val applied = mutableListOf<ComponentName>()
        try {
            // Habilitar primero el nuevo acceso evita dejar la app sin entrada al launcher.
            for (component in listOf(chosen) + changes.keys.filter { it != chosen }) {
                val state = changes[component] ?: continue
                manager.setComponentEnabledSetting(component, state, PackageManager.DONT_KILL_APP)
                applied += component
            }
        } catch (failure: RuntimeException) {
            for (component in applied.asReversed()) {
                runCatching {
                    manager.setComponentEnabledSetting(
                        component, before.getValue(component), PackageManager.DONT_KILL_APP
                    )
                }
            }
            throw failure
        }
    }
}
