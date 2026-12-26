package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "clipboard_items")
data class ClipboardItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val content: String,
    val label: String,
    val sourceDevice: String,
    val isUrl: Boolean,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "quick_contacts")
data class QuickContactEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val phoneNumber: String,
    val tag: String = "Personal",
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "pending_actions")
data class PendingActionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val actionType: String, // "DIAL", "SMS", "OPEN_URL"
    val target: String,
    val messageBody: String = "",
    val requestedBy: String = "Computer Console",
    val status: String = "PENDING", // "PENDING", "DONE"
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "shared_files")
data class SharedFileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val localPath: String,
    val addedAt: Long = System.currentTimeMillis(),
)
