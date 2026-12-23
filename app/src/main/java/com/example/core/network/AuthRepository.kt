package com.example.core.network

import com.example.core.database.AccountEntity
import com.example.core.security.TokenVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Репозиторий авторизации:
 * 1) Офлайн-аккаунты с детерминированным UUIDv3 (OfflinePlayer:<nick>).
 * 2) Microsoft OAuth 2.0 Device Code -> Xbox Live -> XSTS -> Minecraft Profile API.
 * 3) Ely.by / authlib-injector с хранением токена в Android Keystore (TokenVault).
 */
class AuthRepository(private val tokenVault: TokenVault) {

    fun createOfflineAccount(username: String, skinVariant: String = "STEVE"): AccountEntity {
        val cleanName = username.trim().replace(Regex("[^A-Za-z0-9_]"), "").take(16)
            .ifBlank { "MonolithPlayer" }
        val uuid = UUID.nameUUIDFromBytes("OfflinePlayer:$cleanName".toByteArray(Charsets.UTF_8)).toString()
        return AccountEntity(
            id = "offline_${UUID.randomUUID()}",
            username = cleanName,
            uuid = uuid,
            accountType = "OFFLINE",
            skinVariant = skinVariant,
            isActive = true
        )
    }

    suspend fun requestMicrosoftDeviceCode(
        clientId: String = DEFAULT_MS_CLIENT_ID
    ): Result<DeviceCodeResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val form = FormBody.Builder()
                .add("client_id", clientId)
                .add("scope", "XboxLive.signin offline_access")
                .build()
            val req = Request.Builder()
                .url("https://login.microsoftonline.com/consumers/oauth2/v2.0/devicecode")
                .post(form)
                .build()
            NetworkModule.okHttpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IllegalStateException("Microsoft OAuth HTTP ${resp.code}: $raw")
                NetworkModule.moshi.adapter(DeviceCodeResponse::class.java).fromJson(raw)
                    ?: throw IllegalStateException("Не удалось разобрать ответ Device Code")
            }
        }
    }

    suspend fun authenticateMicrosoftToken(msAccessToken: String): Result<AccountEntity> =
        withContext(Dispatchers.IO) {
            runCatching {
                val jsonMedia = "application/json".toMediaType()
                // Шаг 1: Xbox Live (XBL)
                val xblPayload = JSONObject()
                    .put(
                        "Properties",
                        JSONObject()
                            .put("AuthMethod", "RPS")
                            .put("SiteName", "user.auth.xboxlive.com")
                            .put("RpsTicket", "d=$msAccessToken")
                    )
                    .put("RelyingParty", "http://auth.xboxlive.com")
                    .put("TokenType", "JWT")
                val xblJson = postJson("https://user.auth.xboxlive.com/user/authenticate", xblPayload, jsonMedia)
                val xblToken = xblJson.getString("Token")
                val userHash = xblJson.getJSONObject("DisplayClaims")
                    .getJSONArray("xui").getJSONObject(0).getString("uhs")

                // Шаг 2: XSTS
                val xstsPayload = JSONObject()
                    .put(
                        "Properties",
                        JSONObject()
                            .put("SandboxId", "RETAIL")
                            .put("UserTokens", JSONArray().put(xblToken))
                    )
                    .put("RelyingParty", "rp://api.minecraftservices.com/")
                    .put("TokenType", "JWT")
                val xstsJson = postJson("https://xsts.auth.xboxlive.com/xsts/authorize", xstsPayload, jsonMedia)
                val xstsToken = xstsJson.getString("Token")

                // Шаг 3: Minecraft Services Token
                val mcPayload = JSONObject()
                    .put("identityToken", "XBL3.0 x=$userHash;$xstsToken")
                val mcAuthJson = postJson(
                    "https://api.minecraftservices.com/authentication/login_with_xbox",
                    mcPayload,
                    jsonMedia
                )
                val mcAccessToken = mcAuthJson.getString("access_token")
                val expiresIn = mcAuthJson.optLong("expires_in", 86400L)

                // Шаг 4: Minecraft Profile
                val profileReq = Request.Builder()
                    .url("https://api.minecraftservices.com/minecraft/profile")
                    .header("Authorization", "Bearer $mcAccessToken")
                    .build()
                val profile = NetworkModule.okHttpClient.newCall(profileReq).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) throw IllegalStateException("Minecraft Profile HTTP ${resp.code}")
                    NetworkModule.moshi.adapter(MinecraftProfileResponse::class.java).fromJson(raw)
                        ?: throw IllegalStateException("Профиль Minecraft не найден")
                }

                val tokenAlias = "ms_token_${profile.id}"
                tokenVault.storeToken(tokenAlias, mcAccessToken)
                AccountEntity(
                    id = "ms_${profile.id}",
                    username = profile.name,
                    uuid = formatUuid(profile.id),
                    accountType = "MICROSOFT",
                    skinVariant = if (profile.skins.firstOrNull()?.variant == "SLIM") "ALEX" else "STEVE",
                    skinUrl = profile.skins.firstOrNull { it.state == "ACTIVE" }?.url.orEmpty(),
                    capeUrl = profile.capes.firstOrNull { it.state == "ACTIVE" }?.url.orEmpty(),
                    tokenKeyAlias = tokenAlias,
                    isActive = true,
                    expiresAt = System.currentTimeMillis() + expiresIn * 1000L
                )
            }
        }

    suspend fun authenticateElyBy(
        emailOrNick: String,
        password: String,
        authServerBaseUrl: String = "https://authserver.ely.by/auth"
    ): Result<AccountEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JSONObject()
                .put("agent", JSONObject().put("name", "Minecraft").put("version", 1))
                .put("username", emailOrNick.trim())
                .put("password", password)
                .put("requestUser", true)
            val json = postJson(
                "${authServerBaseUrl.trimEnd('/')}/authenticate",
                payload,
                "application/json".toMediaType()
            )
            val accessToken = json.getString("accessToken")
            val selectedProfile = json.getJSONObject("selectedProfile")
            val rawId = selectedProfile.getString("id")
            val name = selectedProfile.getString("name")
            val tokenAlias = "ely_token_$rawId"
            tokenVault.storeToken(tokenAlias, accessToken)

            AccountEntity(
                id = "ely_$rawId",
                username = name,
                uuid = formatUuid(rawId),
                accountType = "ELYBY",
                authServerUrl = authServerBaseUrl,
                tokenKeyAlias = tokenAlias,
                isActive = true
            )
        }
    }

    private fun postJson(url: String, payload: JSONObject, mediaType: okhttp3.MediaType): JSONObject {
        val req = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(mediaType))
            .build()
        return NetworkModule.okHttpClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP ${resp.code} ($url): ${raw.take(200)}")
            }
            JSONObject(raw)
        }
    }

    private fun formatUuid(raw: String): String {
        val clean = raw.replace("-", "")
        if (clean.length != 32) return raw
        return "${clean.substring(0, 8)}-${clean.substring(8, 12)}-${clean.substring(12, 16)}-${clean.substring(16, 20)}-${clean.substring(20)}"
    }

    companion object {
        // Стандартный публичный OAuth Client ID для настольных/мобильных лаунчеров (пользователь может переопределить)
        const val DEFAULT_MS_CLIENT_ID = "00000000402b5328"
    }
}
