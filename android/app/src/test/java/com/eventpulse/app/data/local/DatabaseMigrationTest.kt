package com.eventpulse.app.data.local

import com.eventpulse.app.di.DatabaseModule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DatabaseMigrationTest {

    @Test
    fun `migrations cover sequential v1 to v3 versions`() {
        assertEquals(1, DatabaseModule.MIGRATION_1_2.startVersion)
        assertEquals(2, DatabaseModule.MIGRATION_1_2.endVersion)
        assertEquals(2, DatabaseModule.MIGRATION_2_3.startVersion)
        assertEquals(3, DatabaseModule.MIGRATION_2_3.endVersion)
    }

    @Test
    fun `exported room v3 schema matches entity columns`() {
        val candidates = listOf(
            File("schemas/com.eventpulse.app.data.local.AppDatabase/3.json"),
            File("app/schemas/com.eventpulse.app.data.local.AppDatabase/3.json")
        )
        val schemaFile = candidates.firstOrNull { it.exists() }
        assertTrue("Expected Room v3 schema 3.json to exist", schemaFile != null)
        val json = schemaFile!!.readText()
        assertTrue(json.contains("\"isApplied\""))
        assertTrue(json.contains("\"appliedAtMillis\""))
        assertTrue(json.contains("\"notes\""))
        assertTrue(json.contains("\"custom_alarms\""))
        assertTrue(json.contains("\"monitored_apps\""))
    }
}
