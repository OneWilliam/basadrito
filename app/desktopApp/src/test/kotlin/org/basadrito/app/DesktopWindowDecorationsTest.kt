package org.basadrito.app

import com.jetbrains.JBR
import java.awt.Color
import java.awt.EventQueue
import java.awt.Frame
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class DesktopWindowDecorationsTest {
    @Test
    fun windowsKeepsItsFrameWithTransparentCaptionControls() {
        if (!System.getProperty("os.name").startsWith("Windows", ignoreCase = true)) return
        val decorations =
            assertNotNull(JBR.getWindowDecorations(), "Desktop must run on JBR, not a standard JDK")
        EventQueue.invokeAndWait {
            val frame = Frame("Basadrito")
            try {
                val titleBar = createDesktopTitleBar(decorations)
                decorations.setCustomTitleBar(frame, titleBar)
                frame.setSize(720, 520)
                frame.addNotify()
                assertFalse(frame.isUndecorated)
                assertSame(frame, titleBar.containingWindow)
                assertEquals(true, titleBar.properties["controls.visible"])
                assertEquals(Color(0, 0, 0, 0), titleBar.properties["controls.background.normal"])
                assertEquals(Color(0, 0, 0, 0), titleBar.properties["controls.background.inactive"])
                assertTrue(titleBar.rightInset > 0f, "Native caption buttons must reserve space")
            } finally {
                decorations.setCustomTitleBar(frame, null)
                frame.dispose()
            }
        }
    }
}
