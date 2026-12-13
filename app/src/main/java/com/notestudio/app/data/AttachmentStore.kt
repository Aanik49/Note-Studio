package com.notestudio.app.data

import com.notestudio.app.security.Crypto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.GeneralSecurityException
import java.util.UUID

/** Marks a file whose bytes are encrypted, so the name alone says how to read it. */
private const val SEALED = ".enc"

/**
 * Attachment files in app-private storage. The database keeps only their names, so a backup can move them.
 * Files of private notes are encrypted and are only ever decrypted into memory.
 */
class AttachmentStore(private val dir: File, private val crypto: Crypto) {
    fun file(name: String) = File(dir, name)

    fun newFile(extension: String): File {
        dir.mkdirs()
        return file("${UUID.randomUUID()}.$extension")
    }

    /** Copies a picked file in, so no lasting permission on the source is needed. Null when it cannot be read. */
    suspend fun import(extension: String, open: () -> InputStream?): File? = withContext(Dispatchers.IO) {
        val target = newFile(extension)
        try {
            open()?.use { input -> target.outputStream().use(input::copyTo) } ?: return@withContext null
            target
        } catch (e: IOException) {
            target.delete()
            null
        } catch (e: SecurityException) {
            target.delete()
            null
        }
    }

    /** Stores [bytes] under a new name and returns it. */
    suspend fun put(bytes: ByteArray, extension: String, sealed: Boolean): String = withContext(Dispatchers.IO) {
        val target = newFile(if (sealed) extension + SEALED else extension)
        target.writeBytes(if (sealed) crypto.encrypt(bytes) else bytes)
        target.name
    }

    /** The plain contents, or null when the file is missing or cannot be decrypted. */
    suspend fun bytes(name: String): ByteArray? = withContext(Dispatchers.IO) {
        try {
            val raw = file(name).takeIf { it.isFile }?.readBytes()
            if (raw != null && name.endsWith(SEALED)) crypto.decrypt(raw) else raw
        } catch (e: IOException) {
            null
        } catch (e: GeneralSecurityException) {
            null
        }
    }

    /**
     * An encrypted or plain copy of [name] under a new name. The original stays until the database points
     * at the copy. A missing file keeps its name.
     */
    suspend fun sealedCopy(name: String, sealed: Boolean): String {
        val bytes = bytes(name) ?: return name
        return put(bytes, name.removeSuffix(SEALED).substringAfterLast('.'), sealed)
    }

    /** A new name for the same stored bytes, or null when the original is missing. */
    suspend fun copy(name: String): String? = import(name.substringAfter('.')) {
        file(name).takeIf { it.isFile }?.inputStream()
    }?.name

    fun delete(names: Iterable<String>) = names.forEach { file(it).delete() }
}
