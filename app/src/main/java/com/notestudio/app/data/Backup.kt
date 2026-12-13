package com.notestudio.app.data

import com.notestudio.app.data.db.AttachmentEntity
import com.notestudio.app.data.db.ChecklistItemEntity
import com.notestudio.app.data.db.FolderEntity
import com.notestudio.app.data.db.NoteEntity
import com.notestudio.app.domain.AttachmentKind
import com.notestudio.app.domain.ChecklistSort
import com.notestudio.app.domain.NoteType
import com.notestudio.app.security.Crypto
import com.notestudio.app.security.KDF_ITERATIONS
import com.notestudio.app.security.passwordKey
import com.notestudio.app.security.randomBytes
import com.notestudio.app.security.sha256
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.security.GeneralSecurityException
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

private const val FORMAT = "notestudio-backup"
private const val VERSION = 1
private const val MANIFEST = "manifest.json"
private const val DATA = "data.json"
private const val FILES = "files/"

/** Limits on what one entry may unpack to, so a hostile file cannot exhaust memory. */
private const val MAX_TEXT = 50 * 1024 * 1024
// shortcut: each attachment is held whole in memory; stream in chunks if long recordings fail.
private const val MAX_FILE = 200 * 1024 * 1024

/** The message is meant for the user. */
class BackupException(message: String) : Exception(message)

/**
 * The backup file, a ZIP. The layout is documented in docs/BACKUP_FORMAT.md; change [VERSION] with it.
 * With a password every entry but the manifest is AES-256-GCM encrypted.
 */
object Backup {
    /** A password is required when the snapshot holds private notes. */
    suspend fun write(snapshot: Snapshot, out: OutputStream, password: String?, iterations: Int = KDF_ITERATIONS) =
        withContext(Dispatchers.IO) {
            require(password != null || snapshot.notes.none { it.note.isLocked }) { "Private notes need a password" }
            val salt = randomBytes(16)
            val crypto = password?.let {
                val key = passwordKey(it, salt, iterations)
                Crypto { key }
            }
            ZipOutputStream(out).use { zip ->
                // Each entry is bound to its name, so entries cannot be swapped around.
                fun entry(name: String, plain: ByteArray) {
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(crypto?.encrypt(plain, name) ?: plain)
                    zip.closeEntry()
                }

                val hashes = mutableMapOf<String, String>()
                for (attachment in snapshot.notes.flatMap { it.attachments }) {
                    val bytes = attachment.bytes()
                    hashes[attachment.entity.id] = sha256(bytes)
                    entry(FILES + attachment.entity.id, bytes)
                }
                val data = toJson(snapshot, hashes).toString().toByteArray()
                entry(DATA, data)
                val manifest = JSONObject()
                    .put("format", FORMAT)
                    .put("version", VERSION)
                    .put("encrypted", crypto != null)
                    .put("dataSha256", sha256(data))
                if (crypto != null) {
                    manifest.put("salt", Base64.getEncoder().encodeToString(salt)).put("iterations", iterations)
                }
                zip.putNextEntry(ZipEntry(MANIFEST))
                zip.write(manifest.toString().toByteArray())
                zip.closeEntry()
            }
        }

    suspend fun isEncrypted(file: File): Boolean = open(file) { zip -> manifest(zip).getBoolean("encrypted") }

    /**
     * Checks the whole backup, every attachment included, and only then hands it to [use]. So a damaged
     * file or wrong password changes nothing.
     */
    suspend fun <T> read(file: File, password: String?, use: suspend (Snapshot) -> T): T = open(file) { zip ->
        val manifest = manifest(zip)
        val crypto = if (!manifest.getBoolean("encrypted")) {
            null
        } else {
            val iterations = manifest.getInt("iterations")
            if (password == null) throw BackupException("This backup needs its password")
            if (iterations !in 1..2_000_000) throw damaged()
            val key = passwordKey(password, Base64.getDecoder().decode(manifest.getString("salt")), iterations)
            Crypto { key }
        }

        fun entry(name: String, limit: Int): ByteArray {
            val stored = bytes(zip, name, limit)
            return try {
                crypto?.decrypt(stored, name) ?: stored
            } catch (e: GeneralSecurityException) {
                throw BackupException("Wrong password, or the backup is damaged")
            }
        }

        val data = entry(DATA, MAX_TEXT)
        if (sha256(data) != manifest.getString("dataSha256")) throw damaged()
        val json = JSONObject(String(data))
        val snapshot = fromJson(json) { id, expected ->
            val bytes = entry(FILES + id, MAX_FILE)
            if (sha256(bytes) != expected) throw damaged()
            bytes
        }
        for (attachment in snapshot.notes.flatMap { it.attachments }) attachment.bytes()
        use(snapshot)
    }

    private fun damaged() = BackupException("The backup is damaged")

    private suspend fun <T> open(file: File, block: suspend (ZipFile) -> T): T = withContext(Dispatchers.IO) {
        try {
            ZipFile(file).use { block(it) }
        } catch (e: ZipException) {
            throw BackupException("This is not a Note Studio backup")
        } catch (e: JSONException) {
            throw damaged()
        } catch (e: IllegalArgumentException) {
            throw damaged()
        }
    }

    private fun manifest(zip: ZipFile): JSONObject {
        if (zip.getEntry(MANIFEST) == null) throw BackupException("This is not a Note Studio backup")
        val manifest = JSONObject(String(bytes(zip, MANIFEST, MAX_TEXT)))
        if (manifest.optString("format") != FORMAT) throw BackupException("This is not a Note Studio backup")
        if (manifest.getInt("version") > VERSION) throw BackupException("Update Note Studio to restore this backup")
        return manifest
    }

    private fun bytes(zip: ZipFile, name: String, limit: Int): ByteArray {
        val entry = zip.getEntry(name) ?: throw damaged()
        zip.getInputStream(entry).use { input ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) return out.toByteArray()
                // The declared size can lie, so count what actually comes out.
                if (out.size() + count > limit) throw damaged()
                out.write(buffer, 0, count)
            }
        }
    }

    private fun <T> array(items: List<T>, convert: (T) -> Any) = JSONArray().also { list -> items.forEach { list.put(convert(it)) } }

    private fun <T> JSONArray.map(convert: (JSONObject) -> T) = List(length()) { convert(getJSONObject(it)) }

    private fun JSONObject.stringOrNull(name: String) = if (isNull(name)) null else getString(name)

    private fun JSONObject.longOrNull(name: String) = if (isNull(name)) null else getLong(name)

    private fun toJson(snapshot: Snapshot, hashes: Map<String, String>) = JSONObject()
        .put(
            "folders",
            array(snapshot.folders) {
                JSONObject().put("id", it.id).put("name", it.name).put("color", it.colorKey).put("icon", it.icon)
                    .put("createdAt", it.createdAt).put("locked", it.isLocked)
            },
        )
        .put(
            "notes",
            array(snapshot.notes) { saved ->
                val note = saved.note
                JSONObject()
                    .put("id", note.id).put("title", note.title).put("content", note.content)
                    .put("spans", note.contentSpans).put("type", note.type.name).put("color", note.colorKey)
                    .put("pinned", note.isPinned).put("favorite", note.isFavorite).put("archived", note.isArchived)
                    .put("noteDate", note.noteDate).put("createdAt", note.createdAt).put("updatedAt", note.updatedAt)
                    .put("deletedAt", note.deletedAt).put("checklistSort", note.checklistSort.name)
                    .put("folderId", note.folderId).put("locked", note.isLocked)
                    .put("reminderAt", saved.reminderAt).put("reminderDone", saved.reminderDone)
                    .put("tags", JSONArray(saved.tags))
                    .put(
                        "items",
                        array(saved.items) {
                            JSONObject().put("id", it.id).put("text", it.text).put("section", it.isSection)
                                .put("checked", it.isChecked).put("checkedAt", it.checkedAt)
                        },
                    )
                    .put(
                        "attachments",
                        array(saved.attachments) {
                            val json = JSONObject()
                                .put("id", it.entity.id).put("kind", it.entity.kind.name)
                                .put("name", it.entity.displayName).put("position", it.entity.position)
                                .put("createdAt", it.entity.createdAt).put("durationMs", it.durationMs)
                                .put("sha256", hashes.getValue(it.entity.id))
                            it.drawing?.let { drawing ->
                                json.put("strokes", drawing.strokes).put("width", drawing.width).put("height", drawing.height)
                            }
                            json
                        },
                    )
            },
        )

    private fun fromJson(json: JSONObject, file: (id: String, sha256: String) -> ByteArray): Snapshot {
        val folders = json.getJSONArray("folders").map {
            FolderEntity(
                it.getString("id"), it.getString("name"), it.getString("color"), it.getString("icon"),
                it.getLong("createdAt"), it.getBoolean("locked"),
            )
        }
        val notes = json.getJSONArray("notes").map { note ->
            val id = note.getString("id")
            val tags = note.getJSONArray("tags")
            var position = 0
            SavedNote(
                note = NoteEntity(
                    id = id,
                    title = note.getString("title"),
                    content = note.getString("content"),
                    type = NoteType.valueOf(note.getString("type")),
                    colorKey = note.getString("color"),
                    isPinned = note.getBoolean("pinned"),
                    isFavorite = note.getBoolean("favorite"),
                    isArchived = note.getBoolean("archived"),
                    noteDate = note.getLong("noteDate"),
                    createdAt = note.getLong("createdAt"),
                    updatedAt = note.getLong("updatedAt"),
                    deletedAt = note.longOrNull("deletedAt"),
                    contentSpans = note.getString("spans"),
                    checklistSort = ChecklistSort.valueOf(note.getString("checklistSort")),
                    folderId = note.stringOrNull("folderId"),
                    isLocked = note.getBoolean("locked"),
                ),
                items = note.getJSONArray("items").map {
                    ChecklistItemEntity(
                        it.getString("id"), id, it.getString("text"), it.getBoolean("section"),
                        it.getBoolean("checked"), it.longOrNull("checkedAt"), position++,
                    )
                },
                tags = List(tags.length()) { tags.getString(it) },
                reminderAt = note.longOrNull("reminderAt"),
                reminderDone = note.getBoolean("reminderDone"),
                attachments = note.getJSONArray("attachments").map {
                    val attachmentId = it.getString("id")
                    val hash = it.getString("sha256")
                    SavedAttachment(
                        entity = AttachmentEntity(
                            // The file name is chosen when restoring; nothing from the backup names a file.
                            attachmentId, id, AttachmentKind.valueOf(it.getString("kind")), "",
                            it.getString("name"), it.getInt("position"), it.getLong("createdAt"),
                        ),
                        durationMs = it.longOrNull("durationMs"),
                        drawing = it.stringOrNull("strokes")?.let { strokes ->
                            SavedDrawing(strokes, it.getInt("width"), it.getInt("height"))
                        },
                        bytes = { file(attachmentId, hash) },
                    )
                },
            )
        }
        return Snapshot(folders, notes)
    }
}
