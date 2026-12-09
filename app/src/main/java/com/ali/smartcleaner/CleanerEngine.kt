package com.ali.smartcleaner
import java.io.File

data class CleanResult(val filesDeleted: Int, val foldersDeleted: Int, val bytesFreed: Long)

object CleanerEngine {
    private val junkExtensions = listOf("tmp", "temp", "log", "bak", "chk", "old")

    fun cleanDirectory(dir: File): CleanResult {
        var filesDeleted = 0; var foldersDeleted = 0; var bytesFreed = 0L
        val files = dir.listFiles() ?: return CleanResult(0, 0, 0)
        for (file in files) {
            if (file.name.startsWith(".")) continue
            if (file.isDirectory) {
                val sub = cleanDirectory(file)
                filesDeleted += sub.filesDeleted; foldersDeleted += sub.foldersDeleted; bytesFreed += sub.bytesFreed
                if (file.listFiles()?.isEmpty() == true && file.delete()) foldersDeleted++
            } else if (file.extension.lowercase() in junkExtensions || file.length() == 0L) {
                val size = file.length()
                if (file.delete()) { filesDeleted++; bytesFreed += size }
            }
        }
        return CleanResult(filesDeleted, foldersDeleted, bytesFreed)
    }

    fun findLargeFiles(dir: File, minSizeBytes: Long = 50L * 1024 * 1024, result: MutableList<File> = mutableListOf()): List<File> {
        val files = dir.listFiles() ?: return result
        for (file in files) {
            if (file.name.startsWith(".")) continue
            if (file.isDirectory) findLargeFiles(file, minSizeBytes, result)
            else if (file.length() >= minSizeBytes) result.add(file)
        }
        return result.sortedByDescending { it.length() }
    }
}
