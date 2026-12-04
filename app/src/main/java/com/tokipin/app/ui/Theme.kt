package com.tokipin.app.ui

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.Alignment
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.tokipin.app.R
import com.tokipin.app.rules.HapticRules
import com.tokipin.app.rules.NavEvent
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle as DateTextStyle
import com.tokipin.app.AppLocale
import java.util.Locale

/** Figma 01 · 기본 팔레트 (세이지 차콜 / 다크 퍼스트). */
object Tk {
    val Canvas = Color(0xFF39453D)
    val Surface = Color(0xFF252C29)
    val Primary = Color(0xFFF3F3EC)
    val Secondary = Color(0xFFC3CDC5)
    val Focus = Color(0xFFBBD2F2)
    val OnFocus = Color(0xFF263746)
    val Muted = Color(0xFF9AA59D)
    val Card = Color(0xFF262D2A).copy(alpha = 0.92f)
    val CardBorder = Color(0x33D2DAD1)
    val GlassBorder = Color(0xA1D2DAD1)
    val Glass = Color(0x2E64716A)
    val Divider = Color(0x2ED2DAD1)
    val Danger = Color(0xFF7E4A45)
    val DangerSoft = Color(0xFF4A3632)
    val DangerText = Color(0xFFF0B8AE)
    val Sheet = Color(0xFF2E3833)
    val SheetRow = Color(0xFF3A4640)
}

/** Sage on the left, slate at the top right, warm charcoal at the bottom (Figma 01 · 세이지와 슬레이트). */
@Composable
fun TkBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    // In two panes the window draws the backdrop once; the panes stay transparent (UX v0.4 §2).
    val inPane = LocalPaneRole.current != PaneRole.SINGLE
    Box(
        if (inPane) modifier.fillMaxSize() else modifier
            .fillMaxSize()
            .background(Brush.linearGradient(listOf(Color(0xFF39453D), Color(0xFF34413B), Color(0xFF3B4A55))))
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x00000000), Color(0x9E443E39)))),
        content = content,
    )
}

/** Which part of the window a screen is drawn in (UX v0.4). */
enum class PaneRole { SINGLE, CALENDAR, DAY }

val LocalPaneRole = androidx.compose.runtime.staticCompositionLocalOf { PaneRole.SINGLE }

/**
 * The largest font scale the calendars (month and year grids, the week rail), the month rail and
 * the Material date picker follow; everything else is either a bar ([BarTextScale]) or follows the
 * system all the way ([FullTextScale]). A temporary guard, lifted per component once it copes with
 * every scale (tokipin `native-spec/proposals/responsive-layout.md`; since stage 2 the sheets,
 * menus, hints and the search field are no longer under it, calendar-large-text.md is stage 3).
 */
const val LIMITED_FONT_SCALE = com.tokipin.app.rules.Chrome.TEXT_SCALE_LIMIT

/** The density the system gave the window, with its font scale as the user set it. */
private val LocalSystemDensity = androidx.compose.runtime.staticCompositionLocalOf<androidx.compose.ui.unit.Density?> { null }

/**
 * [base] with its font scale replaced by [scale]. Built from a configuration context so Android 14's
 * non-linear font scaling is kept: a plain `Density(density, fontScale)` scales every size linearly,
 * and large titles would then grow more here than they do in [FullTextScale] at the same setting.
 */
@Composable
private fun rememberScaledDensity(base: androidx.compose.ui.unit.Density, scale: Float): androidx.compose.ui.unit.Density {
    if (scale == base.fontScale) return base
    val context = androidx.compose.ui.platform.LocalContext.current
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    return androidx.compose.runtime.remember(context, configuration, scale) {
        val scaled = android.content.res.Configuration(configuration).apply { fontScale = scale }
        androidx.compose.ui.unit.Density(context.createConfigurationContext(scaled))
    }
}

/**
 * Text inside follows the font scale up to the limit. A sheet, menu or dialog is a window of its
 * own and starts again from the system's font scale, so those of the limited group (the delete
 * sheet, menus, the date picker, the tour's sheets) set it inside their content.
 */
@Composable
fun LimitedTextScale(content: @Composable () -> Unit) {
    val current = androidx.compose.ui.platform.LocalDensity.current
    val system = LocalSystemDensity.current ?: current
    val density = rememberScaledDensity(system, minOf(system.fontScale, LIMITED_FONT_SCALE))
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides density, content = content)
}

/** Text inside follows the system font scale all the way: the records themselves and scrolling prose. */
@Composable
fun FullTextScale(content: @Composable () -> Unit) {
    val system = LocalSystemDensity.current ?: androidx.compose.ui.platform.LocalDensity.current
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides system, content = content)
}

/** Width of the pane a composable sits in; unset in one column, where it is the window's width. */
val LocalPaneWidth = androidx.compose.runtime.compositionLocalOf { androidx.compose.ui.unit.Dp.Unspecified }

/**
 * The bars at the top and bottom of a screen. In a pane narrower than 480dp their text ignores the
 * system font scale, so they keep their frame and what grows is the content between them; a wider
 * pane lets it grow up to the limit, so the bars do not look small beside enlarged content on a
 * tablet (native-spec v0.6 §1, barTextScale).
 */
@Composable
fun BarTextScale(content: @Composable () -> Unit) {
    val current = androidx.compose.ui.platform.LocalDensity.current
    val system = LocalSystemDensity.current ?: current
    val pane = LocalPaneWidth.current
    val width = if (pane != androidx.compose.ui.unit.Dp.Unspecified) pane.value
        else androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.toFloat()
    val scale = com.tokipin.app.rules.Chrome.barTextScale(width, system.fontScale)
    val density = rememberScaledDensity(system, scale)
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides density, content = content)
}

@Composable
fun TokipinTheme(content: @Composable () -> Unit) {
    val system = androidx.compose.ui.platform.LocalDensity.current
    val limited = rememberScaledDensity(system, minOf(system.fontScale, LIMITED_FONT_SCALE))
    androidx.compose.runtime.CompositionLocalProvider(
        LocalSystemDensity provides system,
        androidx.compose.ui.platform.LocalDensity provides limited,
    ) { TokipinMaterialTheme(content) }
}

@Composable
private fun TokipinMaterialTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Tk.Focus,
            onPrimary = Tk.OnFocus,
            background = Tk.Canvas,
            surface = Tk.Sheet,
            onSurface = Tk.Primary,
            onBackground = Tk.Primary,
            surfaceContainerHigh = Tk.Sheet,
            surfaceContainerHighest = Tk.SheetRow,
            onSurfaceVariant = Tk.Secondary,
            secondaryContainer = Tk.Focus,
            onSecondaryContainer = Tk.OnFocus,
        ),
        content = content,
    )
}

/**
 * DM Sans (variable, SIL OFL) for numbers and Latin. Android falls back to the system Noto Sans CJK
 * for Hangul, which matches Noto Sans KR without bundling the 10 MB font the iOS app carries.
 */
@OptIn(ExperimentalTextApi::class)
val DmSans = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map { w ->
        Font(R.font.dm_sans, weight = w, variationSettings = FontVariation.Settings(FontVariation.weight(w.weight)))
    },
)

object TkType {
    private val base = TextStyle(fontFamily = DmSans)
    val word = base.merge(fontSize = 30.sp, lineHeight = 40.sp, fontWeight = FontWeight.Medium, color = Tk.Primary)
    val itemSecondary = base.merge(fontSize = 24.sp, lineHeight = 34.sp, color = Tk.Primary)
    val title = base.merge(fontSize = 22.sp, lineHeight = 30.sp, fontWeight = FontWeight.Medium, color = Tk.Primary)
    val body = base.merge(fontSize = 16.sp, lineHeight = 24.sp, color = Tk.Primary)
    val label = base.merge(fontSize = 14.sp, lineHeight = 20.sp, color = Tk.Secondary)
    val small = base.merge(fontSize = 12.sp, lineHeight = 16.sp, color = Tk.Secondary)
}

/** Readable content width on tablets, foldables and landscape: centered, at most 640dp wide. */
val CONTENT_MAX_WIDTH = 640.dp

fun Modifier.contentColumn(): Modifier = this
    .fillMaxWidth()
    .wrapContentWidth(Alignment.CenterHorizontally)
    .widthIn(max = CONTENT_MAX_WIDTH)

fun Modifier.glass(shape: Shape = CircleShape): Modifier = this
    .clip(shape)
    .background(Tk.Glass, shape)
    .border(0.8.dp, Tk.GlassBorder, shape)

// region Dates — Figma 04 · 화면 속 표기: YYYY.MM, YYYY.MM.DD(요일), cards "DD / 요일"; weekday from the locale.

fun LocalDate.fullLabel(locale: Locale = AppLocale.format): String =
    "%04d.%02d.%02d(%s)".format(year, monthValue, dayOfMonth, dayOfWeek.getDisplayName(DateTextStyle.SHORT, locale))

/**
 * 기록한 날 card date (TP-0254, Figma 289-16838): "26 / 목", "10 / 火" in Korean, Japanese and
 * Chinese; elsewhere the language's own short form ("Thu 26", "jeu. 26", "Do., 26.").
 */
/** [fullLabel] for callers outside this package (tests). */
fun fullLabelFor(date: LocalDate, locale: Locale): String = date.fullLabel(locale)

fun LocalDate.cardLabel(locale: Locale = AppLocale.format): String =
    if (locale.language in setOf("ko", "ja", "zh")) "%d / %s".format(dayOfMonth, dayOfWeek.getDisplayName(DateTextStyle.SHORT, locale))
    else java.time.format.DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale, "EEEd"), locale).format(this)

fun YearMonth.label(): String = "%04d.%02d".format(year, monthValue)

fun searchableDate(date: LocalDate): String = "%04d.%02d.%02d".format(date.year, date.monthValue, date.dayOfMonth)

/**
 * What TalkBack reads for years and months, in the app language's own date order (handoff
 * TP-0205, TP-0247, TP-0316, TP-0341): "2026년 11월", "November 2026", "2026年11月", "noviembre de
 * 2026"… The screen keeps the design's fixed numeric headers.
 */
object DateWords {
    private fun pattern(skeleton: String): java.time.format.DateTimeFormatter {
        val locale = AppLocale.format
        return java.time.format.DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale, skeleton), locale)
    }

    fun yearMonth(month: YearMonth): String = pattern("yMMMM").format(month)

    /**
     * A whole date as TalkBack reads it (TP-0330, 0339, 0340): "2026년 11월 25일 수요일",
     * "Wednesday 25 November 2026" (en-GB), "Wednesday, November 25, 2026" (en-US)…
     */
    fun spoken(date: LocalDate): String =
        java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.FULL).withLocale(AppLocale.format).format(date)
    fun year(year: Int): String = pattern("y").format(java.time.Year.of(year))
    /** The month on its own, in the nominative/stand-alone form ("11월", "November", "ноябрь"). */
    fun month(month: YearMonth): String = pattern("LLLL").format(month)
}

// endregion

/**
 * The only place the app asks for vibration (UX v0.1 §3). Each user action reports what it did;
 * [HapticRules] turns that into at most one light selection tick, and none when the app setting is
 * off. performHapticFeedback also respects the system touch-feedback setting. Keyboards and the time
 * picker give their own feedback; the app never adds to it.
 */
class Haptics(private val view: View, private val enabled: () -> Boolean) {
    var requested = 0
        private set

    fun report(vararg events: NavEvent) {
        repeat(HapticRules.ticks(events.toList(), enabled())) {
            requested++
            totalRequested++
            val constant = if (Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.SEGMENT_TICK
            else HapticFeedbackConstants.CLOCK_TICK
            view.performHapticFeedback(constant)
        }
    }

    companion object {
        /** Ticks the app asked for since launch; read by the instrumented tests. */
        @Volatile var totalRequested = 0
    }

    /** Convenience: a committed navigation when [changed], silent otherwise. */
    fun commitIf(changed: Boolean, event: NavEvent) {
        if (changed) report(event) else report(NavEvent.RESELECT)
    }
}

val LocalHaptics = staticCompositionLocalOf<Haptics> { error("no haptics") }

/** System "remove animations": transitions snap or fade within 100 ms (UX v0.1 · settling). */
val LocalReduceMotion = staticCompositionLocalOf { false }
