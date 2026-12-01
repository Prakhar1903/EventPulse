package com.eventpulse.app.data.local

import com.eventpulse.app.di.DatabaseModule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DatabaseMigrationTest {

    @Test
    fun `migrations cover sequential v1 to v4 versions`() {
        assertEquals(1, DatabaseModule.MIGRATION_1_2.startVersion)
        assertEquals(2, DatabaseModule.MIGRATION_1_2.endVersion)
        assertEquals(2, DatabaseModule.MIGRATION_2_3.startVersion)
        assertEquals(3, DatabaseModule.MIGRATION_2_3.endVersion)
        assertEquals(3, DatabaseModule.MIGRATION_3_4.startVersion)
        assertEquals(4, DatabaseModule.MIGRATION_3_4.endVersion)
    }

    @Test
    fun `exported room v4 schema matches entity columns`() {
        val candidates = listOf(
            File("schemas/com.eventpulse.app.data.local.AppDatabase/4.json"),
            File("app/schemas/com.eventpulse.app.data.local.AppDatabase/4.json")
        )
        val schemaFile = candidates.firstOrNull { it.exists() }
        assertTrue("Expected Room v4 schema 4.json to exist", schemaFile != null)
        val json = schemaFile!!.readText()
        assertTrue(json.contains("\"isApplied\""))
        assertTrue(json.contains("\"appliedAtMillis\""))
        assertTrue(json.contains("\"notes\""))
        assertTrue(json.contains("\"pipelineStage\""))
        assertTrue(json.contains("\"isPendingAi\""))
        assertTrue(json.contains("\"pendingImagePath\""))
        assertTrue(json.contains("\"pendingSourceType\""))
        assertTrue(json.contains("\"custom_alarms\""))
        assertTrue(json.contains("\"monitored_apps\""))
    }
}
