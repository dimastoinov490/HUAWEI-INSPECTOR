package com.huawei.routerinspector.scanner

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Writes the research report as a JSON + TXT pair into the app's own external files directory
 * (no storage permission needed, files stay private to the app and can be shared by the user).
 */
class ResearchReportStore(private val context: Context) {

    fun save(report: ResearchReport): List<String> {
        val root = context.getExternalFilesDir(null) ?: context.filesDir
        val directory = File(root, DIRECTORY_NAME)
        if (!directory.exists() && !directory.mkdirs()) {
            return emptyList()
        }
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US)
            .format(Date(report.finishedAtMillis ?: report.startedAtMillis))
        val baseName = "huawei-research-$stamp"
        val jsonFile = File(directory, "$baseName.json")
        val txtFile = File(directory, "$baseName.txt")
        return try {
            jsonFile.writeText(report.toJson(), Charsets.UTF_8)
            txtFile.writeText(report.toText(), Charsets.UTF_8)
            listOf(jsonFile.absolutePath, txtFile.absolutePath)
        } catch (_: Exception) {
            emptyList()
        }
    }

    companion object {
        private const val DIRECTORY_NAME = "research-reports"
    }
}
