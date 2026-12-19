package app.songline.data.spotify

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.util.Base64
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import app.songline.data.settings.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom

const val SPOTIFY_REDIRECT_URI = "songline://callback"
private const val SCOPES = "user-read-private user-read-playback-state user-modify-playback-state"

/**
 * Stores OAuth tokens only (never a Spotify password – login happens in the browser / Spotify app).
 * Uses EncryptedSharedPreferences backed by the Android Keystore.
 */
class TokenStore(context: Context) {
    private val prefs: SharedPreferences = try {
        val key = MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        EncryptedSharedPreferences.create(
            context, "spotify_tokens", key,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    } catch (e: Exception) {
        context.getSharedPreferences("spotify_tokens_fallback", Context.MODE_PRIVATE)
    }

    var accessToken: String?
        get() = prefs.getString("access", null)
        set(v) = prefs.edit().putString("access", v).apply()
    var refreshToken: String?
        get() = prefs.getString("refresh", null)
        set(v) = prefs.edit().putString("refresh", v).apply()
    var expiresAt: Long
        get() = prefs.getLong("expires_at", 0L)
        set(v) = prefs.edit().putLong("expires_at", v).apply()
    var pendingVerifier: String?
        get() = prefs.getString("pkce_verifier", null)
        set(v) = prefs.edit().putString("pkce_verifier", v).apply()
    var pendingState: String?
        get() = prefs.getString("pkce_state", null)
        set(v) = prefs.edit().putString("pkce_state", v).apply()

    fun clear() = prefs.edit().clear().apply()
}

sealed interface TokenResult {
    data class Ok(val token: String) : TokenResult
    object NotLoggedIn : TokenResult
    object NoClientId : TokenResult
    data class Error(val message: String) : TokenResult
}

sealed interface AuthOutcome {
    object Success : AuthOutcome
    data class Failed(val message: String) : AuthOutcome
}

class SpotifyAuth(
    private val http: OkHttpClient,
    private val settings: SettingsRepository,
    private val store: TokenStore,
) {
    private val mutex = Mutex()
    private val _loggedIn = MutableStateFlow(store.refreshToken != null)
    val loggedIn: StateFlow<Boolean> = _loggedIn

    private fun randomUrlSafe(bytes: Int): String {
        val b = ByteArray(bytes)
        SecureRandom().nextBytes(b)
        return Base64.encodeToString(b, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    /** Builds the authorize URL (PKCE). Open it in the browser; Spotify redirects to songline://callback. */
    fun buildAuthorizeUri(clientId: String): Uri {
        val verifier = randomUrlSafe(64)
        val challenge = Base64.encodeToString(
            MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING,
        )
        val state = randomUrlSafe(16)
        store.pendingVerifier = verifier
        store.pendingState = state
        return Uri.Builder()
            .scheme("https").authority("accounts.spotify.com").appendPath("authorize")
            .appendQueryParameter("client_id", clientId)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("redirect_uri", SPOTIFY_REDIRECT_URI)
            .appendQueryParameter("scope", SCOPES)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("code_challenge", challenge)
            .appendQueryParameter("state", state)
            .build()
    }

    suspend fun handleRedirect(uri: Uri): AuthOutcome {
        uri.getQueryParameter("error")?.let { return AuthOutcome.Failed(it) }
        val code = uri.getQueryParameter("code") ?: return AuthOutcome.Failed("no_code")
        val state = uri.getQueryParameter("state")
        if (state == null || state != store.pendingState) return AuthOutcome.Failed("state_mismatch")
        val verifier = store.pendingVerifier ?: return AuthOutcome.Failed("no_verifier")
        val clientId = settings.settings.first().spotifyClientId.trim()
        if (clientId.isEmpty()) return AuthOutcome.Failed("no_client_id")
        val body = FormBody.Builder()
            .add("grant_type", "authorization_code")
            .add("code", code)
            .add("redirect_uri", SPOTIFY_REDIRECT_URI)
            .add("client_id", clientId)
            .add("code_verifier", verifier)
            .build()
        return when (val r = tokenRequest(body)) {
            is TokenResult.Ok -> {
                store.pendingVerifier = null
                store.pendingState = null
                _loggedIn.value = true
                AuthOutcome.Success
            }
            is TokenResult.Error -> AuthOutcome.Failed(r.message)
            else -> AuthOutcome.Failed("unknown")
        }
    }

    private suspend fun tokenRequest(body: FormBody): TokenResult = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder().url("https://accounts.spotify.com/api/token").post(body).build()
            http.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val msg = runCatching { JSONObject(text).optString("error_description", text) }.getOrDefault(text)
                    if (resp.code == 400 && text.contains("invalid_grant")) {
                        store.clear()
                        _loggedIn.value = false
                    }
                    return@use TokenResult.Error(msg.ifBlank { "HTTP ${resp.code}" })
                }
                val j = JSONObject(text)
                val access = j.getString("access_token")
                store.accessToken = access
                if (j.has("refresh_token")) store.refreshToken = j.getString("refresh_token")
                store.expiresAt = System.currentTimeMillis() + j.optLong("expires_in", 3600L) * 1000L
                TokenResult.Ok(access)
            }
        } catch (e: IOException) {
            TokenResult.Error(e.message ?: "network")
        } catch (e: Exception) {
            TokenResult.Error(e.message ?: "error")
        }
    }

    suspend fun accessToken(): TokenResult = mutex.withLock {
        val clientId = settings.settings.first().spotifyClientId.trim()
        if (clientId.isEmpty()) return@withLock TokenResult.NoClientId
        val refresh = store.refreshToken ?: return@withLock TokenResult.NotLoggedIn
        val cached = store.accessToken
        if (cached != null && System.currentTimeMillis() < store.expiresAt - 60_000L) {
            return@withLock TokenResult.Ok(cached)
        }
        val body = FormBody.Builder()
            .add("grant_type", "refresh_token")
            .add("refresh_token", refresh)
            .add("client_id", clientId)
            .build()
        val r = tokenRequest(body)
        if (r is TokenResult.Error && store.refreshToken == null) TokenResult.NotLoggedIn else r
    }

    fun logout() {
        store.clear()
        _loggedIn.value = false
    }
}
