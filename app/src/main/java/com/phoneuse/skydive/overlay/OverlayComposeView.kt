package com.phoneuse.skydive.overlay

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.sp
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.phoneuse.app.AppGraph
import com.phoneuse.app.ThemeMode
import com.phoneuse.i18n.Lang
import com.phoneuse.overlay.OverlayLifecycleOwner
import com.phoneuse.ui.theme.PhoneUseTheme
import com.phoneuse.ui.theme.PuSans
import com.phoneuse.ui.theme.isDark

/** [content] in the app's theme, as a window of the accessibility service. Attached once, then thrown away. */
@SuppressLint("ViewConstructor")
internal class OverlayComposeView(
    service: AccessibilityService,
    private val onTouchOutside: () -> Unit = {},
    content: @Composable () -> Unit,
) : FrameLayout(service) {
    private val owner = OverlayLifecycleOwner()

    init {
        setViewTreeLifecycleOwner(owner)
        setViewTreeSavedStateRegistryOwner(owner)
        setViewTreeViewModelStoreOwner(owner)
        clipChildren = false
        addView(
            ComposeView(service).apply {
                setContent {
                    val mode by AppGraph.themeMode.collectAsState()
                    PhoneUseTheme(isDark(mode ?: ThemeMode.SYSTEM), content = content)
                }
            },
        )
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_OUTSIDE) {
            onTouchOutside()
            return true
        }
        return super.dispatchTouchEvent(event)
    }

    /** False when Android refuses the window (the service is between connections). */
    fun attach(manager: WindowManager, params: WindowManager.LayoutParams): Boolean {
        owner.resume()
        return try {
            manager.addView(this, params)
            true
        } catch (_: WindowManager.BadTokenException) {
            owner.destroy()
            false
        } catch (_: WindowManager.InvalidDisplayException) {
            owner.destroy()
            false
        }
    }

    fun detach(manager: WindowManager) {
        runCatching { manager.removeViewImmediate(this) }
        owner.destroy()
    }
}

/** Words over other apps. Korean breaks between words here, not inside one. */
internal val Reading: TextStyle
    get() = TextStyle(
        fontFamily = PuSans, fontSize = 16.sp, lineHeight = 23.sp, letterSpacing = (-0.1).sp,
        localeList = LocaleList(Lang.tag), lineBreak = LineBreak.Paragraph.copy(wordBreak = LineBreak.WordBreak.Phrase),
    )
