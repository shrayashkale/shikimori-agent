package com.phoneuse.ui.memory

import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phoneuse.i18n.tr
import com.phoneuse.memory.Confidence
import com.phoneuse.memory.Memory
import com.phoneuse.memory.MemoryKind
import com.phoneuse.memory.MemoryRanker
import com.phoneuse.memory.MemoryStore
import com.phoneuse.memory.MemoryText
import com.phoneuse.memory.NewMemory
import com.phoneuse.memory.SecretInMemoryException
import com.phoneuse.ui.theme.Buddy
import com.phoneuse.ui.theme.IconBtn
import com.phoneuse.ui.theme.IconTile
import com.phoneuse.ui.theme.MonoStyle
import com.phoneuse.ui.theme.PuButton
import com.phoneuse.ui.theme.PuDialog
import com.phoneuse.ui.theme.PuIcons
import com.phoneuse.ui.theme.PuSans
import com.phoneuse.ui.theme.PuSwitch
import com.phoneuse.ui.theme.RoundBtn
import com.phoneuse.ui.theme.ScreenBar
import com.phoneuse.ui.theme.TabTitle
import com.phoneuse.ui.theme.pu
import com.phoneuse.ui.theme.scrollFade
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** The groups of the memory screen: guesses to check first, then one group per kind. */
enum class MemorySection(private val en: String, private val ko: String) {
    CHECK("Is this right?", "맞는지 확인해 주세요"),
    ME("About you", "나에 대해"),
    PERSON("People", "사람"),
    PLACE("Places", "장소"),
    HABIT("Habits & preferences", "습관·선호"),
    TODO("To-dos", "할 일"),
    APP_TIP("How you use apps", "앱 사용 요령"),
    ;

    val label: String get() = tr(en, ko)

    companion object {
        fun of(kind: MemoryKind): MemorySection = when (kind) {
            MemoryKind.ME -> ME
            MemoryKind.PERSON -> PERSON
            MemoryKind.PLACE -> PLACE
            MemoryKind.HABIT -> HABIT
            MemoryKind.TODO -> TODO
            MemoryKind.APP_TIP -> APP_TIP
        }
    }
}

/** Texts and grouping of the memory screen; pure so they can be tested. */
object MemoryLabels {
    /** "오늘", "어제", "12.3" this year, "2025.12.3" before. */
    fun day(ms: Long, today: LocalDate, zone: ZoneId): String {
        val d = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
        return when {
            d == today -> tr("Today", "오늘")
            d == today.minusDays(1) -> tr("Yesterday", "어제")
            d.year == today.year -> tr("${d.monthValue}/${d.dayOfMonth}", "${d.monthValue}.${d.dayOfMonth}")
            else -> tr("${d.monthValue}/${d.dayOfMonth}/${d.year}", "${d.year}.${d.monthValue}.${d.dayOfMonth}")
        }
    }

    /** Where a memory came from: "직접 추가" or "대화에서" (the hidden topics are never named). */
    fun source(m: Memory): String =
        if (m.conversationId == null) tr("Added by you", "직접 추가") else tr("From chat", "대화에서")

    /**
     * A row's one line under the text: its dates, where it came from and when, and when it was last confirmed if
     * that was a later day. "11월 20일 · ‘엄마 생신’ 대화 · 10.12 · 오늘 확인". [withKind] puts the kind first, for
     * search results, which are not grouped.
     */
    fun sub(m: Memory, today: LocalDate, zone: ZoneId, withKind: Boolean = false): String {
        val created = Instant.ofEpochMilli(m.createdAt).atZone(zone).toLocalDate()
        val updated = Instant.ofEpochMilli(m.updatedAt).atZone(zone).toLocalDate()
        val confirmed = if (updated.isAfter(created)) {
            val d = day(m.updatedAt, today, zone)
            tr("checked ${d.lowercase()}", "$d 확인")
        } else {
            null
        }
        return listOfNotNull(
            m.kind.label.takeIf { withKind },
            m.date?.takeIf { it.isNotBlank() },
            m.due?.takeIf { it.isNotBlank() }?.let { tr("Due $it", "기한 $it") },
            source(m),
            day(m.createdAt, today, zone),
            confirmed,
        ).joinToString(" · ")
    }


    /** The visible memories for a filter ([kind] null = 전체) and a search [query], best match first. */
    fun filter(memories: List<Memory>, kind: MemoryKind?, query: String): List<Memory> {
        val inTab = if (kind == null) memories else memories.filter { it.kind == kind }
        if (MemoryText.terms(query).isEmpty()) return inTab
        return MemoryRanker.rank(query, inTab).filter { it.score > 0 }.map { it.memory }
    }

    /** Guesses first (to confirm), then each kind in [MemorySection] order; empty groups are left out. */
    fun sections(memories: List<Memory>): List<Pair<MemorySection, List<Memory>>> {
        val (guesses, sure) = memories.partition { it.confidence == Confidence.GUESS }
        val byKind = sure.groupBy { MemorySection.of(it.kind) }
        return buildList {
            if (guesses.isNotEmpty()) add(MemorySection.CHECK to guesses)
            for (s in MemorySection.entries) byKind[s]?.let { add(s to it) }
        }
    }

    /** Rows a group shows before "n개 더 보기". */
    const val FOLDED = 5

}

internal fun MemoryKind.icon(): ImageVector = when (this) {
    MemoryKind.ME -> PuIcons.Person
    MemoryKind.PERSON -> MemoryIcons.People
    MemoryKind.PLACE -> PuIcons.Pin
    MemoryKind.HABIT -> MemoryIcons.Repeat
    MemoryKind.TODO -> PuIcons.Check
    MemoryKind.APP_TIP -> PuIcons.Phone
}

/**
 * The memory screen (and the detail pane of board UnfoldedSettings when [wide]): a large title, the switch for
 * using memory, search, kind filters, and the memories in groups (guesses to confirm first). A row opens the
 * editor (fix the text or kind, or delete it); a long press offers the same as a menu.
 */
@Composable
fun MemoryScreen(
    store: MemoryStore,
    memoryOn: Boolean,
    onMemoryOn: (Boolean) -> Unit,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    wide: Boolean = false,
    /** "대화에서 자동으로 기억", under "기억 사용" while memory is on. */
    autoRemember: Boolean = true,
    onAutoRemember: ((Boolean) -> Unit)? = null,
) {
    val c = pu
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val memories by remember(store) { store.observe() }.collectAsState(emptyList())
    var query by rememberSaveable { mutableStateOf("") }
    var tab by rememberSaveable { mutableStateOf<MemoryKind?>(null) }
    var unfolded by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var editing by remember { mutableStateOf<Memory?>(null) }
    var adding by remember { mutableStateOf(false) }
    val zone = remember { ZoneId.systemDefault() }
    val now = remember(memories) { System.currentTimeMillis() }
    val today = remember(now) { Instant.ofEpochMilli(now).atZone(zone).toLocalDate() }
    val searching = query.isNotBlank()
    val results = if (!searching) {
        emptyList()
    } else key(store, tab, query, memories) {
        val found by produceState(emptyList<Memory>()) {
            value = try {
                store.search(query, Int.MAX_VALUE, tab)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                MemoryLabels.filter(memories, tab, query)
            }
        }
        found
    }
    val groups = remember(memories, tab) { MemoryLabels.sections(MemoryLabels.filter(memories, tab, "")) }
    val side: Dp = if (wide) 28.dp else 24.dp

    val snackbar = remember { SnackbarHostState() }

    // Every store call from here: a failure shows a toast instead of crashing the app.
    fun act(block: suspend () -> Unit) {
        scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: SecretInMemoryException) {
                Toast.makeText(context, e.message, Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Toast.makeText(context, tr("Couldn't change the memory", "기억을 바꾸지 못했어요"), Toast.LENGTH_SHORT).show()
            }
        }
    }

    // "지웠어요 [되돌리기]": the deleted memory comes back as it was.
    fun delete(m: Memory) {
        act {
            store.delete(m.id)
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(tr("Deleted · ${m.text}", "지웠어요 · ${m.text}"), actionLabel = tr("Undo", "되돌리기"), duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) store.restore(m)
        }
    }

    @Composable
    fun Item(m: Memory, divider: Boolean, withKind: Boolean) {
        MemoryRow(
            m,
            MemoryLabels.sub(m, today, zone, withKind),
            side = side,
            divider = divider,
            onEdit = { editing = m },
            onDelete = { delete(m) },
            onConfirm = { act { store.confirm(m.id) } },
        )
    }

    Column(
        modifier
            .fillMaxSize()
            .background(c.bg)
            .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars).only(WindowInsetsSides.Bottom)),
    ) {
        val title = tr("Memory", "기억")
        if (!wide) {
            val add: @Composable () -> Unit = { RoundBtn(PuIcons.Plus, tr("Add memory", "기억 추가"), { adding = true }) }
            if (onBack != null) ScreenBar(title, onBack, action = add) else TabTitle(title, action = add)
        }

        LazyColumn(
            Modifier.weight(1f).fillMaxWidth().scrollFade(),
            contentPadding = PaddingValues(top = if (wide) 22.dp else 0.dp, bottom = 28.dp),
        ) {
            item(key = "head") {
                Column(Modifier.fillMaxWidth()) {
                    if (wide) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = side).padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(title, Modifier.weight(1f).semantics { heading() }, fontSize = 26.sp, lineHeight = 34.sp, letterSpacing = (-0.6).sp, fontWeight = FontWeight.Bold, color = c.text)
                            PuButton(tr("Add", "추가"), { adding = true }, fontSize = 15, height = 44.dp, icon = PuIcons.Plus)
                        }
                    }
                    UseMemoryRow(memoryOn, onMemoryOn, side)
                    if (memoryOn && onAutoRemember != null) AutoRememberRow(autoRemember, onAutoRemember, side)
                    Spacer(Modifier.height(6.dp))
                    SearchField(query, { query = it }, tr("Search memories", "기억 검색"), side)
                    KindFilters(memories, tab, side) { tab = it }
                }
            }

            if (searching) {
                item(key = "results") { GroupLabel(tr("Results", "검색 결과"), results.size, side, accent = false) }
                itemsIndexed(results, key = { _, m -> "r${m.id}" }) { i, m -> Item(m, divider = i > 0, withKind = true) }
                if (results.isEmpty()) item(key = "none") { EmptyText(tr("No memories match ‘$query’.", "‘$query’에 맞는 기억이 없어요."), side) }
            } else if (groups.isEmpty()) {
                item(key = "empty") {
                    Column(Modifier.fillMaxWidth().padding(top = 36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (memories.isEmpty()) Buddy(64.dp)
                        EmptyText(
                            if (memories.isEmpty()) {
                                tr("Nothing remembered yet. Tell me in a chat, or add something yourself.", "아직 기억하고 있는 게 없어요. 대화에서 알려주거나 직접 추가해 보세요.")
                            } else {
                                tr("Nothing in this category yet.", "이 분류에는 아직 기억이 없어요.")
                            },
                            side,
                        )
                    }
                }
            } else {
                for ((section, list) in groups) {
                    val open = tab != null || section.name in unfolded || list.size <= MemoryLabels.FOLDED + 1
                    val visible = if (open) list else list.take(MemoryLabels.FOLDED)
                    item(key = "g${section.name}") { GroupLabel(section.label, list.size, side, accent = section == MemorySection.CHECK) }
                    itemsIndexed(visible, key = { _, m -> m.id }) { i, m -> Item(m, divider = i > 0, withKind = false) }
                    if (!open) {
                        item(key = "more${section.name}") {
                            ShowMore(list.size - visible.size, side) { unfolded = unfolded + section.name }
                        }
                    }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.fillMaxWidth())
    }

    if (adding || editing != null) {
        val target = editing
        MemoryEditDialog(
            title = if (target == null) tr("Add memory", "기억 추가") else tr("Edit memory", "기억 고치기"),
            initialText = target?.text ?: "",
            initialKind = target?.kind ?: tab ?: MemoryKind.ME,
            origin = target?.let { MemoryLabels.sub(it, today, zone) },
            onSave = { text, kind ->
                // An edit confirms the memory (it is no longer a guess) and merges into a same-text one.
                act {
                    if (target == null) store.add(NewMemory(text, kind)) else store.update(target.id, text, kind)
                }
                adding = false
                editing = null
            },
            onDelete = target?.let { m ->
                {
                    adding = false
                    editing = null
                    delete(m)
                }
            },
            onDismiss = {
                adding = false
                editing = null
            },
        )
    }
}

/** "기억 사용" with its switch; the whole row toggles. Off says what that means. */
@Composable
private fun UseMemoryRow(on: Boolean, onChange: (Boolean) -> Unit, side: Dp) {
    val c = pu
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = on, role = Role.Switch, onValueChange = onChange)
            .padding(start = side, end = side - 6.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(MemoryIcons.Outline, if (on) c.accentText else c.textSub, if (on) c.accentSoft else c.sunken, size = 34.dp)
        Column(Modifier.weight(1f).padding(start = 14.dp, end = 10.dp)) {
            Text(tr("Use memory", "기억 사용"), fontSize = 15.5.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium, color = c.text)
            Text(
                if (on) {
                    tr("Remembers what you share and uses it in answers", "알려준 걸 기억하고 답할 때 써요")
                } else {
                    tr("Off · not used in answers, nothing new is saved", "꺼짐 · 답할 때 쓰지 않고 새로 저장하지 않아요")
                },
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = c.textSub,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        PuSwitch(on, onChange, if (on) tr("Turn memory off", "기억 끄기") else tr("Turn memory on", "기억 켜기"))
    }
}

/** "대화에서 자동으로 기억": new things shared in a chat are saved without asking. */
@Composable
private fun AutoRememberRow(on: Boolean, onChange: (Boolean) -> Unit, side: Dp) {
    val c = pu
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = on, role = Role.Switch, onValueChange = onChange)
            .padding(start = side, end = side - 6.dp, top = 6.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(PuIcons.Chat, if (on) c.text else c.textSub, c.sunken, size = 34.dp)
        Column(Modifier.weight(1f).padding(start = 14.dp, end = 10.dp)) {
            Text(tr("Remember from chats automatically", "대화에서 자동으로 기억"), fontSize = 15.5.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium, color = c.text)
            Text(
                tr("Saves new things you share, like family, places and tastes", "가족, 장소, 취향처럼 새로 알려준 것을 저장해요"),
                fontSize = 13.sp, lineHeight = 18.sp, color = c.textSub, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        PuSwitch(on, onChange, tr("Remember from chats automatically", "대화에서 자동으로 기억"))
    }
}

@Composable
private fun SearchField(value: String, onChange: (String) -> Unit, placeholder: String, side: Dp) {
    val c = pu
    Row(
        Modifier
            .padding(horizontal = side)
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(c.sunken)
            .padding(start = 14.dp, end = 4.dp)
            .semantics { contentDescription = tr("Search memories", "기억 검색") },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(PuIcons.Search, null, tint = c.textSub, modifier = Modifier.size(18.dp))
        Box(Modifier.weight(1f).padding(start = 10.dp, end = 8.dp), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) Text(placeholder, fontSize = 15.sp, lineHeight = 21.sp, color = c.textSub, maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicTextField(
                value,
                onChange,
                singleLine = true,
                textStyle = TextStyle(fontFamily = PuSans, fontSize = 15.sp, color = c.text),
                cursorBrush = SolidColor(c.accent),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (value.isNotEmpty()) {
            IconBtn(PuIcons.Close, tr("Clear search", "검색어 지우기"), { onChange("") }, tint = c.textSub, iconSize = 16.dp)
        } else {
            Spacer(Modifier.width(10.dp))
        }
    }
}

/** 전체, then each kind that has memories (the four everyday ones always), with their counts. */
@Composable
private fun KindFilters(memories: List<Memory>, tab: MemoryKind?, side: Dp, onSelect: (MemoryKind?) -> Unit) {
    val counts = remember(memories) { memories.groupingBy { it.kind }.eachCount() }
    val everyday = listOf(MemoryKind.ME, MemoryKind.PERSON, MemoryKind.PLACE, MemoryKind.HABIT)
    val kinds = everyday + MemoryKind.entries.filter { it !in everyday && (counts[it] ?: 0) > 0 }
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = side - 4.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Chip(tr("All", "전체"), null, tab == null) { onSelect(null) }
        for (k in kinds) Chip(k.label, counts[k], tab == k) { onSelect(k) }
    }
}

/** A compact filter: 32dp drawn inside a 48dp target, black when chosen. */
@Composable
private fun Chip(label: String, count: Int?, on: Boolean, onClick: () -> Unit) {
    val c = pu
    Box(
        Modifier
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics { selected = on }
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.height(32.dp).clip(CircleShape).background(if (on) c.primary else c.sunken).padding(horizontal = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, fontSize = 13.5.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, color = if (on) c.onPrimary else c.text, maxLines = 1)
            if (count != null && count > 0) {
                Text(" $count", style = MonoStyle, fontSize = 13.sp, lineHeight = 18.sp, color = if (on) c.onPrimary.copy(alpha = 0.7f) else c.textSub, maxLines = 1)
            }
        }
    }
}

/** A small heading over a group, its count at the end. */
@Composable
private fun GroupLabel(text: String, count: Int, side: Dp, accent: Boolean) {
    val c = pu
    Row(Modifier.fillMaxWidth().padding(start = side, end = side, top = 22.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f).semantics { heading() }, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, color = if (accent) c.accentText else c.textSub)
        Text("$count", style = MonoStyle, fontSize = 13.sp, lineHeight = 18.sp, color = c.textSub)
    }
}

@Composable
private fun ShowMore(hidden: Int, side: Dp, onClick: () -> Unit) {
    Text(
        tr("Show $hidden more", "${hidden}개 더 보기"),
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 44.dp)
            .padding(start = side + 48.dp, end = side, top = 12.dp, bottom = 12.dp),
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Medium,
        color = pu.accentText,
    )
}

@Composable
private fun EmptyText(text: String, side: Dp) {
    Text(
        text,
        Modifier.fillMaxWidth().padding(horizontal = side + 12.dp, vertical = 18.dp),
        fontSize = 14.5.sp,
        lineHeight = 21.sp,
        color = pu.textSub,
        textAlign = TextAlign.Center,
    )
}

/**
 * One memory: its kind's icon, the text (two lines at most) and one line of where and when. A sure memory ends
 * in a chevron (tap to edit); a guess ends in "맞아요" and ×.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MemoryRow(
    m: Memory,
    sub: String,
    side: Dp,
    divider: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onConfirm: () -> Unit,
) {
    val c = pu
    val guess = m.confidence == Confidence.GUESS
    var menu by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        if (divider) Box(Modifier.fillMaxWidth().padding(start = side + 48.dp, end = side).height(1.dp).background(c.lineSoft))
        Box {
            Row(
                Modifier
                    .fillMaxWidth()
                    .combinedClickable(onClickLabel = tr("Edit", "고치기"), onLongClick = { menu = true }, onClick = onEdit)
                    .padding(start = side, end = if (guess) side - 10.dp else side - 2.dp, top = 11.dp, bottom = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconTile(m.kind.icon(), if (guess) c.accentText else c.text, if (guess) c.accentSoft else c.sunken, size = 34.dp)
                Column(Modifier.weight(1f).padding(start = 14.dp, end = 8.dp)) {
                    Text(m.text, fontSize = 15.5.sp, lineHeight = 21.sp, color = c.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(sub, Modifier.padding(top = 2.dp), fontSize = 12.5.sp, lineHeight = 17.sp, color = c.textSub, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (guess) {
                    SmallPill(tr("Correct", "맞아요"), onConfirm)
                    IconBtn(PuIcons.Close, tr("Not right, delete it", "아니에요, 지우기"), onDelete, tint = c.textSub, iconSize = 17.dp)
                } else {
                    Icon(PuIcons.ChevronRight, null, tint = c.textSub, modifier = Modifier.size(17.dp))
                }
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = c.surface, shape = RoundedCornerShape(18.dp)) {
                DropdownMenuItem(text = { Text(tr("Edit", "고치기"), fontSize = 15.sp, color = c.text) }, onClick = {
                    menu = false
                    onEdit()
                })
                DropdownMenuItem(text = { Text(tr("Delete", "지우기"), fontSize = 15.sp, color = c.danger) }, onClick = {
                    menu = false
                    onDelete()
                })
            }
        }
    }
}

/** A small black pill button (30dp drawn, 48dp target) for a row's quick answer. */
@Composable
private fun SmallPill(text: String, onClick: () -> Unit) {
    Box(
        Modifier.heightIn(min = 48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.height(30.dp).clip(CircleShape).background(pu.primary).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
            Text(text, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, color = pu.onPrimary, maxLines = 1)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MemoryEditDialog(
    title: String,
    initialText: String,
    initialKind: MemoryKind,
    origin: String?,
    onSave: (String, MemoryKind) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val c = pu
    var text by rememberSaveable { mutableStateOf(initialText) }
    var kind by rememberSaveable { mutableStateOf(initialKind) }
    PuDialog(title, onDismiss, tr("Save", "저장"), { onSave(text, kind) }, confirmEnabled = text.isNotBlank()) {
        if (origin != null) Text(origin, Modifier.padding(bottom = 10.dp), fontSize = 13.sp, lineHeight = 18.sp, color = c.textSub)
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 96.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(c.sunken)
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            if (text.isEmpty()) Text(tr("e.g. Mom's birthday is Nov 20", "예: 엄마 생신은 11월 20일"), fontSize = 15.5.sp, lineHeight = 23.sp, color = c.textSub)
            BasicTextField(
                text,
                { text = it.take(MemoryStore.MAX_TEXT) },
                textStyle = TextStyle(fontFamily = PuSans, fontSize = 15.5.sp, lineHeight = 23.sp, color = c.text),
                cursorBrush = SolidColor(c.accent),
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = tr("Memory text", "기억 내용") },
            )
        }
        FlowRow(Modifier.padding(top = 6.dp)) {
            for (k in MemoryKind.entries.filter { it != MemoryKind.APP_TIP || initialKind == MemoryKind.APP_TIP }) {
                Chip(k.label, null, kind == k) { kind = k }
            }
        }
        if (onDelete != null) {
            Text(
                tr("Delete this memory", "이 기억 지우기"),
                Modifier
                    .padding(top = 6.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(role = Role.Button, onClick = onDelete)
                    .heightIn(min = 44.dp)
                    .padding(horizontal = 4.dp, vertical = 12.dp),
                fontSize = 14.5.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Medium,
                color = c.danger,
            )
        }
    }
}
