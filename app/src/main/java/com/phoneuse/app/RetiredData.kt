package com.phoneuse.app

import android.content.Context
import java.io.File

/**
 * Deletes what removed features (the home tiles, nudges, notification analysis, home-screen widgets, alarm voice approval) left in the app's
 * files, some of it taken from notifications. Their database tables go in ChatDbSchema, their settings in
 * [SettingsStore.dropRetiredPrefs]. Runs at every start and does nothing once they are gone.
 */
internal object RetiredData {
    private val PREFS = listOf("nudges", "widget_tiles", "widget_brief", "alarm_voice")

    fun delete(context: Context) {
        for (name in PREFS) {
            if (File(context.dataDir, "shared_prefs/$name.xml").exists()) context.deleteSharedPreferences(name)
        }
        files(context.filesDir, context.noBackupFilesDir).forEach { it.delete() }
    }

    /** Nudges and typed asks, the widgets' state, and the job database of their background work. */
    fun files(filesDir: File, noBackupDir: File): List<File> =
        listOf("nudges.json", "asks.json").map { File(filesDir, it) }.filter { it.exists() } +
            File(filesDir, "datastore").listFiles { f -> f.name.startsWith("GlanceAppWidgetManager") || f.name.startsWith("appWidget-") }.orEmpty() +
            noBackupDir.listFiles { f -> f.name.startsWith("androidx.work.workdb") }.orEmpty()
}
