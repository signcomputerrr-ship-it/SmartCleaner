package com.ali.smartcleaner
import java.io.File; import java.io.FileInputStream; import java.security.MessageDigest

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

    fun findDuplicateFiles(dir: File): List<File> {
        val sizeMap = mutableMapOf<Long, MutableList<File>>()
        collectFilesBySize(dir, sizeMap)
        val duplicates = mutableListOf<File>()
        for ((_, sameSizeFiles) in sizeMap) {
            if (sameSizeFiles.size < 2) continue
            val hashMap = mutableMapOf<String, MutableList<File>>()
            for (file in sameSizeFiles) {
                val hash = getQuickHash(file) ?: continue
                hashMap.getOrPut(hash) { mutableListOf() }.add(file)
            }
            for ((_, group) in hashMap) {
                if (group.size > 1) duplicates.addAll(group.drop(1))
            }
        }
        return duplicates.sortedByDescending { it.length() }
    }

    private fun collectFilesBySize(dir: File, map: MutableMap<Long, MutableList<File>>) {
        val files = dir.listFiles() ?: return
        for (file in files) {
            if (file.name.startsWith(".") || file.name == "Android") continue
            if (file.isDirectory) collectFilesBySize(file, map)
            else if (file.length() > 10240L) map.getOrPut(file.length()) { mutableListOf() }.add(file)
        }
    }

    private fun getQuickHash(file: File): String? {
        return try {
            val md = MessageDigest.getInstance("MD5")
            FileInputStream(file).use { fis ->
                val buf = ByteArray(8192)
                val read = fis.read(buf)
                if (read > 0) md.update(buf, 0, read)
            }
            md.digest().joinToString("") { "%02x".format(it) }
        } catch (e: Exception) { null }
    }
}
