package org.basadrito.app

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.basadrito.app.designsystem.AppIconVariant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AndroidAppIconPreferencesTest {
    @Test
    fun switchesOneLauncherIconAndRestoresOriginalWithoutRemovingMainActivity() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val preferences = AndroidAppIconPreferences(context)
        val restore = preferences.icon.value
        runBlocking {
            try {
                val resourceIds = mutableSetOf<Int>()
                for (choice in preferences.options + AppIconVariant.ORIGINAL) {
                    assertTrue(preferences.setIcon(choice))
                    val resolved = context.packageManager.queryIntentActivities(launcherIntent(context), 0)
                    assertEquals(1, resolved.size)
                    val alias = resolved.single().activityInfo
                    assertEquals(MainActivity::class.java.name, alias.targetActivity)
                    assertNotEquals(0, alias.iconResource)
                    if (choice != AppIconVariant.ORIGINAL || resourceIds.isEmpty())
                        assertTrue(resourceIds.add(alias.iconResource))
                    assertEquals(choice, AndroidAppIconPreferences(context).icon.value)
                    assertEquals(choice, AndroidAppIconPreferences.currentVariant(context))
                    assertNotEquals(0, AndroidAppIconPreferences.artwork(choice))
                    val consultor = Intent(Intent.ACTION_VIEW).apply {
                        data = android.net.Uri.parse("${context.packageName}://consultor")
                        addCategory(Intent.CATEGORY_BROWSABLE)
                        setPackage(context.packageName)
                    }
                    assertEquals(
                        MainActivity::class.java.name,
                        context.packageManager.resolveActivity(consultor, PackageManager.MATCH_DEFAULT_ONLY)
                            ?.activityInfo?.name,
                    )
                }
                assertEquals(preferences.options.size, resourceIds.size)
            } finally {
                assertTrue(preferences.setIcon(restore))
            }
        }
    }

    @Test
    fun redIsDefaultButDoesNotOverwriteAnExplicitChoiceDuringUpgrade() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val manager = context.packageManager
        val components = listOf("Original", "Black", "Red", "Blue", "Purple").associateWith {
            ComponentName(context.packageName, "org.basadrito.app.Launcher$it")
        }
        val before = components.values.associateWith(manager::getComponentEnabledSetting)
        try {
            components.values.forEach {
                manager.setComponentEnabledSetting(
                    it, PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, PackageManager.DONT_KILL_APP
                )
            }
            assertEquals(AppIconVariant.RED, AndroidAppIconPreferences.currentVariant(context))
            assertEquals(
                components.getValue("Red").className,
                manager.queryIntentActivities(launcherIntent(context), 0).single().activityInfo.name,
            )
            manager.setComponentEnabledSetting(
                components.getValue("Purple"),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP,
            )
            assertEquals(AppIconVariant.PURPLE, AndroidAppIconPreferences.currentVariant(context))
            assertEquals(AppIconVariant.PURPLE, AndroidAppIconPreferences(context).icon.value)
            assertEquals(
                components.getValue("Purple").className,
                manager.queryIntentActivities(launcherIntent(context), 0).single().activityInfo.name,
            )
        } finally {
            before.forEach { (component, state) ->
                manager.setComponentEnabledSetting(component, state, PackageManager.DONT_KILL_APP)
            }
        }
    }

    private fun launcherIntent(context: Context) =
        Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setPackage(context.packageName)
}
