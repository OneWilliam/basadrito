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
    private val components = launcherComponents(context.packageName)
    override val options = components.keys.toList()
    override val description =
        "Cambia el icono de inicio. Tu lanzador puede tardar en mostrarlo o quitar un acceso fijado."
    private val selected = MutableStateFlow(selectedIcon())
    override val icon = selected.asStateFlow()

    init {
        // An APK update can enable the new default while a prior explicit choice stays enabled.
        if (components.values.count { isEnabled(it, manager.getComponentEnabledSetting(it)) } != 1) {
            changeIcon(selected.value)
        }
    }

    override suspend fun setIcon(icon: AppIconVariant): Boolean = changeIcon(icon)

    private fun changeIcon(icon: AppIconVariant): Boolean {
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

    private fun selectedIcon() = readSelected(manager, components)

    private fun isEnabled(component: ComponentName, state: Int): Boolean =
        state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
            (state == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT &&
                component == components.getValue(AppIconVariant.RED))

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

    companion object {
        fun currentVariant(context: Context): AppIconVariant =
            readSelected(context.packageManager, launcherComponents(context.packageName))

        @androidx.annotation.DrawableRes
        fun artwork(variant: AppIconVariant): Int = when (variant) {
            AppIconVariant.ORIGINAL -> R.mipmap.ic_launcher
            AppIconVariant.BLACK -> R.drawable.ic_launcher_black_legacy
            AppIconVariant.RED -> R.drawable.ic_launcher_red_legacy
            AppIconVariant.BLUE -> R.drawable.ic_launcher_blue_legacy
            AppIconVariant.PURPLE -> R.drawable.ic_launcher_purple_legacy
        }

        private fun readSelected(
            manager: PackageManager,
            components: Map<AppIconVariant, ComponentName>,
        ): AppIconVariant =
            components.entries.firstOrNull { (_, component) ->
                manager.getComponentEnabledSetting(component) ==
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            }?.key ?: AppIconVariant.RED

        private fun launcherComponents(packageName: String) = linkedMapOf(
                AppIconVariant.ORIGINAL to ComponentName(packageName, "org.basadrito.app.LauncherOriginal"),
                AppIconVariant.BLACK to ComponentName(packageName, "org.basadrito.app.LauncherBlack"),
                AppIconVariant.RED to ComponentName(packageName, "org.basadrito.app.LauncherRed"),
                AppIconVariant.BLUE to ComponentName(packageName, "org.basadrito.app.LauncherBlue"),
                AppIconVariant.PURPLE to ComponentName(packageName, "org.basadrito.app.LauncherPurple"),
            )
    }
}
