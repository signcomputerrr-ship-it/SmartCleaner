package com.ali.smartcleaner
import java.io.File

object SecurityScanner {
    private val riskyExtensions = listOf("apk", "xapk", "apks", "exe", "bat", "vbs")

    fun findRiskyFiles(dir: File, result: MutableList<File> = mutableListOf()): List<File> {
        val files = dir.listFiles() ?: return result
        for (file in files) {
            if (file.name.startsWith(".") || file.name == "Android") continue
            if (file.isDirectory) findRiskyFiles(file, result)
            else if (file.extension.lowercase() in riskyExtensions) result.add(file)
        }
        return result.sortedByDescending { it.length() }
    }
}
