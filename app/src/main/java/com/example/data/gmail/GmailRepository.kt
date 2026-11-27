package com.example.data.gmail

import android.net.Uri
import android.util.Base64
import com.example.BuildConfig
import com.example.data.local.UserPreferencesRepository
import com.example.data.model.EmailCategory
import com.example.data.model.EmailItem
import com.example.data.model.SenderEmailGroup
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

class GmailRepository(
    private val preferencesRepository: UserPreferencesRepository
) {
    companion object {
        const val REDIRECT_URI = "com.aistudio.smartaicleaner.vktmrx://oauth2redirect"
        // Minimum scope needed for reading metadata, archiving (modify labels), and moving to Trash
        const val GMAIL_SCOPE = "https://www.googleapis.com/auth/gmail.modify"
    }

    private var pendingCodeVerifier: String? = null

    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val okHttp = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private val gmailApi: GmailApiService = Retrofit.Builder()
        .baseUrl("https://gmail.googleapis.com/")
        .client(okHttp)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(GmailApiService::class.java)

    private val oauthApi: GoogleOAuthService = Retrofit.Builder()
        .baseUrl("https://oauth2.googleapis.com/")
        .client(okHttp)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(GoogleOAuthService::class.java)

    fun getConfiguredClientId(): String {
        val raw = runCatching { BuildConfig.GMAIL_OAUTH_CLIENT_ID }.getOrDefault("").trim()
        return if (raw.equals("YOUR_GMAIL_OAUTH_CLIENT_ID", ignoreCase = true)) "" else raw
    }

    fun isOAuthConfigured(): Boolean = getConfiguredClientId().isNotBlank()

    fun buildAuthorizationUri(): Uri? {
        val clientId = getConfiguredClientId()
        if (clientId.isBlank()) return null

        val verifier = generateCodeVerifier()
        pendingCodeVerifier = verifier
        val challenge = generateCodeChallenge(verifier)

        return Uri.parse("https://accounts.google.com/o/oauth2/v2/auth").buildUpon()
            .appendQueryParameter("client_id", clientId)
            .appendQueryParameter("redirect_uri", REDIRECT_URI)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("scope", GMAIL_SCOPE)
            .appendQueryParameter("code_challenge", challenge)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("access_type", "online")
            .appendQueryParameter("prompt", "consent")
            .build()
    }

    suspend fun handleOAuthRedirect(callbackUri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val error = callbackUri.getQueryParameter("error")
            if (!error.isNullOrBlank()) {
                throw IllegalStateException("Google authorization canceled or denied: $error")
            }
            val code = callbackUri.getQueryParameter("code")
                ?: throw IllegalStateException("Missing authorization code in redirect")
            val verifier = pendingCodeVerifier
                ?: throw IllegalStateException("PKCE session expired. Please tap Connect Gmail again.")
            val clientId = getConfiguredClientId()
            if (clientId.isBlank()) {
                throw IllegalStateException("GMAIL_OAUTH_CLIENT_ID is not configured")
            }

            val tokenResp = oauthApi.exchangeAuthCode(
                code = code,
                clientId = clientId,
                redirectUri = REDIRECT_URI,
                codeVerifier = verifier
            )
            val accessToken = tokenResp.body()?.access_token
                ?: throw IllegalStateException("OAuth token exchange failed (${tokenResp.code()})")

            val profileResp = gmailApi.getProfile("Bearer $accessToken")
            val email = profileResp.body()?.emailAddress ?: "Connected Gmail"
            preferencesRepository.saveGmailSession(accessToken, email)
            pendingCodeVerifier = null
            email
        }
    }

    suspend fun fetchCleanupEmails(accessToken: String): Result<List<EmailItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val bearer = "Bearer $accessToken"
            val queries = listOf(
                EmailCategory.SPAM to "in:spam",
                EmailCategory.PROMOTIONS to "category:promotions",
                EmailCategory.NEWSLETTERS to "unsubscribe",
                EmailCategory.LARGE_ATTACHMENTS to "has:attachment larger:5M",
                EmailCategory.OLD_UNREAD to "is:unread older_than:30d"
            )

            val seenIds = mutableSetOf<String>()
            val items = mutableListOf<EmailItem>()
            val dateFmt = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())

            for ((category, query) in queries) {
                val listResp = gmailApi.listMessages(bearer, query, maxResults = 15)
                if (!listResp.isSuccessful) {
                    if (listResp.code() == 401) {
                        throw IllegalStateException("Gmail session expired. Please reconnect your account.")
                    }
                    continue
                }
                val refs = listResp.body()?.messages.orEmpty()
                for (ref in refs) {
                    if (!seenIds.add(ref.id)) continue
                    val detail = gmailApi.getMessageMetadata(bearer, ref.id).body() ?: continue
                    val headers = detail.payload?.headers.orEmpty()
                    val fromRaw = headers.firstOrNull { it.name.equals("From", ignoreCase = true) }?.value.orEmpty()
                    val subject = headers.firstOrNull { it.name.equals("Subject", ignoreCase = true) }?.value
                        ?.ifBlank { "(No Subject)" } ?: "(No Subject)"
                    val unsubHeader = headers.firstOrNull {
                        it.name.equals("List-Unsubscribe", ignoreCase = true)
                    }?.value

                    val (senderName, senderEmail) = parseFromHeader(fromRaw)
                    val ts = detail.internalDate?.toLongOrNull() ?: System.currentTimeMillis()
                    val isUnread = detail.labelIds?.contains("UNREAD") == true

                    items.add(
                        EmailItem(
                            id = detail.id,
                            threadId = detail.threadId.orEmpty(),
                            senderName = senderName,
                            senderEmail = senderEmail,
                            subject = subject,
                            snippet = detail.snippet.orEmpty(),
                            dateLabel = dateFmt.format(Date(ts)),
                            timestampMs = ts,
                            sizeEstimateBytes = detail.sizeEstimate ?: 0L,
                            category = category,
                            isUnread = isUnread,
                            unsubscribeUrl = extractHttpUrl(unsubHeader)
                        )
                    )
                }
            }
            items.sortedByDescending { it.sizeEstimateBytes }
        }
    }

    fun groupBySender(items: List<EmailItem>): List<SenderEmailGroup> {
        return items.groupBy { it.senderEmail.lowercase() }
            .map { (_, list) ->
                val first = list.first()
                SenderEmailGroup(
                    senderEmail = first.senderEmail,
                    senderName = first.senderName,
                    messages = list.sortedByDescending { it.timestampMs },
                    totalSizeBytes = list.sumOf { it.sizeEstimateBytes },
                    primaryCategory = first.category,
                    unsubscribeUrl = list.firstNotNullOfOrNull { it.unsubscribeUrl }
                )
            }
            .sortedByDescending { it.totalSizeBytes }
    }

    suspend fun archiveMessages(accessToken: String, messageIds: List<String>): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                val bearer = "Bearer $accessToken"
                var success = 0
                for (id in messageIds) {
                    val resp = gmailApi.modifyMessage(
                        bearer = bearer,
                        messageId = id,
                        body = GmailModifyRequest(removeLabelIds = listOf("INBOX"))
                    )
                    if (resp.isSuccessful) success++
                }
                success
            }
        }

    suspend fun trashMessages(accessToken: String, messageIds: List<String>): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                val bearer = "Bearer $accessToken"
                var success = 0
                for (id in messageIds) {
                    val resp = gmailApi.trashMessage(bearer, id)
                    if (resp.isSuccessful) success++
                }
                success
            }
        }

    suspend fun disconnectAccount(accessToken: String) = withContext(Dispatchers.IO) {
        if (accessToken.isNotBlank()) {
            runCatching { oauthApi.revokeToken(accessToken) }
        }
        preferencesRepository.clearGmailSession()
    }

    private fun parseFromHeader(raw: String): Pair<String, String> {
        val emailMatch = Regex("<([^>]+)>").find(raw)
        val email = emailMatch?.groupValues?.getOrNull(1)?.trim() ?: raw.trim().ifBlank { "unknown@sender" }
        val name = raw.substringBefore("<").trim().trim('"').ifBlank { email.substringBefore("@") }
        return name to email
    }

    private fun extractHttpUrl(headerValue: String?): String? {
        if (headerValue.isNullOrBlank()) return null
        val match = Regex("https?://[^>,\\s]+").find(headerValue)
        return match?.value
    }

    private fun generateCodeVerifier(): String {
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    private fun generateCodeChallenge(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        return Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }
}
