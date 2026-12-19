package org.basadrito.app

import android.app.Notification
import androidx.core.app.NotificationCompat
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class AndroidNotificationAppearanceTest {
    @Test
    fun choosesPluralTitlesAndDoesNotInventASenderOrPreview() {
        assertEquals(
            AndroidNotificationText("Mensaje de Ana", "Nos vemos en el aula", "Aula virtual"),
            messageNotificationText(" Ana ", 1, "Nos vemos en el aula"),
        )
        assertEquals(
            AndroidNotificationText("Mensajes de Ana", "3 mensajes sin leer.", "Aula virtual"),
            messageNotificationText("Ana", 3, " "),
        )
        assertEquals(
            AndroidNotificationText("Mensaje nuevo", "Tienes un mensaje sin leer.", "Aula virtual"),
            messageNotificationText("", 1, ""),
        )
    }

    @Test
    fun retainsAnAcademicReminderAndLabelsItsSource() {
        assertEquals(
            AndroidNotificationText("Tu clase empieza en 5 min", "Cálculo", "Horario"),
            academicNotificationText("class:2:fixture", "Tu clase empieza en 5 min", "Cálculo"),
        )
        assertEquals(
            "Calendario académico",
            academicNotificationText("exam:2026-II:18", "Exámenes sustitutorios", "").source,
        )
    }

    @Test
    fun privateCardUsesLauncherArtAndPublishesOnlyNeutralLockscreenCopy() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val card =
            AndroidNotificationAppearance(context)
                .privateCard(
                    "fixture",
                    messageNotificationText("Ana", 1, "Texto privado"),
                    NotificationCompat.CATEGORY_MESSAGE,
                )
                .build()

        assertEquals(Notification.VISIBILITY_PRIVATE, card.visibility)
        assertEquals(R.drawable.ic_notification, card.smallIcon.resId)
        assertNotNull(card.getLargeIcon())
        assertEquals("Mensaje de Ana", card.extras.getCharSequence(Notification.EXTRA_TITLE))
        assertEquals("Texto privado", card.extras.getCharSequence(Notification.EXTRA_TEXT))
        val publicCopy = requireNotNull(card.publicVersion)
        assertEquals(card.color, publicCopy.color)
        assertEquals("Notificación de Basadrito", publicCopy.extras.getCharSequence(Notification.EXTRA_TITLE))
        assertEquals("Desbloquea para ver los detalles.", publicCopy.extras.getCharSequence(Notification.EXTRA_TEXT))
    }
}
