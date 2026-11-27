package com.example.data.model

enum class EmailCategory(val label: String) {
    ALL("All"),
    SPAM("Spam"),
    PROMOTIONS("Promotions"),
    NEWSLETTERS("Newsletters"),
    LARGE_ATTACHMENTS("Large Attachments"),
    OLD_UNREAD("Old Unread")
}

data class EmailItem(
    val id: String,
    val threadId: String,
    val senderName: String,
    val senderEmail: String,
    val subject: String,
    val snippet: String,
    val dateLabel: String,
    val timestampMs: Long,
    val sizeEstimateBytes: Long,
    val category: EmailCategory,
    val isUnread: Boolean,
    val unsubscribeUrl: String? = null
)

data class SenderEmailGroup(
    val senderEmail: String,
    val senderName: String,
    val messages: List<EmailItem>,
    val totalSizeBytes: Long,
    val primaryCategory: EmailCategory,
    val unsubscribeUrl: String?
)

data class GmailAccountState(
    val isConnected: Boolean = false,
    val emailAddress: String = "",
    val isOAuthClientConfigured: Boolean = false,
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)
