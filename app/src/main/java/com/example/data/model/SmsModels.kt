package com.example.data.model

enum class SmsCategory(val label: String, val isProtected: Boolean) {
    OTP("OTP & Verification", true),
    TRANSACTION("Banking & Transactions", true),
    PERSONAL("Personal Messages", true),
    PROMOTIONAL("Promotional & Offers", false)
}

data class SmsMessagePreview(
    val id: String,
    val sender: String,
    val body: String,
    val timestampMs: Long,
    val category: SmsCategory
)
