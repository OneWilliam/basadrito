package org.basadrito.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AndroidConsultantHistoryTest {
    @Test
    fun restoresAfterReopeningAndNeverReadsAnotherAccount() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val first = UUID.randomUUID().toString()
        val second = UUID.randomUUID().toString()
        val store = AndroidConsultantHistory(context)
        val json = """[{"consulta":"solo un dato de prueba"}]"""
        try {
            store.write(first, json)
            assertEquals(json, AndroidConsultantHistory(context).read(first))
            assertNull(store.read(second))
            store.delete(first)
            assertNull(store.read(first))
        } finally {
            store.delete(first)
        }
    }
}
