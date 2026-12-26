package com.example.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class BridgeRepository(
    private val context: Context,
    private val dao: BridgeDao,
) {
    val clipboardItems: Flow<List<ClipboardItemEntity>> = dao.observeClipboardItems()
    val quickContacts: Flow<List<QuickContactEntity>> = dao.observeQuickContacts()
    val pendingActions: Flow<List<PendingActionEntity>> = dao.observePendingActions()
    val sharedFiles: Flow<List<SharedFileEntity>> = dao.observeSharedFiles()

    suspend fun getClipboardItemsSnapshot(): List<ClipboardItemEntity> = dao.getClipboardItemsOnce()
    suspend fun getQuickContactsSnapshot(): List<QuickContactEntity> = dao.getQuickContactsOnce()
    suspend fun getPendingActionsSnapshot(): List<PendingActionEntity> = dao.getPendingActionsOnce()
    suspend fun getSharedFilesSnapshot(): List<SharedFileEntity> = dao.getSharedFilesOnce()
    suspend fun getSharedFileById(id: Long): SharedFileEntity? = dao.getSharedFileById(id)

    suspend fun addClipboardOrNote(
        content: String,
        label: String,
        sourceDevice: String,
    ): Long {
        val trimmed = content.trim()
        val looksLikeUrl = trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        return dao.insertClipboardItem(
            ClipboardItemEntity(
                content = trimmed,
                label = label.trim().ifBlank { if (looksLikeUrl) "Link" else "Clip" },
                sourceDevice = sourceDevice,
                isUrl = looksLikeUrl,
            )
        )
    }

    suspend fun deleteClipboardItem(id: Long) = dao.deleteClipboardItem(id)

    suspend fun addQuickContact(name: String, phoneNumber: String, tag: String): Long {
        return dao.insertQuickContact(
            QuickContactEntity(
                name = name.trim(),
                phoneNumber = phoneNumber.trim(),
                tag = tag.trim().ifBlank { "Personal" },
            )
        )
    }

    suspend fun deleteQuickContact(id: Long) = dao.deleteQuickContact(id)

    suspend fun queueRemoteAction(
        actionType: String,
        target: String,
        messageBody: String = "",
        requestedBy: String = "Computer Console",
    ): Long {
        return dao.insertPendingAction(
            PendingActionEntity(
                actionType = actionType,
                target = target.trim(),
                messageBody = messageBody.trim(),
                requestedBy = requestedBy,
            )
        )
    }

    suspend fun markActionDone(id: Long) = dao.updateActionStatus(id, "DONE")

    suspend fun deleteAction(id: Long) = dao.deletePendingAction(id)

    suspend fun stageSharedUri(uri: Uri): Result<SharedFileEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            var displayName = "shared_${System.currentTimeMillis()}"
            var sizeBytes = 0L
            resolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (cursor.moveToFirst()) {
                    if (nameIdx >= 0) {
                        cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                    }
                    if (sizeIdx >= 0) {
                        sizeBytes = cursor.getLong(sizeIdx)
                    }
                }
            }
            val mimeType = resolver.getType(uri) ?: "application/octet-stream"
            val dropDir = File(context.filesDir, "shared_drop").apply { mkdirs() }
            val safeName = displayName.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val targetFile = File(dropDir, "${UUID.randomUUID().toString().take(8)}_$safeName")
            resolver.openInputStream(uri)?.use { input ->
                targetFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: error("Unable to read selected file")

            val actualSize = if (sizeBytes > 0) sizeBytes else targetFile.length()
            val entity = SharedFileEntity(
                displayName = displayName,
                mimeType = mimeType,
                sizeBytes = actualSize,
                localPath = targetFile.absolutePath,
            )
            val insertedId = dao.insertSharedFile(entity)
            entity.copy(id = insertedId)
        }
    }

    suspend fun deleteSharedFile(file: SharedFileEntity) = withContext(Dispatchers.IO) {
        runCatching { File(file.localPath).delete() }
        dao.deleteSharedFile(file.id)
    }
}
