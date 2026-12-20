package com.phoneuse.ui.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phoneuse.i18n.tr
import com.phoneuse.ui.theme.Buddy
import com.phoneuse.ui.theme.BuddyTone
import com.phoneuse.ui.theme.MonoStyle
import com.phoneuse.ui.theme.PuDialog
import com.phoneuse.ui.theme.PuIcons
import com.phoneuse.ui.theme.PuRadio
import com.phoneuse.ui.theme.PuSans
import com.phoneuse.ui.theme.PuSwitch
import com.phoneuse.ui.theme.ScreenBar
import com.phoneuse.ui.theme.BodyText
import com.phoneuse.ui.theme.pu
import com.phoneuse.ui.theme.scrollFade
import kotlinx.coroutines.delay

/*
 * The building blocks every settings page shares: compact grouped rows on soft grey panels, as in the V9 design.
 * A row carries the id of its [SettingsIndex] entry, so a search result can open the page and light the row up.
 */

/** The setting a search result jumped to; its row scrolls into view and flashes once. */
internal val LocalSettingsTarget = compositionLocalOf<String?> { null }

/** A sub-page: the back arrow and centred title, then the scrolling column. */
@Composable
internal fun SettingsPage(title: String, onBack: () -> Unit, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxSize()
            .background(pu.bg)
            .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars).only(WindowInsetsSides.Bottom)),
    ) {
        ScreenBar(title, onBack)
        SettingsColumn(Modifier.weight(1f), content)
    }
}

@Composable
internal fun SettingsColumn(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .imePadding()
            .scrollFade()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 28.dp),
        content = content,
    )
}

/** A small heading over a group. */
@Composable
internal fun Section(title: String) {
    Text(
        title,
        Modifier.padding(start = 6.dp, end = 6.dp, top = 18.dp, bottom = 7.dp).semantics { heading() },
        fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, color = pu.textSub,
    )
}

/** A short explanation under a group or at the top of a page. */
@Composable
internal fun Note(text: String, modifier: Modifier = Modifier, color: Color = pu.textSub) {
    Text(text, modifier.padding(horizontal = 6.dp, vertical = 6.dp), fontSize = 12.5.sp, lineHeight = 18.sp, color = color)
}

internal val SettingsGroupShape = RoundedCornerShape(18.dp)

/** Rows that belong together on one soft grey panel. */
@Composable
internal fun Group(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().clip(SettingsGroupShape).background(pu.sunken), content = content)
}

@Composable
internal fun RowDivider(first: Boolean) {
    if (!first) Box(Modifier.fillMaxWidth().padding(start = 48.dp, end = 14.dp).height(1.dp).background(pu.line))
}

/** One line of a settings group; [end] is what stands at its far side. [anchor] is its search id. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SettingRow(
    icon: ImageVector?,
    title: String,
    modifier: Modifier = Modifier,
    sub: String? = null,
    subLines: Int = Int.MAX_VALUE,
    color: Color = pu.text,
    anchor: String? = null,
    enabled: Boolean = true,
    /** Drawn instead of [icon] (a provider's mark). */
    leading: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    end: (@Composable () -> Unit)? = null,
) {
    val target = LocalSettingsTarget.current
    val lit = anchor != null && anchor == target
    val flash = remember(lit) { Animatable(if (lit) 1f else 0f) }
    val requester = remember { BringIntoViewRequester() }
    if (lit) {
        LaunchedEffect(anchor) {
            delay(120)
            requester.bringIntoView()
            delay(500)
            flash.animateTo(0f, tween(1400))
        }
    }
    Row(
        modifier
            .fillMaxWidth()
            .bringIntoViewRequester(requester)
            .background(pu.text.copy(alpha = 0.09f * flash.value))
            .then(if (onClick != null) Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick) else Modifier)
            .heightIn(min = 50.dp)
            .padding(start = 14.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val tint = if (color == pu.danger) color else pu.text2
        if (leading != null) leading()
        else if (icon != null) Icon(icon, null, tint = if (enabled) tint else tint.copy(alpha = 0.4f), modifier = Modifier.size(20.dp)) else Buddy(21.dp, tone = BuddyTone.SKY)
        Column(Modifier.weight(1f).padding(start = if (leading != null) 10.dp else 14.dp, end = 8.dp)) {
            Text(title, fontSize = 15.sp, lineHeight = 20.sp, color = if (enabled) color else color.copy(alpha = 0.4f))
            if (sub != null) Text(sub, Modifier.padding(top = 1.dp), fontSize = 12.5.sp, lineHeight = 17.sp, color = pu.textSub, maxLines = subLines, overflow = TextOverflow.Ellipsis)
        }
        end?.invoke()
    }
}

/** The current value at the end of a row, with the mark that the row opens something. */
@Composable
internal fun ValueText(value: String?, mono: Boolean = false, chevron: Boolean = true, dot: Color? = null) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (dot != null) Box(Modifier.padding(end = 6.dp).size(7.dp).clip(CircleShape).background(dot))
        if (value != null) Text(
            value, Modifier.widthIn(max = 160.dp), style = if (mono) MonoStyle else TextStyle.Default,
            fontSize = 14.sp, lineHeight = 19.sp, color = pu.textSub, textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        if (chevron) Icon(PuIcons.ChevronRight, null, tint = pu.radioOff, modifier = Modifier.padding(start = 4.dp).size(15.dp))
    }
}

/** A row that opens a page, a dialog or a sheet; [value] stands at its end. */
@Composable
internal fun NavRow(
    icon: ImageVector?,
    title: String,
    value: String? = null,
    onClick: () -> Unit,
    first: Boolean = false,
    sub: String? = null,
    dot: Color? = null,
    mono: Boolean = false,
    anchor: String? = null,
    color: Color = pu.text,
) {
    RowDivider(first)
    SettingRow(icon, title, sub = sub, subLines = 2, onClick = onClick, anchor = anchor, color = color) { ValueText(value, mono, dot = dot) }
}

@Composable
internal fun SwitchRow(
    icon: ImageVector,
    title: String,
    sub: String?,
    checked: Boolean,
    first: Boolean = false,
    enabled: Boolean = true,
    anchor: String? = null,
    onChange: (Boolean) -> Unit,
) {
    RowDivider(first)
    SettingRow(icon, title, sub = sub, anchor = anchor, onClick = if (enabled) ({ onChange(!checked) }) else null) {
        PuSwitch(checked, onChange, title, width = 44.dp, height = 26.dp, enabled = enabled)
    }
}

/** A protection that cannot be switched off. */
@Composable
internal fun LockRow(icon: ImageVector, title: String, first: Boolean = false, anchor: String? = null) {
    RowDivider(first)
    SettingRow(icon, title, anchor = anchor) { Tag(tr("Always", "항상"), pu.success, pu.successSoft) }
}

/** A small coloured label: "기본", "연결됨", "항상". */
@Composable
internal fun Tag(text: String, fg: Color, bg: Color, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier.clip(CircleShape).background(bg).padding(horizontal = 9.dp, vertical = 2.dp),
        fontSize = 11.5.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, color = fg, maxLines = 1,
    )
}

/** PRIMARY does the thing, QUIET is the other choice, DANGER removes something. */
internal enum class ChipKind { PRIMARY, QUIET, DANGER }

/** A compact pill button for rows and cards (the user found full-width 52dp buttons too big). */
@Composable
internal fun ChipButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, kind: ChipKind = ChipKind.QUIET, enabled: Boolean = true) {
    val c = pu
    val (bg, fg) = when (kind) {
        ChipKind.PRIMARY -> c.primary to c.onPrimary
        ChipKind.QUIET -> c.surface to c.text
        ChipKind.DANGER -> c.dangerSoft to c.danger
    }
    Box(
        modifier
            .heightIn(min = 34.dp)
            .clip(CircleShape)
            .background(if (enabled) bg else bg.copy(alpha = 0.4f))
            .then(if (kind == ChipKind.QUIET) Modifier.border(1.dp, c.line, CircleShape) else Modifier)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontSize = 13.5.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, color = if (enabled) fg else fg.copy(alpha = 0.5f), maxLines = 1)
    }
}

/** A choice list in a dialog: picking one saves it and closes; [note] explains the setting under the title. */
@Composable
internal fun <T> ChoiceDialog(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onDismiss: () -> Unit,
    note: String? = null,
    onSelect: (T) -> Unit,
) {
    val c = pu
    PuDialog(title, onDismiss, tr("Close", "닫기"), onDismiss, dismiss = null) {
        if (note != null) BodyText(note, Modifier.padding(bottom = 8.dp), c.textSub)
        Column(Modifier.selectableGroup()) {
            for ((value, label) in options) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .selectable(selected = value == selected, role = Role.RadioButton) {
                            onSelect(value)
                            onDismiss()
                        }
                        .heightIn(min = 46.dp)
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(label, Modifier.weight(1f).padding(end = 12.dp), fontSize = 15.sp, lineHeight = 20.sp, fontWeight = if (value == selected) FontWeight.SemiBold else FontWeight.Normal, color = c.text)
                    PuRadio(value == selected)
                }
            }
        }
    }
}

/** A text field on a soft fill; [secret] hides what is typed. */
@Composable
internal fun FieldBox(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    label: String,
    modifier: Modifier = Modifier,
    secret: Boolean = false,
    singleLine: Boolean = true,
    minHeight: Dp = 46.dp,
    keyboard: KeyboardType = if (secret) KeyboardType.Password else KeyboardType.Text,
    enabled: Boolean = true,
    fill: Color = pu.surface,
) {
    val c = pu
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = minHeight)
            .clip(RoundedCornerShape(14.dp))
            .background(fill)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart,
    ) {
        if (value.isEmpty()) Text(placeholder, fontSize = 14.5.sp, lineHeight = 20.sp, color = c.textSub, maxLines = if (singleLine) 1 else Int.MAX_VALUE)
        BasicTextField(
            value,
            onChange,
            enabled = enabled,
            singleLine = singleLine,
            visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = keyboard, autoCorrectEnabled = !secret && keyboard == KeyboardType.Text),
            textStyle = TextStyle(fontFamily = PuSans, fontSize = 14.5.sp, lineHeight = 20.sp, color = c.text),
            cursorBrush = SolidColor(c.accent),
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
        )
    }
}

@Composable
internal fun FieldLabel(text: String) {
    Text(text, Modifier.padding(start = 4.dp, top = 12.dp, bottom = 6.dp), fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, color = pu.textSub)
}

/** A card inside a page: a soft panel with padding, for forms and status blocks. */
@Composable
internal fun Card(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(SettingsGroupShape).background(pu.sunken).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

@Composable
internal fun SmallBody(text: String, color: Color = pu.textSub) {
    Text(text, fontSize = 13.sp, lineHeight = 18.sp, color = color)
}

@Composable
internal fun CardTitle(text: String) {
    Text(text, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, color = pu.text)
}

@Composable
internal fun Spinner() {
    androidx.compose.material3.CircularProgressIndicator(Modifier.size(16.dp), color = pu.text, strokeWidth = 2.dp)
}
