package com.phoneuse.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phoneuse.app.AuthMode
import com.phoneuse.app.ModelMenu
import com.phoneuse.app.ModelOption
import com.phoneuse.app.ModelProviders
import com.phoneuse.app.SettingsStore
import com.phoneuse.auth.PlanAuth
import com.phoneuse.auth.PlanTokenClient
import com.phoneuse.auth.SettingsPlanStore
import com.phoneuse.i18n.tr
import com.phoneuse.ui.chat.modelDisplayName
import com.phoneuse.ui.theme.PuIcons
import com.phoneuse.ui.theme.pu
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.concurrent.ConcurrentHashMap

/**
 * The model lists the providers' own endpoints returned, kept for this process so the sheet opens with them at once.
 * A list is fetched again after [FRESH_MS], and for a server when its address changed. Fetching also stores the newest
 * default it holds ([SettingsStore.rememberListedModels]), which is how "자동" follows new releases.
 */
internal object ModelCatalogs {
    private class Entry(val at: Long, val baseUrl: String, val listed: List<String>)

    private val cache = ConcurrentHashMap<AuthMode, Entry>()
    private const val FRESH_MS = 30 * 60 * 1000L

    fun cached(mode: AuthMode): List<String> = cache[mode]?.listed.orEmpty()

    /** A list fetched elsewhere (the key check of the connect flow). */
    fun put(mode: AuthMode, listed: List<String>, baseUrl: String = "") {
        cache[mode] = Entry(System.currentTimeMillis(), baseUrl, listed)
    }

    fun forget(mode: AuthMode) {
        cache.remove(mode)
    }

    /**
     * [mode]'s list for its saved sign-in, key or server; empty when it has none. Throws
     * [com.phoneuse.model.ModelException] or an IOException when the provider refuses or can't be reached.
     */
    suspend fun load(settings: SettingsStore, http: OkHttpClient, mode: AuthMode, force: Boolean = false): List<String> {
        val baseUrl = if (mode == AuthMode.COMPATIBLE) settings.compatibleBaseUrl.first() else ""
        cache[mode]?.takeIf { !force && it.baseUrl == baseUrl && System.currentTimeMillis() - it.at < FRESH_MS }?.let { return it.listed }
        val key = when (mode) {
            AuthMode.CHATGPT -> planToken(settings, http) ?: return emptyList()
            AuthMode.COMPATIBLE -> settings.compatibleCredentials().second
            else -> settings.providerKey(mode).first()
        }
        if (if (mode == AuthMode.COMPATIBLE) baseUrl.isBlank() else key.isBlank()) return emptyList()
        val listed = ModelProviders.listModels(mode, key, http, baseUrl).filter { it.isNotBlank() }.distinct()
        settings.rememberListedModels(mode, listed, baseUrl)
        put(mode, listed, baseUrl)
        return listed
    }

    /** The plan sign-in's access token, refreshed when due; null when signed out. */
    private suspend fun planToken(settings: SettingsStore, http: OkHttpClient): String? {
        val store = SettingsPlanStore(settings)
        val plan = store.load() ?: return null
        return try {
            PlanAuth(store, PlanTokenClient(http)).headers().getValue("Authorization").removePrefix("Bearer ")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            plan.accessToken
        }
    }
}

/** One connected provider as the model sheet shows it: its rows, and whether its own list is loading or failed. */
internal data class ProviderMenu(
    val provider: ProviderState,
    val inUse: Boolean,
    val options: List<ModelOption>,
    val loading: Boolean = false,
    val error: String? = null,
) {
    val mode: AuthMode get() = provider.mode
}

/** [mode]'s rows from [listed] (or its presets) and what settings hold now. [inUse] marks its current choice. */
internal suspend fun menuOptions(settings: SettingsStore, mode: AuthMode, listed: List<String>, inUse: Boolean): List<ModelOption> {
    val automatic = settings.automaticModel(mode)
    val pin = if (settings.modelAutoFor(mode).first()) null else settings.modelFor(mode).first()
    return ModelMenu.options(mode, listed, automatic, pin, inUse)
}

/** The line a failed model list shows: the provider refused the saved key or sign-in, the network, or neither. */
internal fun catalogError(e: Exception, mode: AuthMode? = null): String {
    val who = mode?.let(::providerName)
    return when {
        e is com.phoneuse.model.ModelException && ModelProviders.keyRejected(e) -> when {
            mode == AuthMode.CHATGPT -> tr("ChatGPT didn't accept the sign-in. Sign in again in Settings › AI models.", "ChatGPT에서 로그인을 받지 않았어요. 설정 › AI 모델에서 다시 로그인해 주세요.")
            who != null -> tr("$who rejected the saved key. Change it in Settings › AI models.", "${who}에서 저장된 키를 거절했어요. 설정 › AI 모델에서 키를 바꿔 주세요.")
            else -> tr("The provider rejected the saved key. Change it in Settings › AI models.", "제공자가 저장된 키를 거절했어요. 설정 › AI 모델에서 키를 바꿔 주세요.")
        }
        e is java.io.IOException || (e is com.phoneuse.model.ModelException && e.status == null) ->
            tr("Couldn't load the model list. Check the network.", "모델 목록을 불러오지 못했어요. 네트워크를 확인해 주세요.")
        else -> tr("Couldn't load the model list.", "모델 목록을 불러오지 못했어요.")
    }
}

/**
 * Every connected provider with its model rows, the one in use first; null until read. Rows show the presets (or the
 * last list) at once, then each provider's own list as it arrives. [version] re-reads after a change made here.
 */
@Composable
internal fun rememberProviderMenus(settings: SettingsStore, http: OkHttpClient, account: AccountInfo, version: Int): State<List<ProviderMenu>?> {
    val mode by settings.authMode.collectAsState(null)
    val model by settings.model.collectAsState("")
    val auto by settings.modelAuto.collectAsState(true)
    return produceState<List<ProviderMenu>?>(null, account, version, mode, model, auto) {
        val inUse = mode ?: return@produceState
        val providers = runCatching { loadProviders(settings) }.getOrNull() ?: return@produceState
        val connected = providers.filter { it.connected }.sortedBy { if (it.mode == inUse) 0 else 1 }
        var menus = connected.map { p -> ProviderMenu(p, p.mode == inUse, menuOptions(settings, p.mode, ModelCatalogs.cached(p.mode), p.mode == inUse), loading = !p.needsPlanConsent) }
        value = menus
        coroutineScope {
            // A sign-in without plan use has no models to offer: the sheet asks to allow it instead.
            for (p in connected.filter { !it.needsPlanConsent }) launch {
                val updated = try {
                    val listed = ModelCatalogs.load(settings, http, p.mode)
                    ProviderMenu(p, p.mode == inUse, menuOptions(settings, p.mode, listed, p.mode == inUse))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    menus.first { it.mode == p.mode }.copy(loading = false, error = catalogError(e, p.mode))
                }
                menus = menus.map { if (it.mode == p.mode) updated else it }
                value = menus
            }
        }
    }
}

/** The name of a row: "자동 (추천)" or the model's friendly name. */
internal fun ModelOption.title(): String = if (auto) tr("Auto (recommended)", "자동 (추천)") else modelDisplayName(shows)

/** The row's second line: what "자동" runs now, or the raw id when the friendly name differs from it. */
internal fun ModelOption.subtitle(): String? = when {
    auto -> if (shows.isBlank()) tr("Follows the newest supported model", "지원되는 최신 모델을 따라가요")
    else tr("Newest supported · now ", "지원되는 최신 모델 · 지금 ") + modelDisplayName(shows)
    modelDisplayName(shows) != shows -> shows
    else -> null
}

/** One model row: its name, a quiet second line, and when it is the one in use a bolder name and a check. */
@Composable
internal fun ModelOptionRow(option: ModelOption, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = pu
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = 46.dp)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                option.title(), fontSize = 15.sp, lineHeight = 20.sp, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            )
            option.subtitle()?.let {
                Text(it, fontSize = 12.sp, lineHeight = 16.sp, color = c.textSub, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (selected) Icon(PuIcons.Check, null, tint = c.text, modifier = Modifier.padding(start = 8.dp).size(18.dp))
    }
}

/**
 * A provider's rows, folded to the usual few with "더 보기", and a field for a model id the list doesn't hold.
 * [selectedOf] decides the check (the sheet: the model in use; the connect flow: the pick on screen).
 */
@Composable
internal fun ModelOptionList(
    options: List<ModelOption>,
    selectedOf: (ModelOption) -> Boolean = { it.selected },
    onPick: (ModelOption) -> Unit,
    onCustom: (String) -> Unit,
    loading: Boolean = false,
    error: String? = null,
    customFirst: Boolean = false,
) {
    val c = pu
    var expanded by remember(options.size) { mutableStateOf(false) }
    var custom by remember { mutableStateOf(customFirst) }
    val folded = ModelMenu.folded(options.map { it.copy(selected = selectedOf(it)) })
    val shown = if (expanded) options else options.filter { o -> folded.any { it.model == o.model } }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        for (o in shown) ModelOptionRow(o, selectedOf(o), { onPick(o) })
        if (loading && options.size <= 1) Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Spinner()
            Spacer(Modifier.width(8.dp))
            Text(tr("Loading models…", "모델 목록을 불러오는 중…"), fontSize = 12.5.sp, color = c.textSub)
        }
        error?.let { Text(it, Modifier.padding(horizontal = 12.dp, vertical = 4.dp), fontSize = 12.5.sp, lineHeight = 17.sp, color = c.textSub) }
        if (shown.size < options.size) {
            QuietLink(tr("Show ${options.size - shown.size} more", "모델 ${options.size - shown.size}개 더 보기")) { expanded = true }
        } else if (!custom) {
            QuietLink(tr("Enter a model ID", "모델 ID 직접 입력")) { custom = true }
        }
        if (custom) CustomModelField { id -> custom = false; onCustom(id) }
    }
}

@Composable
private fun QuietLink(text: String, onClick: () -> Unit) {
    Text(
        text,
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp, vertical = 11.dp),
        fontSize = 13.5.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, color = pu.text2,
    )
}

@Composable
private fun CustomModelField(onUse: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FieldBox(text, { text = it }, tr("Model ID", "모델 ID"), tr("Model ID", "모델 ID"), Modifier.weight(1f), minHeight = 42.dp)
        ChipButton(tr("Use", "사용"), { if (text.isNotBlank()) onUse(text.trim()) }, kind = ChipKind.PRIMARY, enabled = text.isNotBlank())
    }
}

/**
 * The head of a provider's rows in the sheet: its name as a small quiet heading, and on its right what belongs to
 * it alone ([trailing]: the Fast toggle for OpenAI) or a spinner while its list loads. No marks, no account.
 */
@Composable
internal fun ProviderHeader(menu: ProviderMenu, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) {
    val c = pu
    Row(
        modifier.fillMaxWidth().heightIn(min = 36.dp).padding(start = 12.dp, end = 4.dp, top = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            providerName(menu.mode), Modifier.weight(1f).semantics { heading() },
            fontSize = 12.5.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, color = c.textSub, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        if (menu.loading && menu.options.size > 1) Box(Modifier.padding(end = 8.dp)) { Spinner() }
        trailing?.invoke()
    }
}
