package com.example.data.model

data class DeviceContact(
    val contactId: Long,
    val rawContactId: Long,
    val displayName: String,
    val phoneNumbers: List<String>,
    val emails: List<String>,
    val note: String = "",
    val organization: String = ""
)

enum class DuplicateContactReason {
    SAME_PHONE,
    SAME_EMAIL,
    SAME_NAME
}

data class DuplicateContactGroup(
    val groupId: String,
    val reason: DuplicateContactReason,
    val matchKey: String,
    val contacts: List<DeviceContact>,
    val primaryContactId: Long
)

data class ContactBackupSummary(
    val id: Long,
    val createdAt: Long,
    val contactCount: Int,
    val description: String,
    val payloadJson: String
)
