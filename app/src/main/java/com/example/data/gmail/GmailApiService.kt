package com.example.data.gmail

import com.squareup.moshi.JsonClass
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

@JsonClass(generateAdapter = true)
data class GmailProfileResponse(
    val emailAddress: String? = null,
    val messagesTotal: Int? = null
)

@JsonClass(generateAdapter = true)
data class GmailMessageRef(
    val id: String,
    val threadId: String? = null
)

@JsonClass(generateAdapter = true)
data class GmailMessagesListResponse(
    val messages: List<GmailMessageRef>? = null,
    val nextPageToken: String? = null
)

@JsonClass(generateAdapter = true)
data class GmailHeaderDto(
    val name: String? = null,
    val value: String? = null
)

@JsonClass(generateAdapter = true)
data class GmailPayloadDto(
    val headers: List<GmailHeaderDto>? = null
)

@JsonClass(generateAdapter = true)
data class GmailMessageDetailResponse(
    val id: String,
    val threadId: String? = null,
    val labelIds: List<String>? = null,
    val snippet: String? = null,
    val sizeEstimate: Long? = null,
    val internalDate: String? = null,
    val payload: GmailPayloadDto? = null
)

@JsonClass(generateAdapter = true)
data class GmailModifyRequest(
    val removeLabelIds: List<String> = emptyList(),
    val addLabelIds: List<String> = emptyList()
)

@JsonClass(generateAdapter = true)
data class OAuthTokenResponse(
    val access_token: String? = null,
    val expires_in: Long? = null,
    val token_type: String? = null,
    val scope: String? = null
)

interface GmailApiService {
    @GET("gmail/v1/users/me/profile")
    suspend fun getProfile(
        @Header("Authorization") bearer: String
    ): Response<GmailProfileResponse>

    @GET("gmail/v1/users/me/messages")
    suspend fun listMessages(
        @Header("Authorization") bearer: String,
        @Query("q") query: String,
        @Query("maxResults") maxResults: Int = 25
    ): Response<GmailMessagesListResponse>

    @GET("gmail/v1/users/me/messages/{id}")
    suspend fun getMessageMetadata(
        @Header("Authorization") bearer: String,
        @Path("id") messageId: String,
        @Query("format") format: String = "metadata",
        @Query("metadataHeaders") headers: List<String> = listOf("From", "Subject", "Date", "List-Unsubscribe")
    ): Response<GmailMessageDetailResponse>

    @POST("gmail/v1/users/me/messages/{id}/modify")
    suspend fun modifyMessage(
        @Header("Authorization") bearer: String,
        @Path("id") messageId: String,
        @Body body: GmailModifyRequest
    ): Response<GmailMessageDetailResponse>

    @POST("gmail/v1/users/me/messages/{id}/trash")
    suspend fun trashMessage(
        @Header("Authorization") bearer: String,
        @Path("id") messageId: String
    ): Response<GmailMessageDetailResponse>
}

interface GoogleOAuthService {
    @FormUrlEncoded
    @POST("token")
    suspend fun exchangeAuthCode(
        @Field("code") code: String,
        @Field("client_id") clientId: String,
        @Field("redirect_uri") redirectUri: String,
        @Field("code_verifier") codeVerifier: String,
        @Field("grant_type") grantType: String = "authorization_code"
    ): Response<OAuthTokenResponse>

    @FormUrlEncoded
    @POST("revoke")
    suspend fun revokeToken(
        @Field("token") token: String
    ): Response<Unit>
}
