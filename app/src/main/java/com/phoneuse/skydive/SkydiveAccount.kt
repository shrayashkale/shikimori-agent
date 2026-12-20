package com.phoneuse.skydive

import com.phoneuse.app.SettingsStore
import com.phoneuse.i18n.tr
import com.phoneuse.skydive.auth.ChatGptLogin
import com.phoneuse.skydive.auth.ChatGptTokenSource
import com.phoneuse.skydive.auth.ChatGptTokens
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Skydive's own ChatGPT sign-in (the Codex device code), kept apart from the app's official plan sign-in: that
 * token is issued for api.openai.com. Sealed in the app's encrypted secrets.
 */
internal class SkydiveAccount(private val settings: SettingsStore, private val login: ChatGptLogin) : ChatGptTokenSource {
    @Serializable
    private data class Stored(
        val id: String,
        val access: String,
        val refresh: String,
        val account: String?,
        val email: String?,
        val plan: String?,
        val expiresAt: Long,
    )

    private val mutex = Mutex()
    private val _label = MutableStateFlow<String?>(null)

    /** The signed-in account as shown on screen; null when signed out. */
    val label: StateFlow<String?> = _label.asStateFlow()

    private val _loaded = MutableStateFlow(false)

    /** False until the stored sign-in was read, so the screen does not ask for one too early. */
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    suspend fun load() = mutex.withLock {
        _label.value = read()?.let(::describe)
        _loaded.value = true
    }

    suspend fun save(tokens: ChatGptTokens) = mutex.withLock { write(tokens) }

    suspend fun signOut() = mutex.withLock {
        settings.writeSecret(KEY, null)
        _label.value = null
    }

    override suspend fun current(): ChatGptTokens = mutex.withLock {
        val tokens = read() ?: throw SkydiveFailure(tr("Sign in to ChatGPT first.", "ChatGPT 로그인이 필요해요."))
        if (tokens.expiresAt == 0L || tokens.expiresAt - System.currentTimeMillis() > REFRESH_MARGIN_MS) return@withLock tokens
        val fresh = try {
            login.refresh(tokens)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            throw SkydiveFailure(tr("Couldn't refresh the ChatGPT sign-in. Check the network or sign in again.", "ChatGPT 로그인을 갱신하지 못했어요. 네트워크를 확인하거나 다시 로그인해 주세요."))
        }
        write(fresh)
        fresh
    }

    private suspend fun read(): ChatGptTokens? {
        val raw = settings.readSecret(KEY) ?: return null
        return runCatching { Json.decodeFromString(Stored.serializer(), raw) }.getOrNull()
            ?.let { ChatGptTokens(it.id, it.access, it.refresh, it.account, it.email, it.plan, it.expiresAt) }
    }

    private suspend fun write(t: ChatGptTokens) {
        val stored = Stored(t.idToken, t.accessToken, t.refreshToken, t.accountId, t.email, t.plan, t.expiresAt)
        settings.writeSecret(KEY, Json.encodeToString(Stored.serializer(), stored))
        _label.value = describe(t)
    }

    private fun describe(t: ChatGptTokens) = listOfNotNull(t.email ?: tr("ChatGPT account", "ChatGPT 계정"), t.plan).joinToString(" · ")

    private companion object {
        const val KEY = "skydive_lab_tokens"
        const val REFRESH_MARGIN_MS = 2 * 60 * 1000L
    }
}
