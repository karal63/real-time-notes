package com.example.real_time_notes

import com.google.firebase.firestore.DocumentSnapshot

data class Note(
    val id: String,
    val title: String,
    val description: String,
    val isPublic: Boolean,
    val ownerId: String
) {
    fun isOwnedBy(userId: String?): Boolean = userId != null && ownerId == userId

    companion object {
        fun fromSnapshot(document: DocumentSnapshot) = Note(
            id = document.id,
            title = document.getString("title").orEmpty(),
            description = document.getString("description").orEmpty(),
            isPublic = document.getBoolean("isPublic") ?: false,
            ownerId = document.getString("ownerId").orEmpty()
        )
    }
}
