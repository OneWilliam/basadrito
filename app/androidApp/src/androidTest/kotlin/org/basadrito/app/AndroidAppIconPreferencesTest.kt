package org.basadrito.app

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

    private fun launcherIntent(context: Context) =
        Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setPackage(context.packageName)
}
