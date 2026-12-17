package com.marsa.httpserver

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import java.io.InputStream

data class FileEntry(
    val name: String,
    val isDirectory: Boolean,
    val size: Long,
    val lastModified: Long,
    val mimeType: String,
    val path: String
)

class SafStorageManager(
    private val context: Context,
    private val rootUri: Uri
) {
    private val rootDoc: DocumentFile?
        get() = DocumentFile.fromTreeUri(context, rootUri)

    private fun sanitizePath(relativePath: String): List<String> {
        return relativePath
            .replace("\\", "/")
            .split("/")
            .filter { it.isNotBlank() && it != "." && it != ".." }
    }

    fun resolve(relativePath: String): DocumentFile? {
        var current = rootDoc ?: return null
        val segments = sanitizePath(relativePath)
        for (segment in segments) {
            current = current.findFile(segment) ?: return null
        }
        return current
    }

    fun countFilesRecursive(maxDepth: Int = 3): Int {
        fun count(doc: DocumentFile?, depth: Int): Int {
            if (doc == null || depth > maxDepth) return 0
            var total = 0
            doc.listFiles().forEach {
                if (it.isDirectory) {
                    total += count(it, depth + 1)
                } else {
                    total++
                }
            }
            return total
        }
        return count(rootDoc, 0)
    }

    fun listFiles(relativePath: String): List<FileEntry> {
        val dir = resolve(relativePath) ?: return emptyList()
        if (!dir.isDirectory) return emptyList()
        val prefix = sanitizePath(relativePath).joinToString("/")
        return dir.listFiles().mapNotNull { file ->
            val name = file.name ?: return@mapNotNull null
            val childPath = if (prefix.isEmpty()) name else "$prefix/$name"
            FileEntry(
                name = name,
                isDirectory = file.isDirectory,
                size = if (file.isDirectory) 0L else file.length(),
                lastModified = file.lastModified(),
                mimeType = file.type ?: "application/octet-stream",
                path = childPath
            )
        }
    }

    fun createFolder(parentPath: String, name: String): Boolean {
        val cleanName = name.trim().replace("/", "").replace("\\", "")
        if (cleanName.isEmpty() || cleanName == "." || cleanName == "..") return false
        val parent = resolve(parentPath) ?: return false
        if (!parent.isDirectory || parent.findFile(cleanName) != null) return false
        return parent.createDirectory(cleanName) != null
    }

    fun rename(targetPath: String, newName: String): Boolean {
        val cleanName = newName.trim().replace("/", "").replace("\\", "")
        if (cleanName.isEmpty() || cleanName == "." || cleanName == "..") return false
        val doc = resolve(targetPath) ?: return false
        return doc.renameTo(cleanName)
    }

    fun delete(targetPath: String): Boolean {
        if (sanitizePath(targetPath).isEmpty()) return false
        val doc = resolve(targetPath) ?: return false
        return doc.delete()
    }

    fun saveUploadedFile(parentPath: String, fileName: String, mimeType: String, input: InputStream): Boolean {
        val cleanName = fileName.trim().replace("/", "").replace("\\", "")
        if (cleanName.isEmpty()) return false
        val parent = resolve(parentPath) ?: return false
        if (!parent.isDirectory) return false

        val existing = parent.findFile(cleanName)
        val target = existing ?: parent.createFile(mimeType.ifBlank { "application/octet-stream" }, cleanName)
            ?: return false

        return context.contentResolver.openOutputStream(target.uri, "wt")?.use { out ->
            input.copyTo(out, bufferSize = 64 * 1024)
            true
        } ?: false
    }

    fun openInputStream(targetPath: String): Pair<DocumentFile, InputStream>? {
        val doc = resolve(targetPath) ?: return null
        if (doc.isDirectory) return null
        val stream = context.contentResolver.openInputStream(doc.uri) ?: return null
        return doc to stream
    }
}