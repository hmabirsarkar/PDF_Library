package com.example.domain.model

/**
 * Domain model representing a hierarchical folder in the PDF library.
 */
data class Folder(
    val id: String,
    val name: String,
    val parentId: String?,
    val isPersonalCategory: Boolean = false,
    val createdAt: Long
) {
    companion object {
        const val PERSONAL_DOCUMENTS_FOLDER_ID = "folder_personal_documents"
    }
}
