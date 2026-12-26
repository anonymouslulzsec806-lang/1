package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface BridgeDao {
    @Query("SELECT * FROM clipboard_items ORDER BY createdAt DESC")
    fun observeClipboardItems(): Flow<List<ClipboardItemEntity>>

    @Query("SELECT * FROM clipboard_items ORDER BY createdAt DESC LIMIT 50")
    suspend fun getClipboardItemsOnce(): List<ClipboardItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertClipboardItem(item: ClipboardItemEntity): Long

    @Query("DELETE FROM clipboard_items WHERE id = :id")
    suspend fun deleteClipboardItem(id: Long)

    @Query("SELECT * FROM quick_contacts ORDER BY name ASC")
    fun observeQuickContacts(): Flow<List<QuickContactEntity>>

    @Query("SELECT * FROM quick_contacts ORDER BY name ASC")
    suspend fun getQuickContactsOnce(): List<QuickContactEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQuickContact(contact: QuickContactEntity): Long

    @Query("DELETE FROM quick_contacts WHERE id = :id")
    suspend fun deleteQuickContact(id: Long)

    @Query("SELECT * FROM pending_actions ORDER BY createdAt DESC")
    fun observePendingActions(): Flow<List<PendingActionEntity>>

    @Query("SELECT * FROM pending_actions ORDER BY createdAt DESC LIMIT 40")
    suspend fun getPendingActionsOnce(): List<PendingActionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPendingAction(action: PendingActionEntity): Long

    @Query("UPDATE pending_actions SET status = :status WHERE id = :id")
    suspend fun updateActionStatus(id: Long, status: String)

    @Query("DELETE FROM pending_actions WHERE id = :id")
    suspend fun deletePendingAction(id: Long)

    @Query("SELECT * FROM shared_files ORDER BY addedAt DESC")
    fun observeSharedFiles(): Flow<List<SharedFileEntity>>

    @Query("SELECT * FROM shared_files ORDER BY addedAt DESC")
    suspend fun getSharedFilesOnce(): List<SharedFileEntity>

    @Query("SELECT * FROM shared_files WHERE id = :id LIMIT 1")
    suspend fun getSharedFileById(id: Long): SharedFileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSharedFile(file: SharedFileEntity): Long

    @Query("DELETE FROM shared_files WHERE id = :id")
    suspend fun deleteSharedFile(id: Long)
}
