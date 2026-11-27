package com.example.ui.navigation

object NavRoutes {
    const val HOME = "home"
    const val CLEAN = "clean"
    const val PHOTOS = "photos"
    const val FILES = "files"
    const val SETTINGS = "settings"

    // Dedicated sub-destinations
    const val CONTACTS = "contacts"
    const val GMAIL = "gmail"
    const val SMS = "sms"
    const val RECYCLE_BIN = "recycle_bin"
    const val PRIVACY = "privacy"
    const val PREMIUM = "premium"
    const val CATEGORY_DETAIL = "category_detail/{category}"

    fun categoryDetail(categoryName: String) = "category_detail/$categoryName"
}
