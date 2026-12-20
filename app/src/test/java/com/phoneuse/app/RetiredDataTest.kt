package com.phoneuse.app

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class RetiredDataTest {
    @get:Rule val dir = TemporaryFolder()

    @Test fun findsOnlyWhatRemovedFeaturesLeft() {
        val files = dir.newFolder("files")
        val noBackup = dir.newFolder("no_backup")
        assertEquals(emptyList<File>(), RetiredData.files(files, noBackup))
        val store = File(files, "datastore").apply { mkdirs() }
        val gone = listOf(File(files, "nudges.json"), File(files, "asks.json"), File(store, "appWidget-12.preferences_pb"), File(noBackup, "androidx.work.workdb-wal"))
        val kept = listOf(File(files, "mcp.json"), File(store, "settings.preferences_pb"), File(noBackup, "other.db"))
        (gone + kept).forEach { it.writeText("x") }
        assertEquals(gone.toSet(), RetiredData.files(files, noBackup).toSet())
    }
}
