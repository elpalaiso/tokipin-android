package com.tokipin.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.tappableElement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.drawText
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tokipin.app.AppLocale
import com.tokipin.app.R
import com.tokipin.app.data.Entry
import com.tokipin.app.data.EntryKind
import com.tokipin.app.rules.CalendarRules
import com.tokipin.app.rules.Level
import com.tokipin.app.rules.NavEvent
import com.tokipin.app.rules.UxSpec
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle as DateTextStyle
import java.time.temporal.TemporalAdjusters

/** Week start follows the device region (UX v0.1 §4), weekday names the app language. */
private fun firstDayOfWeek(): DayOfWeek = AppLocale.firstDayOfWeek
private fun LocalDate.weekStart(): LocalDate = with(TemporalAdjusters.previousOrSame(firstDayOfWeek()))
private fun weekdays(): List<DayOfWeek> = (0L until 7L).map { firstDayOfWeek().plus(it) }
private fun DayOfWeek.short(): String = getDisplayName(DateTextStyle.NARROW, AppLocale.format)

/** Month cells keep a 96dp minimum (same as iOS 96pt) and grow with larger text. */
private val MONTH_CELL_MIN = 96.dp
/** Room under the day's content for the floating 오늘 / + buttons. */
private val DAY_BOTTOM_CONTROLS = 96.dp
private val MONTH_TITLE = 38.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowseScreen(vm: AppViewModel, showUsageHint: Boolean) {
    val haptics = LocalHaptics.current
    val reduceMotion = LocalReduceMotion.current
    val scope = rememberCoroutineScope()
    // Open menus survive activity recreation (rotation, fold/unfold, resize; UX v0.4 §5).
    var dayMenuFor by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    // Right-click menu (v0.4 §6.3): the date or month under the pointer, and where to show it.
    var contextMenu by remember { mutableStateOf<Pair<Any, Offset>?>(null) }
    val pinchTargets = remember { PinchTargets() }
    // Live pinch: the content scales around the first finger midpoint; on release the next view
    // eases in from that same point (or settles back on cancel).
    val scale = remember { Animatable(1f) }
    val alpha = remember { Animatable(1f) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    // UX v0.4: in two panes this screen is drawn twice, as the calendar pane (the level it shows)
    // and as the day pane (always the selected day). One column keeps the v0.3 screen.
    val role = LocalPaneRole.current
    val shown = when (role) {
        PaneRole.SINGLE -> vm.level
        PaneRole.CALENDAR -> vm.calendarLevel
        PaneRole.DAY -> Level.DAILY
    }

    when (role) {
        PaneRole.SINGLE -> BackHandler(enabled = vm.level == Level.DAILY || (vm.level != Level.YEAR && !vm.journal.isEmpty)) {
            haptics.commitIf(vm.goUp(), NavEvent.LEVEL_COMMIT)
        }
        // Back goes up from the calendar pane's level; from the year view it leaves the app.
        PaneRole.CALENDAR -> BackHandler(enabled = vm.calendarLevel != Level.YEAR) {
            haptics.commitIf(vm.goUp(), NavEvent.LEVEL_COMMIT)
        }
        PaneRole.DAY -> Unit
    }

    // The listener lives as long as the screen; it must read the level and motion setting of now,
    // not of the first frame (a pinch after the level changed eased in the wrong direction).
    val currentShown by rememberUpdatedState(shown)
    val currentReduceMotion by rememberUpdatedState(reduceMotion)
    val listener = remember(vm) {
        object : PinchListener {
            override fun onStart(origin0: Offset) { origin = origin0 }
            override fun onScale(scale0: Float) {
                scope.launch { scale.snapTo(if (currentReduceMotion) 1f else scale0.coerceIn(0.5f, 2f)) }
            }
            override fun onCancel() {
                scope.launch { scale.animateTo(1f, tween(if (currentReduceMotion) 0 else UxSpec.CANCEL_MS)) }
            }
            override fun onEnd(next: Level, target: Any?, origin: Offset) {
                val zoomIn = next.ordinal > currentShown.ordinal
                val changed = vm.pinchTo(next, target, origin.y)
                if (!changed) { onCancel(); return }
                haptics.report(NavEvent.LEVEL_COMMIT)
                scope.launch {
                    if (currentReduceMotion) {
                        scale.snapTo(1f)
                        alpha.snapTo(0f)
                        alpha.animateTo(1f, tween(UxSpec.REDUCED_MOTION_FADE_MS))
                    } else {
                        // The new level starts slightly smaller (zoom in) or larger (zoom out) around the
                        // same point and settles to 1×, so the pinched date grows or shrinks into place.
                        scale.snapTo(if (zoomIn) 0.82f else 1.2f)
                        alpha.snapTo(0.4f)
                        launch { alpha.animateTo(1f, tween(UxSpec.COMMIT_MS)) }
                        scale.animateTo(1f, tween(UxSpec.COMMIT_MS))
                    }
                }
            }
        }
    }

    TkBackground {
        CompositionLocalProvider(LocalPinchTargets provides pinchTargets) {
            Column(Modifier.fillMaxSize().contentColumn().statusBarsPadding()) {
                // A short window (split screen, a small landscape window): the tour's button sits beside
                // its hint instead of on a row of its own, or the day view's week rail is pushed under
                // the floating buttons.
                val shortTour = vm.tour != null && androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 480
                    && LocalCloseDeveloperReplay.current == null // the replay's × stays on the row above
                if (!shortTour) SampleControls(vm)
                BrowseTopBar(vm, role, shown, onDayMenu = { dayMenuFor = vm.selectedDate })
                // Hints are prose: they follow the system text size all the way (responsive-layout stage 2).
                // At the top of the row: the bottom corners belong to the floating buttons.
                Row(verticalAlignment = Alignment.Top) {
                    FullTextScale {
                        Column(Modifier.weight(1f)) {
                            if (showUsageHint) UsageLaterHint()
                            vm.tour?.let { tour ->
                                SampleReceipt(tour)
                                SampleHint(vm, tour.cue.message)
                            }
                        }
                    }
                    if (shortTour) Box(Modifier.padding(end = 16.dp, top = 2.dp)) { SampleControls(vm, inline = true) }
                }
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .onSizeChanged { boxSize = it }
                        .then(Modifier.onGloballyPositioned { pinchTargets.viewport = it })
                        .testTag("level_${shown.name}")
                        // Measure the pinch outside the scaling layer, so the live zoom never feeds back
                        // into the measured finger spread. The day pane takes no pinch (v0.4 §4).
                        .then(if (role == PaneRole.DAY) Modifier else Modifier.pinchLevels(
                            level = { if (role == PaneRole.CALENDAR) vm.calendarLevel else vm.level },
                            targets = pinchTargets,
                            preferred = { vm.selectedDate },
                            listener = listener,
                        ).ctrlWheelLevels(
                            // Ctrl + wheel changes the level like a pinch, from the date under the pointer.
                            level = { if (role == PaneRole.CALENDAR) vm.calendarLevel else vm.level },
                            targets = pinchTargets,
                            preferred = { vm.selectedDate },
                        ) { next, target -> haptics.commitIf(vm.pinchTo(next, target, null), NavEvent.LEVEL_COMMIT) })
                        .onSecondaryClick { position ->
                            val target: Any? = if (shown == Level.DAILY) vm.selectedDate
                            else pinchTargets.viewport?.takeIf { it.isAttached }?.localToRoot(position)?.let { pinchTargets.at(it, vm.selectedDate) }
                            if (target != null) contextMenu = target to position
                        }
                        .graphicsLayer {
                            scaleX = scale.value; scaleY = scale.value
                            this.alpha = alpha.value
                            transformOrigin = if (boxSize.width > 0) TransformOrigin(
                                (origin.x / boxSize.width).coerceIn(0f, 1f),
                                (origin.y / boxSize.height).coerceIn(0f, 1f),
                            ) else TransformOrigin.Center
                        },
                ) {
                    when {
                        vm.journal.isEmpty && (shown == Level.RECORDS || shown == Level.YEAR) -> EmptyHome(vm)
                        shown == Level.DAILY -> DailyView(vm)
                        shown == Level.RECORDS -> RecordsView(vm, onLongPress = { dayMenuFor = it })
                        // Large text stage 3: the calendars follow the system font scale all the way
                        // and change their cells by measured width (Y-C, M-A) instead of a cap.
                        shown == Level.MONTH -> FullTextScale { MonthView(vm) }
                        else -> FullTextScale { YearView(vm) }
                    }
                    contextMenu?.let { (target, at) ->
                        ContextMenu(vm, target, at, boxSize.height, onDeleteDay = { dayMenuFor = it }) { contextMenu = null }
                    }
                }
            }
        }
        if (role == PaneRole.SINGLE && vm.journal.isEmpty && (vm.level == Level.RECORDS || vm.level == Level.YEAR)) PeekRabbit()
        BottomActions(vm, role, shown)
    }

    dayMenuFor?.let { date ->
        val count = vm.journal.itemsOn(date).size
        if (count == 0) { dayMenuFor = null; return@let }
        // Deletes every fragment of this day at once (and its story); TalkBack hears the date with
        // it, so it is never confused with deleting one fragment in the editor.
        val deleteText = if (vm.journal.storyOn(date) != null) pluralStringResource(R.plurals.delete_day_with_story, count, count)
        else pluralStringResource(R.plurals.delete_day, count, count)
        DeleteConfirmSheet(date, count, deleteText, onDelete = { vm.deleteDay(date); dayMenuFor = null }, onDismiss = { dayMenuFor = null })
    }
}

/**
 * 이날 기록 삭제 (Figma 561:7337), also used before ✓ takes a day's last fragment and its story
 * (Figma 12 · 이야기 5): the date as yyyy.MM.dd, the glass delete capsule in danger text, and 취소
 * below it. The first focus is 취소 so a stray Enter never deletes (Figma 04). The text follows the
 * system size all the way (responsive-layout stage 2), so the sheet scrolls when it no longer fits.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DeleteConfirmSheet(
    date: LocalDate,
    count: Int,
    deleteText: String,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
    deleteTag: String = "deleteDay",
    cancelTag: String = "cancelDayDelete",
) {
    val (sheetWidth, sheetPlace) = rememberSheetPlacement()
    ModalBottomSheet(
        // Never across a separating fold (v0.4 §6.3).
        sheetMaxWidth = sheetWidth, modifier = sheetPlace,
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Tk.Sheet,
        shape = RoundedCornerShape(topStart = 25.dp, topEnd = 25.dp),
        dragHandle = {
            Box(Modifier.padding(top = 10.dp).size(38.dp, 4.dp).background(Tk.Handle, RoundedCornerShape(2.dp)))
        },
    ) { FullTextScale {
        val cancelFocus = remember { FocusRequester() }
        val sheet = com.tokipin.app.rules.Chrome.deleteDaySheet(date, count)
        var cancelFocused by remember { mutableStateOf(false) }
        // The sheet's window may not take focus on the first frame (it is still opening): ask again
        // for a moment until 취소 holds it.
        LaunchedEffect(date) {
            if (sheet.initialFocusOnCancel) repeat(20) {
                if (cancelFocused) return@LaunchedEffect
                runCatching { cancelFocus.requestFocus() }
                kotlinx.coroutines.delay(50)
            }
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 22.dp).padding(top = 18.dp, bottom = 24.dp)) {
            Text(sheet.title, style = TkType.title.copy(fontSize = 23.sp, lineHeight = 33.sp, fontWeight = FontWeight.Bold),
                modifier = Modifier.semantics { heading(); contentDescription = DateWords.spoken(date) })
            Spacer(Modifier.height(18.dp))
            Row(
                Modifier.fillMaxWidth().heightIn(min = com.tokipin.app.rules.Chrome.DELETE_BUTTON_HEIGHT.dp)
                    .glassButton(onDelete, RoundedCornerShape(26.dp))
                    .semantics(mergeDescendants = true) { contentDescription = DateWords.spoken(date) + ", " + deleteText }
                    .testTag(deleteTag)
                    .padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                TkIcon(R.drawable.ic_trash, tint = GlassTokens.dangerText, size = 19.dp)
                Spacer(Modifier.width(9.dp))
                Text(deleteText, style = GlassLabel.copy(color = GlassTokens.dangerText))
            }
            Spacer(Modifier.height(11.dp))
            GlassCapsule(
                stringResource(R.string.cancel), onDismiss,
                Modifier.fillMaxWidth().heightIn(min = com.tokipin.app.rules.Chrome.CANCEL_BUTTON_HEIGHT.dp)
                    .focusRequester(cancelFocus).onFocusChanged { cancelFocused = it.isFocused }.testTag(cancelTag),
                color = GlassTokens.cancelText,
            )
        }
    } }
}

/**
 * Right-click menu on a date (open it, add or edit its records, delete the day) or, in the year
 * view, a month (open it). Same actions as tapping, "+"/pencil and the day menu.
 */
@Composable
private fun ContextMenu(vm: AppViewModel, target: Any, at: Offset, boxHeight: Int, onDeleteDay: (LocalDate) -> Unit, dismiss: () -> Unit) {
    val haptics = LocalHaptics.current
    val density = LocalDensity.current
    val offset = with(density) { androidx.compose.ui.unit.DpOffset(at.x.toDp(), (at.y - boxHeight).toDp()) }
    DropdownMenu(expanded = true, onDismissRequest = dismiss, offset = offset, containerColor = Tk.Sheet, shape = RoundedCornerShape(18.dp)) { FullTextScale {
        when (target) {
            is LocalDate -> {
                val count = vm.journal.itemsOn(target).size
                DropdownMenuItem(
                    text = { Text(target.fullLabel(), style = TkType.body) },
                    modifier = Modifier.testTag("contextOpen"),
                    onClick = { dismiss(); haptics.commitIf(vm.openDay(target), NavEvent.TAP_DATE) },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(if (count > 0) R.string.cd_edit_day else R.string.cd_new_record), style = TkType.body) },
                    modifier = Modifier.testTag("contextEdit"),
                    onClick = { dismiss(); vm.openEditor(target, focus = count == 0) },
                )
                if (count > 0) DropdownMenuItem(
                    text = { Text(pluralStringResource(R.plurals.delete_day, count, count), style = TkType.body.copy(color = Tk.DangerText)) },
                    modifier = Modifier.testTag("contextDelete"),
                    onClick = { dismiss(); onDeleteDay(target) },
                )
            }
            is YearMonth -> DropdownMenuItem(
                text = { Text(com.tokipin.app.rules.DateHeaders.month(target), style = TkType.body) },
                modifier = Modifier.testTag("contextOpen"),
                onClick = { dismiss(); haptics.commitIf(vm.openMonth(target), NavEvent.LEVEL_COMMIT) },
            )
        }
    } }
}

private fun Level.viewName(): Int = when (this) {
    Level.DAILY -> R.string.view_daily
    Level.RECORDS -> R.string.view_records
    Level.MONTH -> R.string.view_month
    Level.YEAR -> R.string.view_year
}

@Composable
private fun BrowseTopBar(vm: AppViewModel, role: PaneRole, shown: Level, onDayMenu: () -> Unit) {
    val haptics = LocalHaptics.current
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    // Figma 08 (561:7249): the date of the view sits in the "<" capsule on the left (day:
    // year.month, 기록한 날 and month: the year, year: none and no capsule). The day pane of two
    // panes shows its year.month read-only; going up belongs to the calendar pane.
    val title: String? = when (shown) {
        Level.DAILY -> com.tokipin.app.rules.DateHeaders.day(vm.selectedDate)
        Level.RECORDS -> com.tokipin.app.rules.DateHeaders.recordedDays(vm.recordedMonth)
        Level.MONTH -> com.tokipin.app.rules.DateHeaders.month(vm.visibleMonth)
        Level.YEAR -> com.tokipin.app.rules.DateHeaders.year(vm.visibleMonth.year)
    }
    val spoken = when (shown) {
        Level.DAILY -> DateWords.yearMonth(YearMonth.from(vm.selectedDate))
        Level.RECORDS -> DateWords.year(vm.recordedMonth.year)
        Level.MONTH -> DateWords.year(vm.visibleMonth.year)
        Level.YEAR -> ""
    }
    val fromSearch = role == PaneRole.SINGLE && vm.openedFromSearch && vm.level == Level.DAILY
    val upName = vm.upTarget.takeIf { role != PaneRole.DAY }?.let { stringResource(it.viewName()) }
    val dayMore = shown == Level.DAILY && role != PaneRole.CALENDAR && vm.journal.itemsOn(vm.selectedDate).isNotEmpty()
    TopBarRow(
        modifier = Modifier.testTag("topBar"),
        leading = {
            when {
                role == PaneRole.DAY -> if (title != null) Text(
                    title, style = GlassLabel.copy(fontSize = 18.sp, lineHeight = 26.sp, color = Tk.Primary), maxLines = 1,
                    modifier = Modifier.padding(start = 6.dp).testTag("headerTitle").semantics { heading(); contentDescription = spoken },
                )
                fromSearch || upName != null -> {
                    val description = if (fromSearch) stringResource(R.string.search_results) else stringResource(R.string.cd_back_to, upName!!)
                    GlassBackCapsule(
                        label = title,
                        description = listOf(description, spoken).filter { it.isNotEmpty() }.joinToString(", "),
                        onClick = { if (fromSearch) vm.goUp() else haptics.commitIf(vm.goUp(), NavEvent.LEVEL_COMMIT) },
                        modifier = Modifier.testTag(if (fromSearch) "searchReturn" else "backButton"),
                        labelModifier = Modifier.testTag("headerTitle"),
                    )
                }
            }
        },
        trailing = {
            // One capsule: 보기 · 검색 · 설정, and 이날 더보기 last on a day with records. In two
            // panes it sits on the day pane (Figma 09 · 어느 칸에 무엇이).
            if (role != PaneRole.CALENDAR) GlassToolbar(Modifier.testTag("browseTools")) {
                Box {
                    ToolbarButton(R.drawable.ic_views, stringResource(R.string.cd_view_menu), { menuOpen = true }, Modifier.testTag("viewMenu"))
                    ViewMenu(vm, role, shown, menuOpen, onDismiss = { menuOpen = false }) { lvl ->
                        menuOpen = false
                        haptics.commitIf(vm.changeLevel(lvl), NavEvent.LEVEL_COMMIT)
                    }
                }
                ToolbarButton(R.drawable.ic_search, stringResource(R.string.cd_search), vm::openSearch, Modifier.testTag("openSearch"))
                ToolbarButton(R.drawable.ic_gear, stringResource(R.string.settings), vm::openSettings, Modifier.testTag("openSettings"))
                if (dayMore) ToolbarButton(R.drawable.ic_more, stringResource(R.string.cd_day_menu), onDayMenu, Modifier.testTag("dayMore"))
            }
        },
    )
}

/** "< 2026.11": the arrow and the date stay one button, also with large text (Figma 08 · Compose 조작). */
/**
 * 보기 menu (Figma 594:28693): the four levels, the current one checked at the start. Two panes
 * list only the calendar pane's levels. 설정 has its own button now.
 */
@Composable
private fun ViewMenu(vm: AppViewModel, role: PaneRole, shown: Level, expanded: Boolean, onDismiss: () -> Unit, onPick: (Level) -> Unit) {
    // Two panes: the menu changes the calendar pane, so its current level is the checked one.
    val current = if (role == PaneRole.SINGLE) shown else vm.calendarLevel
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        containerColor = Tk.Sheet,
        shape = RoundedCornerShape(18.dp),
    ) { FullTextScale {
        listOf(
            Triple(Level.DAILY, R.string.view_daily, R.drawable.ic_view_day),
            Triple(Level.RECORDS, R.string.view_records, R.drawable.ic_view_bento),
            Triple(Level.MONTH, R.string.view_month, R.drawable.ic_view_month),
            Triple(Level.YEAR, R.string.view_year, R.drawable.ic_view_year),
        ).filter { (lvl) -> role == PaneRole.SINGLE || lvl in com.tokipin.app.rules.Adaptive.CALENDAR_MENU }.forEach { (lvl, label, icon) ->
            val isCurrent = current == lvl
            DropdownMenuItem(
                text = { Text(stringResource(label), style = TkType.body) },
                leadingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(18.dp)) { if (isCurrent) TkIcon(R.drawable.ic_check, size = 18.dp) }
                        Spacer(Modifier.width(8.dp))
                        TkIcon(icon, size = 20.dp)
                    }
                },
                modifier = Modifier.semantics { selected = isCurrent }.testTag("menu_${lvl.name}"),
                onClick = { onPick(lvl) },
            )
        }
    } }
}

/**
 * The leading capsule and the toolbar on one line; when they would come within 8dp of each other
 * (large text, narrow pane) the toolbar moves to its own line under the capsule instead of
 * squeezing either (v0.6 dateHeaderRow, by the measured widths).
 */
@Composable
private fun TopBarRow(leading: @Composable () -> Unit, trailing: @Composable () -> Unit, modifier: Modifier = Modifier) = BarTextScale {
    androidx.compose.ui.layout.SubcomposeLayout(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) { c ->
        val loose = c.copy(minWidth = 0, minHeight = 0)
        val ld = subcompose("leading", leading).map { it.measure(loose) }
        var tr = subcompose("trailing", trailing).map { it.measure(loose) }
        val ldW = ld.maxOfOrNull { it.width } ?: 0
        var trW = tr.maxOfOrNull { it.width } ?: 0
        val w = c.maxWidth
        // The row sits inside the 16dp edge insets, so the pane is that much wider than `w`.
        val edge = com.tokipin.app.rules.Chrome.EDGE_INSET
        // Short of one row the tools stand closer (each 48dp slot down to 36dp) before they take a
        // second row (v0.6 dateHeaderRow).
        val slot = 48.dp.roundToPx()
        val tools = trW / slot
        val spec = com.tokipin.app.rules.Chrome.dateHeaderRow(
            w.toDp().value + 2 * edge, ldW.toDp().value, trW.toDp().value, (TOOL_SLOT_MIN * tools).value,
        )
        if (tools > 0 && spec.toolsWidth < trW.toDp().value) {
            tr = subcompose("trailingTight") {
                androidx.compose.runtime.CompositionLocalProvider(LocalToolSlot provides (spec.toolsWidth / tools).dp, content = trailing)
            }.map { it.measure(loose) }
            trW = tr.maxOfOrNull { it.width } ?: 0
        }
        val ldH = ld.maxOfOrNull { it.height } ?: 0
        val trH = tr.maxOfOrNull { it.height } ?: 0
        val row = 48.dp.roundToPx()
        val oneLine = trW == 0 || spec.toolsRow == 1
        val height = if (oneLine) maxOf(row, ldH, trH) else ldH + 8.dp.roundToPx() + trH
        layout(w, height) {
            if (oneLine) {
                ld.forEach { it.place(0, (height - it.height) / 2) }
                tr.forEach { it.place(w - it.width, (height - it.height) / 2) }
            } else {
                ld.forEach { it.place(0, 0) }
                tr.forEach { it.place(w - it.width, ldH + 8.dp.roundToPx()) }
            }
        }
    }
}

@Composable
private fun BoxScope.BottomActions(vm: AppViewModel, role: PaneRole, shown: Level) {
    val haptics = LocalHaptics.current
    BarTextScale { Column(
        Modifier.align(Alignment.BottomCenter).contentColumn().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // The undo notice sits under the day pane in two panes (v0.4 §3).
        if (role != PaneRole.CALENDAR) vm.undo?.let { UndoBar(it) }
        val clearForStory = role != PaneRole.CALENDAR && storyStepClearsBottom(vm)
        if (!clearForStory && (!vm.journal.isEmpty || shown == Level.DAILY || shown == Level.MONTH)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                // Today keeps the view and is silent (UX v0.1 §3). Two panes: in the calendar pane.
                if (role != PaneRole.DAY) GlassCapsule(stringResource(R.string.today), onClick = { vm.goToday(); haptics.report(NavEvent.TODAY) }, modifier = Modifier.testTag("todayButton"))
                Spacer(Modifier.weight(1f))
                if (role == PaneRole.CALENDAR) return@Row
                // Daily: "+" opens an empty day; a filled day shows one pencil that opens all of its
                // fragments with the keyboard closed. Other views keep "+". Figma: a 52 × 48 capsule.
                val filled = shown == Level.DAILY && vm.journal.itemsOn(vm.selectedDate).isNotEmpty()
                if (filled) {
                    GlassIconCapsule(R.drawable.ic_pencil, stringResource(R.string.cd_edit_day), { vm.openEditor(vm.selectedDate, focus = false) }, Modifier.testTag("editDay"))
                } else {
                    GlassIconCapsule(R.drawable.ic_plus, stringResource(R.string.cd_new_record), { vm.openEditor() }, Modifier.testTag("addRecord"))
                }
            }
        }
    } }
}

/**
 * At large text the guide and the week rail leave the day little room, and the floating 오늘 / ✎
 * buttons would cover the story the tour's story step points at: they step aside for that step.
 */
@Composable
private fun storyStepClearsBottom(vm: AppViewModel): Boolean =
    vm.tour?.pointsAtStory(vm, vm.selectedDate) == true &&
        androidx.compose.ui.platform.LocalConfiguration.current.fontScale >= com.tokipin.app.rules.LargeText.STORY_STEP_CLEAR_SCALE

@Composable
private fun EmptyHome(vm: AppViewModel) {
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 24.dp, vertical = 24.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Text(stringResource(R.string.home_empty), style = TkType.title)
            GlassCapsule(
                stringResource(R.string.home_first_record), onClick = { vm.openEditor(com.tokipin.app.rules.AppClock.today()) },
                leading = R.drawable.ic_plus, style = GlassLabel.copy(fontWeight = FontWeight.Medium, fontSize = 15.sp),
            )
        }
    }
}

/**
 * The rabbit peeks in from the screen's bottom-right corner (Figma 01 · 토끼는 모서리에서 빼꼼), on the
 * whole screen even when the content column is narrower (tablets). Same rule as iOS: 52% of the
 * screen width (170–300dp), shifted right by 6% of its size, its bottom on the screen edge. With
 * 3-button navigation it sits above the buttons so they never cover its eyes.
 */
@Composable
private fun BoxScope.PeekRabbit() {
    val density = LocalDensity.current
    val buttons = with(density) { WindowInsets.tappableElement.getBottom(density).toDp() }
    BoxWithConstraints(Modifier.align(Alignment.BottomEnd).fillMaxSize(), contentAlignment = Alignment.BottomEnd) {
        val side = (maxWidth * 0.52f).coerceIn(170.dp, 300.dp)
        // The glass rabbit takes the old square's body width (321 of 360) at the same bottom right.
        val width = side * RABBIT_IN_SQUARE
        GlassRabbit(
            Modifier.padding(bottom = buttons).offset(x = side * 0.06f)
                .size(width, width * (RabbitArt.HEIGHT / RabbitArt.WIDTH)),
        )
    }
}

/** Places list item [index] so its top sits [y] px below the list top (pinch continuity). */
private suspend fun LazyListState.placeAt(index: Int, y: Float?, innerOffset: Float = 0f) {
    scrollToItem(index)
    if (y != null) scrollBy(-(y - innerOffset))
    else if (innerOffset > 0f) scrollBy(innerOffset - 24f)
}

/**
 * Remembers this list's position for its level and, on appearing, either restores it (back from a
 * day) or brings the selected date to the pinch point / default spot.
 */
@Composable
private fun TrackScroll(vm: AppViewModel, level: Level, state: LazyListState, anchor: suspend (Float?) -> Unit) {
    // A request is placed once. After a recreation (language or font size change) the restored list
    // keeps where the person scrolled instead of jumping back to the selected date (UX v0.4 §5).
    var placed by rememberSaveable { mutableStateOf(-1) }
    LaunchedEffect(vm.focusRequest) {
        if (placed == vm.focusRequest) return@LaunchedEffect
        placed = vm.focusRequest
        val saved = vm.savedScroll(level)
        val entry = vm.entry
        // The same request already placed by the list this one replaces: the layout changed (one
        // column ↔ two panes builds the calendar anew), so it picks up where that list was (§5).
        val layoutChange = vm.placedRequest(level) == vm.focusRequest
        vm.markPlaced(level, vm.focusRequest)
        if ((layoutChange || entry is AppViewModel.ListEntry.Restore) && saved != null) state.scrollToItem(saved.index, saved.offset)
        else anchor((entry as? AppViewModel.ListEntry.Anchor)?.y)
    }
    // Two panes: following the day pane moves this list only as far as needed (§4, 7efb087) —
    // not when the date (the month in the year view) is already visible, nor while a finger moves it.
    val targets = LocalPinchTargets.current
    var followed by rememberSaveable { mutableStateOf(vm.followRequest) }
    LaunchedEffect(vm.followRequest) {
        if (followed == vm.followRequest) return@LaunchedEffect
        followed = vm.followRequest
        if (state.isScrollInProgress) return@LaunchedEffect
        val key: Any = if (level == Level.YEAR) YearMonth.from(vm.selectedDate) else vm.selectedDate
        if (targets.isVisible(key)) return@LaunchedEffect
        anchor(null)
        // The list moved by program, so its scroll collector did not report the month: the title
        // (the year in view) follows here. Unmoved lists keep theirs.
        vm.scrolledTo(YearMonth.from(vm.selectedDate))
    }
    DisposableEffect(state) {
        onDispose {
            vm.rememberScroll(level, AppViewModel.ScrollPos(state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset))
        }
    }
}

// region Daily

@Composable
private fun DailyView(vm: AppViewModel) {
    val haptics = LocalHaptics.current
    val reduceMotion = LocalReduceMotion.current
    val date = vm.selectedDate
    Column(Modifier.fillMaxSize()) {
        // Week rail: ±1 week, keeping the weekday (UX v0.1 §2). Large text (stage 3, W-B): the
        // circles grow with the text and the rail shows 5 or 3 days, centred on the selected one,
        // once 7 no longer fit; a swipe then moves by that many days.
        FullTextScale {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val need = rememberWeekRailNeed()
                val days = com.tokipin.app.rules.LargeText.weekRailDays((maxWidth - WEEK_RAIL_EDGE * 2).value, need)
                SwipePager(
                    page = com.tokipin.app.rules.LargeText.weekRailStart(date, days, date.weekStart()),
                    neighbor = { start, d -> if (days >= 7) start.plusWeeks(d.toLong()) else start.plusDays(days.toLong() * d) },
                    onCommit = { dir -> if (vm.selectDay(com.tokipin.app.rules.LargeText.weekRailStep(date, days, dir))) haptics.report(NavEvent.WEEK_SWIPE_COMMIT) },
                    reduceMotion = reduceMotion,
                    modifier = Modifier.fillMaxWidth().testTag("weekRail"),
                ) { start ->
                    WeekRow(start, days, date) { day -> haptics.commitIf(vm.selectDay(day), NavEvent.TAP_DATE) }
                }
            }
        }
        HorizontalDivider(color = Tk.Divider, modifier = Modifier.padding(horizontal = 20.dp))
        // Day body: ±1 day; the neighbouring days sit beside it and follow the finger 1:1.
        SwipePager(
            page = date,
            neighbor = { d, step -> d.plusDays(step.toLong()) },
            onCommit = { dir -> if (vm.selectDay(date.plusDays(dir.toLong()))) haptics.report(NavEvent.DAY_SWIPE_COMMIT) },
            reduceMotion = reduceMotion,
            modifier = Modifier.fillMaxSize().testTag("dayBody"),
        ) { shown -> DayBody(vm, shown) }
    }
}

@Composable
private fun DayBody(vm: AppViewModel, shown: LocalDate) {
    val items = vm.journal.itemsOn(shown)
    if (items.isEmpty()) {
        // Empty day: the shared rabbit card, read once by TalkBack; "+" below opens this day.
        EmptyStateArea(stringResource(R.string.day_empty), tag = "dayEmpty_$shown")
        return
    }
    val scroll = rememberScrollState()
    val pointed = vm.tour?.pointsAtStory(vm, shown) == true
    // The highlight's top and bottom in the scroll content, px (v0.12 tourStoryReveal's target).
    var ringSpan by remember { mutableStateOf<Pair<Float, Float>?>(null) }
    var blockTop by remember { mutableStateOf(0f) }
    val reduceMotion = LocalReduceMotion.current
    val density = LocalDensity.current
    val clearBottom = storyStepClearsBottom(vm)
    // Entering the story step scrolls once so the highlight shows whole (reduced motion: at once).
    // Again when the viewport changes: the guide bubble above the day appears a frame later and,
    // at large text, takes much of the screen.
    LaunchedEffect(pointed, ringSpan != null, scroll.viewportSize) {
        val (top, bottom) = ringSpan ?: return@LaunchedEffect
        if (!pointed) return@LaunchedEffect
        val px = density.density
        val reveal = com.tokipin.app.rules.TourStory.reveal(
            (blockTop + top) / px, (blockTop + bottom) / px,
            // The view ends above the floating 오늘 / + buttons, not behind them.
            scroll.value / px, (scroll.value + scroll.viewportSize) / px - (if (clearBottom) 0f else DAY_BOTTOM_CONTROLS.value), reduceMotion,
        )
        if (reveal.scrollBy <= 0f) return@LaunchedEffect
        val to = (scroll.value + reveal.scrollBy * px).toInt().coerceIn(0, scroll.maxValue)
        if (reveal.animated) scroll.animateScrollTo(to) else scroll.scrollTo(to)
    }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(horizontal = 20.dp, vertical = 20.dp)
            .padding(bottom = DAY_BOTTOM_CONTROLS),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items.forEach { entry ->
            FullTextScale { DailyItem(entry = entry, highlighted = vm.highlightId == entry.id) }
        }
        // 이야기: under the last fragment, the whole story, or one faint line to write it.
        FullTextScale {
            StoryBlock(
                story = vm.journal.storyOn(shown),
                highlighted = vm.highlightId == AppViewModel.STORY_HIGHLIGHT && shown == vm.selectedDate,
                tag = shown.toString(),
                guided = pointed,
                onRing = { top, bottom -> ringSpan = top to bottom },
                modifier = Modifier.onPlaced { c ->
                    // In scroll content: the column's own 20 top padding comes first; the ring is
                    // measured below the block's 16 top gap.
                    blockTop = c.positionInParent().y + with(density) { (20.dp + 16.dp).toPx() }
                },
            ) { vm.openStory(shown) }
        }
    }
}

/**
 * v0.8 `storyEntry` · 일간: a saved story reads in body text (16/27, smaller than the fragments),
 * every line break kept and never cut; the day scrolls when it is long. Without one (a draft
 * included) a faint "이날의 이야기 쓰기" line, at least 48 high and as wide as a fragment row.
 * Both open the story editor.
 */
@Composable
private fun StoryBlock(
    story: String?,
    highlighted: Boolean,
    tag: String,
    guided: Boolean = false,
    onRing: (top: Float, bottom: Float) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
    onOpen: () -> Unit,
) {
    val shape = RoundedCornerShape(10.dp)
    val editLabel = stringResource(R.string.item_edit)
    // The story text's bounds inside this block, px (for the story step's highlight).
    var textBounds by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    val density = LocalDensity.current
    val inner = with(density) { 4.dp.toPx() }
    // v0.12 tourStoryTarget: around the story at 8 outside its text, or the faint row's tap area
    // (338 wide at most, the row's height). Width 2, radius 12, not scaled with the text size.
    fun ring(size: androidx.compose.ui.geometry.Size): androidx.compose.ui.geometry.Rect = with(density) {
        val t = textBounds
        if (story != null && t != null) {
            val inset = com.tokipin.app.rules.TourStory.STORY_INSET.dp.toPx()
            androidx.compose.ui.geometry.Rect(t.left + inner - inset, t.top - inset, t.right + inner + inset, t.bottom + inset)
        } else androidx.compose.ui.geometry.Rect(0f, 0f, minOf(size.width, com.tokipin.app.rules.TourStory.PROMPT_WIDTH.dp.toPx()), size.height)
    }
    Box(
        modifier
            // 20 below the last fragment row: 16 here plus the column's 4.
            .padding(top = 16.dp)
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .onSizeChanged { if (guided && story == null) ring(androidx.compose.ui.geometry.Size(it.width.toFloat(), it.height.toFloat())).let { r -> onRing(r.top, r.bottom) } }
            // Story step of the sample tour (Figma 750:286): drawn before the clip, so the ring may
            // sit outside the block.
            .then(if (guided) Modifier.drawBehind {
                val r = ring(size)
                val w = com.tokipin.app.rules.TourStory.HIGHLIGHT_WIDTH.dp.toPx()
                drawRoundRect(
                    color = Tk.Focus.copy(alpha = 0.85f),
                    topLeft = androidx.compose.ui.geometry.Offset(r.left + w / 2, r.top + w / 2),
                    size = androidx.compose.ui.geometry.Size(r.width - w, r.height - w),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(com.tokipin.app.rules.TourStory.HIGHLIGHT_RADIUS.dp.toPx()),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(w),
                )
            } else Modifier)
            .clip(shape)
            .then(if (highlighted) Modifier.background(Tk.SheetRow.copy(alpha = 0.7f)).border(1.dp, Tk.Focus.copy(alpha = 0.7f), shape) else Modifier)
            .then(
                if (story != null) {
                    val spoken = stringResource(R.string.cd_story, story)
                    Modifier.clickable(role = Role.Button, onClickLabel = editLabel, onClick = onOpen)
                        .semantics(mergeDescendants = true) { contentDescription = spoken }
                } else Modifier.clickable(role = Role.Button, onClick = onOpen),
            )
            // Left edge with the fragment text (DailyItem starts at 4).
            .padding(horizontal = 4.dp)
            .testTag(if (story != null) "dayStory_$tag" else "writeStory_$tag"),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (story != null) Text(story, style = StoryStyle.copy(color = Tk.Primary.copy(alpha = STORY_TEXT_ALPHA)),
            modifier = Modifier.onPlaced { textBounds = it.boundsInParent() })
        else Text(stringResource(R.string.story_write), style = StoryStyle.copy(color = Tk.Primary.copy(alpha = STORY_PROMPT_ALPHA)))
    }
    if (guided && story != null) {
        // The text is placed after the block's size is known: report the story ring once it is.
        LaunchedEffect(textBounds) { textBounds?.let { t -> onRing(t.top - with(density) { com.tokipin.app.rules.TourStory.STORY_INSET.dp.toPx() }, t.bottom + with(density) { com.tokipin.app.rules.TourStory.STORY_INSET.dp.toPx() }) } }
    }
}

/** v0.8 `dayStory`: 16 on a 27 line in Primary; the story at 0.86 opacity, the write line at 0.62. */
internal val StoryStyle get() = TkType.body.copy(lineHeight = 27.sp)
internal const val STORY_TEXT_ALPHA = 0.86f
internal const val STORY_PROMPT_ALPHA = 0.62f

@Composable
private fun WeekRow(start: LocalDate, days: Int, date: LocalDate, onSelect: (LocalDate) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = WEEK_RAIL_EDGE, vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        (0L until days.toLong()).map { start.plusDays(it) }.forEach { day ->
            val active = day == date
            val label = DateWords.spoken(day)
            Column(
                Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(role = Role.Tab) { onSelect(day) }
                    .semantics(mergeDescendants = true) { contentDescription = label; selected = active }
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(day.dayOfWeek.short(), style = TkType.small)
                Spacer(Modifier.height(6.dp))
                DayCircle(Modifier.clip(CircleShape).background(if (active) Tk.Focus else Color.Transparent)) {
                    Text(
                        day.dayOfMonth.toString(),
                        style = TkType.body.copy(color = if (active) Tk.OnFocus else Tk.Primary, fontWeight = if (active) FontWeight.Medium else FontWeight.Normal),
                    )
                }
            }
        }
    }
}

private val WEEK_RAIL_EDGE = 12.dp

/**
 * One week-rail column at the current text size, in dp: the day circle or the widest weekday,
 * whichever is wider, + 2 (W-B, native-spec v0.9 calendar-text).
 */
@Composable
private fun rememberWeekRailNeed(): Float {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val density = LocalDensity.current
    val locale = AppLocale.format
    return remember(measurer, density, locale) {
        with(density) {
            val number = measurer.measure("28", TkType.body.copy(fontWeight = FontWeight.Medium), softWrap = false, maxLines = 1).size
            val circle = com.tokipin.app.rules.LargeText.weekRailCircle(number.height.toDp().value)
            val weekday = weekdays().maxOf { measurer.measure(it.short(), TkType.small, softWrap = false, maxLines = 1).size.width }.toDp().value
            com.tokipin.app.rules.LargeText.weekRailColumn(circle, weekday)
        }
    }
}

/**
 * The week rail's day circle: 34 at least, else the number's line height + 6, so a large number is
 * never cut by a fixed circle (stage 2; v0.9 weekRailCircle). Never narrower than the number.
 */
@Composable
private fun DayCircle(modifier: Modifier, number: @Composable () -> Unit) {
    androidx.compose.ui.layout.Layout(content = number, modifier = modifier) { measurables, _ ->
        val text = measurables.first().measure(androidx.compose.ui.unit.Constraints())
        val circle = com.tokipin.app.rules.LargeText.weekRailCircle(text.height.toDp().value).dp.roundToPx()
        val side = maxOf(circle, text.width)
        layout(side, side) { text.place((side - text.width) / 2, (side - text.height) / 2) }
    }
}

/** Reading only: editing goes through the pencil at the bottom (no per-fragment ⋯ any more). */
@Composable
private fun DailyItem(entry: Entry, highlighted: Boolean) {
    // Figma 5-2105: every fragment has the same weight, the first one included: one row each, an
    // icon only for place and time, a divider under each.
    val text = entry.shown()
    val shape = RoundedCornerShape(10.dp)
    Box(Modifier.testTag("dayItem_${entry.id}")) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .then(if (highlighted) Modifier.clip(shape).background(Tk.SheetRow.copy(alpha = 0.7f)).border(1.dp, Tk.Focus.copy(alpha = 0.7f), shape) else Modifier)
                .padding(start = 4.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (entry.kind == EntryKind.PLACE || entry.kind == EntryKind.TIME) {
                TkIcon(entry.kind.icon(), tint = Tk.Secondary, size = 16.dp)
                Spacer(Modifier.width(12.dp))
            }
            Text(text, style = TkType.title, modifier = Modifier.weight(1f))
        }
        HorizontalDivider(color = Tk.Divider, modifier = Modifier.align(Alignment.BottomCenter))
    }
}

// endregion

// region Recorded days (bento)

/**
 * 기록한 날 v0.2: a fixed year header and month rail above one page per month. The body pages
 * ±1 month with the day view's swipe rules; the rail follows the body's drag progress, can be
 * tapped or flung across months and years, and snaps to the nearest month. Every month commit goes
 * through vm.recorded { … }, the single place that changes the month and decides the one tick.
 */
@Composable
private fun RecordsView(vm: AppViewModel, onLongPress: (LocalDate) -> Unit) {
    val reduceMotion = LocalReduceMotion.current
    val haptics = LocalHaptics.current
    var dragFraction by remember { mutableStateOf(0f) }
    val view = androidx.compose.ui.platform.LocalView.current
    val emptyText = stringResource(R.string.month_empty_cd, DateWords.month(vm.recordedMonth))
    LaunchedEffect(vm.recordedMonth) {
        // Only the settled month is announced; months passed while dragging or cancelled are not.
        val empty = vm.journal.datesIn(vm.recordedMonth).isEmpty()
        if (empty) view.announceForAccessibility(emptyText)
    }
    // v0.3: pages are the visible-month list (months with records + this month), one slot per swipe.
    val list = remember(vm.journal, vm.today) { vm.visibleRecordMonths }
    fun slot(m: YearMonth, d: Int) = list.getOrNull(list.indexOf(m) + d)
    Column(Modifier.fillMaxSize()) {
        // Large text stage 3 (R-A): the rail's bands, capsule and slots are measured (stage 2), so
        // it follows the system font scale without a cap.
        FullTextScale { MonthRail(vm, list, dragFraction) }
        SwipePager(
            page = vm.recordedMonth,
            neighbor = { m, d -> slot(m, d) ?: m },
            onCommit = { dir -> haptics.report(*vm.recorded { step(dir) }.toTypedArray()) },
            reduceMotion = reduceMotion,
            onProgress = { dragFraction = it },
            canMove = { m, d -> slot(m, d) != null },
            modifier = Modifier.fillMaxSize().testTag("recordsBody"),
        ) { month -> FullTextScale { MonthPage(vm, month, onLongPress) } }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun MonthRail(vm: AppViewModel, list: List<YearMonth>, dragFraction: Float) {
    val haptics = LocalHaptics.current
    val reduceMotion = LocalReduceMotion.current
    val density = LocalDensity.current
    // v0.3: the rail lists only the visible months; the padding past either end is empty space
    // (no focus, tap or tick). Small years over the numbers are keyed to the committed month.
    val count = list.size
    fun indexOf(m: YearMonth) = list.indexOf(m).coerceAtLeast(0)
    fun monthAt(i: Int): YearMonth = list[i.coerceIn(0, count - 1)]
    val hints = remember(list, vm.recordedMonth) { com.tokipin.app.rules.RecordedMonths.listHints(list, vm.recordedMonth) }
    // Large text (responsive-layout stage 2, R-A): the bands, the capsule and the slot are minimum
    // sizes measured from the text at the current size; by default they are the Figma 66 / 14 / 48 × 34.
    val railSizes = rememberRailSizes()
    BoxWithConstraints(Modifier.fillMaxWidth().height(railSizes.height).testTag("monthRail")) {
        // Neighbours on each side adapt to the width and the measured capsule (2 on phones by default).
        val side = com.tokipin.app.rules.RecordedMonths.sideSlots(maxWidth.value, railSizes.capsule.width.value)
        val slot = maxWidth / (2 * side + 1)
        val state = rememberLazyListState(initialFirstVisibleItemIndex = indexOf(vm.recordedMonth))
        val snap = androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior(
            state, androidx.compose.foundation.gestures.snapping.SnapPosition.Center,
        )
        val dragged by state.interactionSource.collectIsDraggedAsState()
        var touched by remember { mutableStateOf(false) }
        LaunchedEffect(dragged) { if (dragged) touched = true }

        fun centeredIndex(): Int {
            val info = state.layoutInfo
            val center = (info.viewportStartOffset + info.viewportEndOffset) / 2
            return info.visibleItemsInfo.minByOrNull { kotlin.math.abs(it.offset + it.size / 2 - center) }?.index
                ?: state.firstVisibleItemIndex
        }

        // The person flung or dragged the rail: preview while coasting, commit once at rest.
        LaunchedEffect(state) {
            snapshotFlow { state.isScrollInProgress }.collect { moving ->
                if (!moving && touched) {
                    touched = false
                    val month = monthAt(centeredIndex())
                    haptics.report(*vm.recorded { tap(month) }.toTypedArray())
                }
            }
        }
        LaunchedEffect(state) {
            snapshotFlow { if (touched) centeredIndex() else -1 }.distinctUntilChanged().collect { i ->
                if (i >= 0) vm.recorded { railCoast(monthAt(i)) }
            }
        }
        // Follow the committed month and the body's drag progress (same fraction, same direction).
        LaunchedEffect(vm.recordedMonth, dragFraction, list) {
            if (touched) return@LaunchedEffect
            val target = indexOf(vm.recordedMonth)
            val slotPx = with(density) { slot.toPx() }
            if (dragFraction != 0f) {
                val pos = (target - dragFraction).coerceIn(0f, (count - 1).toFloat())
                val whole = kotlin.math.floor(pos).toInt()
                state.scrollToItem(whole, ((pos - whole) * slotPx).toInt())
            } else if (state.firstVisibleItemIndex != target || state.firstVisibleItemScrollOffset != 0) {
                if (reduceMotion || kotlin.math.abs(state.firstVisibleItemIndex - target) > side * 3) state.scrollToItem(target)
                else state.animateScrollToItem(target)
            }
        }

        LazyRow(
            state = state,
            flingBehavior = snap,
            contentPadding = PaddingValues(horizontal = slot * side),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(count) { i ->
                val month = monthAt(i)
                val current = month == vm.recordedMonth
                val name = DateWords.yearMonth(month)
                Box(
                    Modifier
                        .width(slot)
                        .fillMaxSize()
                        .testTag("rail_$month")
                        .clickable(role = Role.Tab) { haptics.report(*vm.recorded { tap(month) }.toTypedArray()) }
                        // One TalkBack stop per slot: the full year and month and whether it is selected;
                        // the small year is part of it, never its own element.
                        .semantics(mergeDescendants = true) { contentDescription = name; selected = current },
                ) {
                    // Fixed bands: the hint line on top, the month number and capsule below. A hint
                    // appearing never moves the number's baseline or the capsule.
                    Box(Modifier.fillMaxWidth().height(railSizes.band).align(Alignment.TopCenter), contentAlignment = Alignment.BottomCenter) {
                        androidx.compose.animation.Crossfade(
                            targetState = hints.getOrNull(i),
                            animationSpec = tween(if (reduceMotion) UxSpec.REDUCED_MOTION_FADE_MS else UxSpec.COMMIT_MS),
                            label = "railHint",
                        ) { hint ->
                            if (hint != null) Text(
                                hint, maxLines = 1,
                                style = RAIL_HINT_STYLE,
                                modifier = Modifier.testTag("railHint_$month").clearAndSetSemantics { },
                            )
                        }
                    }
                    Box(
                        Modifier.fillMaxWidth().padding(top = railSizes.band).fillMaxSize().testTag("railNumber_$month"),
                        contentAlignment = Alignment.Center,
                    ) {
                        // Figma 202:2305: the centred month on a 48 × 34 glass capsule in the focus blue.
                        if (current) Box(
                            Modifier.size(railSizes.capsule)
                                .background(Tk.Focus.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
                                .border(1.dp, Tk.Focus.copy(alpha = 0.42f), RoundedCornerShape(18.dp))
                                .testTag("railCapsule"),
                        )
                        Text(
                            month.monthValue.toString(),
                            style = if (current) RAIL_CURRENT_STYLE else RAIL_NUMBER_STYLE,
                            modifier = Modifier.clearAndSetSemantics { },
                        )
                    }
                }
            }
        }
    }
}

private val RAIL_HINT_STYLE get() = TkType.small.copy(fontSize = 10.sp, lineHeight = 14.sp, color = Tk.Muted)
private val RAIL_CURRENT_STYLE get() = TkType.title.copy(fontSize = 21.sp, fontWeight = FontWeight.Bold, color = Tk.AccentText)
private val RAIL_NUMBER_STYLE get() = TkType.title.copy(fontSize = 18.sp, fontWeight = FontWeight.Medium, color = Tk.Secondary)

/** Month rail bands: the hint line, the selected month's capsule and the rail's whole height. */
private class RailSizes(val band: androidx.compose.ui.unit.Dp, val capsule: androidx.compose.ui.unit.DpSize, val height: androidx.compose.ui.unit.Dp)

/**
 * The rail's sizes at the current text size, from the widest selected number ("12") and the hint
 * line: a 48 × 34 capsule with 12 / 2 around the number at least, a 14 hint band at least, and 52
 * for the number row at least (Figma 202:2305 at the default size). Nothing depends on which hint
 * is showing, so a hint appearing never moves the numbers.
 */
@Composable
private fun rememberRailSizes(): RailSizes {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(measurer, density) {
        with(density) {
            val number = measurer.measure("12", RAIL_CURRENT_STYLE, softWrap = false, maxLines = 1).size
            val hint = measurer.measure("2026", RAIL_HINT_STYLE, softWrap = false, maxLines = 1).size
            val capsule = androidx.compose.ui.unit.DpSize(
                // v0.9 monthRail: ⌈number⌉ + 24 × ⌈line⌉ + 6, 48 × 34 at least.
                com.tokipin.app.rules.LargeText.railCapsule(number.width.toDp().value, number.height.toDp().value).width.dp,
                com.tokipin.app.rules.LargeText.railCapsule(number.width.toDp().value, number.height.toDp().value).height.dp,
            )
            val band = maxOf(14.dp, hint.height.toDp())
            RailSizes(band, capsule, band + maxOf(52.dp, capsule.height + 18.dp))
        }
    }
}

@Composable
private fun MonthPage(vm: AppViewModel, month: YearMonth, onLongPress: (LocalDate) -> Unit) {
    val haptics = LocalHaptics.current
    // v0.7: the 1st at the top in every month.
    val dates = remember(vm.journal, month) { com.tokipin.app.rules.RecordedOrder.cards(vm.journal.datesIn(month)) }
    if (dates.isEmpty()) {
        // Empty month: the same rabbit card inside this month's page, so it slides with the page
        // and comes back with it on cancel. No words on screen; TalkBack hears it once on settling.
        EmptyStateArea(stringResource(R.string.month_empty_cd, DateWords.month(month)), tag = "monthEmpty")
        return
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Figma 5-2183: 14 at each edge of a 390 body (the 12–18 range), so 362 for the rows.
        val edge = BENTO_EDGE
        val rowWidth = maxWidth - edge * 2
        val measure = rememberBentoMeasure()
        val time = LocalTimeDisplay.current
        val journal = vm.journal
        val rows = remember(dates, journal, rowWidth, measure, time) {
            val laid = dates.map { measure.card(it, journal.itemsOn(it), time, rowWidth.value) }
            val geometry = com.tokipin.app.rules.Bento.rows(laid.map { it.size }, rowWidth.value)
            geometry.map { r -> BentoRowUi(r.cards.map { dates[it] }, r.cards.map { laid[it] }, r) }
        }
        val state = rememberLazyListState()
        var placed by rememberSaveable { mutableStateOf(-1) }
        LaunchedEffect(vm.focusRequest, month) {
            if (month != vm.recordedMonth) return@LaunchedEffect
            if (placed == vm.focusRequest) return@LaunchedEffect
            placed = vm.focusRequest
            val restore = vm.recordedRestore
            val entry = vm.entry
            if (entry is AppViewModel.ListEntry.Restore && restore != null && restore.month == month) {
                // Back from a day: same top card and offset; if that card is gone, the one after it.
                val card = com.tokipin.app.rules.RecordedOrder.restoreCard(dates, restore.topCard)
                val idx = rows.indexOfFirst { card in it.dates }.coerceAtLeast(0)
                if (rows.isNotEmpty()) state.scrollToItem(idx, if (restore.topCard in rows[idx].dates) restore.offset else 0)
            } else {
                // v0.7 recordedDaysEntry: the selected day's month → its (nearest) card; today's
                // month → today's (nearest) card; other months from the top.
                val card = com.tokipin.app.rules.RecordedOrder.entryCard(month, dates, vm.today, vm.selectedDate)
                val idx = rows.indexOfFirst { card in it.dates }
                if (idx > 0) state.placeAt(idx, (entry as? AppViewModel.ListEntry.Anchor)?.y) else state.scrollToItem(0)
            }
        }
        DisposableEffect(state, month) {
            onDispose {
                val top = rows.getOrNull(state.firstVisibleItemIndex)?.dates?.firstOrNull()
                vm.rememberRecordedReading(month, top, state.firstVisibleItemScrollOffset)
            }
        }
        // Two panes: follow the day pane only to a card that is not already visible (§4, 7efb087).
        val targets = LocalPinchTargets.current
        var followed by rememberSaveable { mutableStateOf(vm.followRequest) }
        LaunchedEffect(vm.followRequest, month) {
            if (month != vm.recordedMonth || followed == vm.followRequest) return@LaunchedEffect
            followed = vm.followRequest
            if (state.isScrollInProgress || targets.isVisible(vm.selectedDate)) return@LaunchedEffect
            val idx = rows.indexOfFirst { vm.selectedDate in it.dates }
            if (idx >= 0) state.placeAt(idx, null)
        }
        LazyColumn(
            state = state,
            contentPadding = PaddingValues(start = edge, end = edge, top = 4.dp, bottom = 110.dp),
            verticalArrangement = Arrangement.spacedBy(com.tokipin.app.rules.Bento.GAP.dp),
            modifier = Modifier.fillMaxSize().testTag("monthPage_$month"),
        ) {
            items(rows, key = { "c${it.dates.first()}" }) { row ->
                val height = row.cards.maxOf { it.height }
                Row(Modifier.fillMaxWidth().height(height.dp), horizontalArrangement = Arrangement.spacedBy(com.tokipin.app.rules.Bento.GAP.dp)) {
                    if (row.geometry.bentoSide == com.tokipin.app.rules.Bento.Side.LEFT) EmptyBento(row.geometry.bento!!)
                    row.dates.forEachIndexed { i, date ->
                        DayCard(
                            date = date,
                            layout = row.cards[i],
                            measure = measure,
                            width = row.geometry.widths[i],
                            selected = date == vm.selectedDate,
                            onClick = {
                                // The list holds only card rows (the month is named by the rail and header).
                                val top = rows.getOrNull(state.firstVisibleItemIndex)?.dates?.first()
                                val offset = if (top != null) state.firstVisibleItemScrollOffset else 0
                                haptics.commitIf(vm.openDayFromRecords(date, top, offset), NavEvent.TAP_DATE)
                            },
                            onLongClick = { onLongPress(date) },
                        )
                    }
                    if (row.geometry.bentoSide == com.tokipin.app.rules.Bento.Side.RIGHT) EmptyBento(row.geometry.bento!!)
                }
            }
        }
    }
}

private val BENTO_EDGE = 14.dp
private val BENTO_SHAPE = RoundedCornerShape(16.dp)

private class BentoRowUi(val dates: List<LocalDate>, val cards: List<BentoCard>, val geometry: com.tokipin.app.rules.Bento.Row)

/** One piece of a card's flowing line: a fragment (icon for place and time) or the " · " between. */
private class BentoPiece(val entry: Entry?, val text: String, val width: Float, val rows: Int = 1, val height: Float = 0f)

/** A measured card: its lines of pieces, natural size and height, all in dp. */
private class BentoCard(val label: String, val lines: List<List<BentoPiece>>, val size: com.tokipin.app.rules.Bento.Card, val height: Float)

/**
 * Measures cards with the real font and font scale (Figma 5-2183): label 12/16 on top, fragments
 * 15/24 below in entered order, " · " between them (2 + 9 + 4), a 13dp icon and 2dp before place
 * and time text, 13 leading and 18 trailing padding.
 */
private class BentoMeasure(
    private val measurer: androidx.compose.ui.text.TextMeasurer,
    private val density: androidx.compose.ui.unit.Density,
    val fragment: androidx.compose.ui.text.TextStyle,
    val label: androidx.compose.ui.text.TextStyle,
) {
    private fun sizeOf(text: String, style: androidx.compose.ui.text.TextStyle): Pair<Float, Float> =
        with(density) { measurer.measure(text, style, softWrap = false, maxLines = 1).size.let { it.width.toDp().value to it.height.toDp().value } }

    val lineHeight: Float = with(density) { measurer.measure("가", fragment).size.height.toDp().value }

    /** Large text (stage 3, C-A): the separator and icon grow with the fragment text. */
    private val scale: Float = com.tokipin.app.rules.LargeText.cardScale(with(density) { fragment.fontSize.toDp().value })
    val sep: Float = SEP * scale
    val icon: Float = ICON * scale
    private val sepHeight: Float = sizeOf("·", fragment).second

    /**
     * Widths as the layout will make them: every spacer, icon and text is placed on whole pixels,
     * each rounded on its own. Summing the dp values instead left the last text of a line up to
     * 2px short (seen as "09:05" losing its edge at 320dp with 2× text).
     */
    private fun placed(vararg parts: Float): Float = with(density) { parts.sumOf { it.dp.roundToPx() }.toDp().value }
    private val sepWidth: Float = placed(SEP_BEFORE, sep, SEP_AFTER)
    private val iconWidth: Float = placed(icon, ICON_GAP)
    /** The card's own width and its two paddings are rounded too: at most half a pixel each. */
    private val rounding: Float = with(density) { 2.toDp().value }

    /** Lines a fragment takes when wrapped to [width] dp, and the height of those lines. */
    private fun wrapped(text: String, width: Float): Pair<Int, Float> {
        val px = with(density) { width.dp.toPx() }.toInt().coerceAtLeast(1)
        val result = measurer.measure(text, fragment, constraints = androidx.compose.ui.unit.Constraints(maxWidth = px))
        return result.lineCount to with(density) { result.size.height.toDp().value }
    }

    fun card(date: LocalDate, items: List<Entry>, time: TimeDisplay, rowWidth: Float): BentoCard {
        val label = date.cardLabel()
        val pieces = mutableListOf<BentoPiece>()
        val maxContent = rowWidth - com.tokipin.app.rules.Bento.PAD_LEADING - com.tokipin.app.rules.Bento.PAD_TRAILING - rounding
        items.forEachIndexed { i, e ->
            if (i > 0) pieces += BentoPiece(null, "·", sepWidth, height = sepHeight)
            val icon = if (e.kind == EntryKind.PLACE || e.kind == EntryKind.TIME) iconWidth else 0f
            val text = time.text(e)
            val (textWidth, textHeight) = sizeOf(text, fragment)
            val width = icon + textWidth
            // A fragment wider than the card (a long word, large text, a narrow pane) wraps inside
            // it on a line of its own instead of being cut at the card's edge, as on iOS.
            pieces += if (width > maxContent) wrapped(text, maxContent - icon).let { (rows, height) -> BentoPiece(e, text, maxContent, rows, height) }
            else BentoPiece(e, text, width, height = textHeight)
        }
        // Wrap between fragments; a separator never starts a line.
        val lines = mutableListOf(mutableListOf<BentoPiece>())
        var used = 0f
        var k = 0
        while (k < pieces.size) {
            val p = pieces[k]
            if (p.entry == null) {
                val next = pieces[k + 1]
                if (used + p.width + next.width > maxContent && lines.last().isNotEmpty()) {
                    lines += mutableListOf<BentoPiece>(); used = 0f
                    k++ // drop the separator at the break
                    continue
                }
            }
            lines.last() += p; used += p.width
            k++
        }
        val widest = lines.maxOf { l -> l.sumOf { it.width.toDouble() }.toFloat() }
        val (labelWidth, labelHeight) = sizeOf(label, this.label)
        val natural = com.tokipin.app.rules.Bento.natural(maxOf(widest, labelWidth) + rounding, rowWidth)
        val textRows = lines.sumOf { l -> l.maxOf { it.rows } }
        // The heights of the texts as they are, not of a sample: a line box depends on the fonts
        // its characters come from (digits and Latin stand taller than Hangul at large text, Thai
        // taller still), and a card sized from a sample cut the taller ones at the bottom.
        val textHeight = lines.sumOf { l -> maxOf(l.maxOf { it.height }, lineHeight * l.maxOf { it.rows }).toDouble() }.toFloat()
        val height = TOP + labelHeight + LABEL_GAP + textHeight + BOTTOM
        return BentoCard(label, lines, com.tokipin.app.rules.Bento.Card(natural, textRows > 1), height)
    }

    companion object {
        const val SEP_BEFORE = 2f
        const val SEP = 9f
        const val SEP_AFTER = 4f
        const val ICON = 13f
        const val ICON_GAP = 2f
        const val TOP = 10f
        const val LABEL_GAP = 5f
        const val BOTTOM = 11f
    }
}

@Composable
private fun rememberBentoMeasure(): BentoMeasure {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer(cacheSize = 256)
    val density = LocalDensity.current
    return remember(measurer, density) {
        BentoMeasure(
            measurer, density,
            fragment = TkType.body.copy(fontSize = 15.sp, lineHeight = 24.sp, color = Tk.Primary),
            label = TkType.small,
        )
    }
}

/** The empty bento: decoration only, never touched, focused or read. */
@Composable
private fun EmptyBento(width: Float) {
    Box(
        Modifier.width(width.dp).fillMaxHeight()
            .clip(BENTO_SHAPE)
            // A soft frosted tile, lighter than the cards and without an outline (Figma 5-2183).
            .background(Tk.Empty)
            .clearAndSetSemantics { }
            .testTag("emptyBento"),
    )
}

@Composable
private fun DayCard(
    date: LocalDate,
    layout: BentoCard,
    measure: BentoMeasure,
    width: Float,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    // The page's measure, not one per card: each new one built its own text measurer and measured
    // its sample lines again, for every card a month page or a swipe brought on screen.
    val time = LocalTimeDisplay.current
    // Extra width beyond the natural one goes to the leading side; the content keeps its 18 trailing.
    val extra = (width - layout.size.natural).coerceAtLeast(0f)
    Column(
        Modifier
            .width(width.dp)
            .fillMaxHeight()
            .pinchTarget(date)
            .testTag("card_$date")
            .clip(BENTO_SHAPE)
            .background(Tk.Card)
            .border(if (selected) 1.dp else 0.8.dp, if (selected) Tk.Secondary.copy(alpha = 0.7f) else Tk.CardBorder, BENTO_SHAPE)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .semantics(mergeDescendants = true) {
                contentDescription = DateWords.spoken(date) + ", " + layout.lines.flatten().mapNotNull { it.entry }.joinToString(", ") { time.text(it) }
            }
            .padding(
                start = (com.tokipin.app.rules.Bento.PAD_LEADING + extra).dp,
                end = com.tokipin.app.rules.Bento.PAD_TRAILING.dp,
                top = BentoMeasure.TOP.dp,
            ),
    ) {
        Text(layout.label, style = measure.label.copy(color = Tk.Secondary), maxLines = 1)
        Spacer(Modifier.height(BentoMeasure.LABEL_GAP.dp))
        layout.lines.forEach { line ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                line.forEach { piece ->
                    val e = piece.entry
                    if (e == null) {
                        Spacer(Modifier.width(BentoMeasure.SEP_BEFORE.dp))
                        Text("·", style = measure.fragment.copy(color = Tk.Secondary), textAlign = TextAlign.Center, softWrap = false, modifier = Modifier.width(measure.sep.dp))
                        Spacer(Modifier.width(BentoMeasure.SEP_AFTER.dp))
                    } else {
                        if (e.kind == EntryKind.PLACE || e.kind == EntryKind.TIME) {
                            TkIcon(e.kind.icon(), size = measure.icon.dp, tint = Tk.Secondary)
                            Spacer(Modifier.width(BentoMeasure.ICON_GAP.dp))
                        }
                        Text(
                            piece.text, style = measure.fragment.copy(color = Tk.Primary),
                            maxLines = piece.rows, softWrap = piece.rows > 1,
                            modifier = if (piece.rows > 1) Modifier.weight(1f, fill = false) else Modifier,
                        )
                    }
                }
            }
        }
    }
}

// endregion

// region Month calendar

@Composable
private fun MonthView(vm: AppViewModel) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val metrics = rememberMonthMetrics(maxWidth)
        MonthViewContent(vm, metrics)
    }
}

/**
 * Month view sizes at the current text size and width (large-text stage 3, M-A): whether cells
 * list previews or a count, the day number's size (it stops growing once "28" fills the cell), and
 * the heights the rows take, so placing a date under the fingers needs no layout pass.
 */
private class MonthMetrics(
    val width: Dp,
    val previews: Boolean,
    val number: androidx.compose.ui.text.TextStyle,
    val count: androidx.compose.ui.text.TextStyle,
    val title: Dp,
    private val numberHeight: Dp,
    private val previewHeight: Dp,
    private val countHeight: Dp,
) {
    /** A cell's natural height for a day with [items], before the 96 minimum. */
    fun cellHeight(items: List<Entry>): Dp {
        val content = when {
            items.isEmpty() -> 0.dp
            !previews -> MONTH_COUNT_GAP + countHeight
            else -> {
                val (shown, more) = CalendarRules.preview(items)
                previewHeight * (shown.size + if (more > 0) 1 else 0)
            }
        }
        // 2 around the cell, 6 above and below its content.
        return 4.dp + 12.dp + numberHeight + content
    }

    /** Top of week row [row] inside a month block (title, frame and the rows above with their dividers). */
    fun rowTop(month: YearMonth, row: Int, journal: com.tokipin.app.data.Journal): Dp {
        val lead = CalendarRules.firstDayColumn(month, firstDayOfWeek())
        var top = title + 6.dp + 4.dp
        for (w in 0 until row) {
            var h = MONTH_CELL_MIN
            for (c in 0 until 7) {
                val d = w * 7 + c - lead + 1
                if (d in 1..month.lengthOfMonth()) h = maxOf(h, cellHeight(journal.itemsOn(month.atDay(d))))
            }
            top += h + 1.dp
        }
        return top
    }
}

private val MONTH_COUNT_GAP = 3.dp
private val MONTH_PREVIEW_STYLE get() = TkType.small.copy(fontSize = 10.sp, lineHeight = 13.sp)
private val MONTH_TITLE_STYLE get() = TkType.title.copy(fontSize = 20.sp)

@Composable
private fun rememberMonthMetrics(width: Dp): MonthMetrics {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(measurer, density, width) {
        with(density) {
            fun size(text: String, style: androidx.compose.ui.text.TextStyle) =
                measurer.measure(text, style, softWrap = false, maxLines = 1).size
            // List padding 12 each side and the frame's 4 give the column; its inner width is 4 less.
            val cell = (width - 24.dp - 8.dp) / 7
            val inner = cell.value - 2 * com.tokipin.app.rules.LargeText.MONTH_CELL_SIDE
            fun widest(style: androidx.compose.ui.text.TextStyle) = (10..31).maxOf { size(it.toString(), style).width }.toDp().value
            // Android 14 scales large sizes non-linearly, so a smaller size may still be wider than
            // the straight ratio says: measure again until the widest number fits.
            fun fitted(base: androidx.compose.ui.text.TextStyle, pad: Float): androidx.compose.ui.text.TextStyle {
                // A zero-width pass (window resize, density change, pane animation) leaves no room
                // to fit into; a negative scale would make a negative line height and crash.
                if (inner <= 0f) return base
                var style = base
                repeat(3) {
                    val scale = com.tokipin.app.rules.LargeText.fit(inner, widest(style) + pad)
                    if (scale >= 1f) return style
                    style = style.copy(fontSize = style.fontSize * scale, lineHeight = style.lineHeight * scale)
                }
                return style
            }
            val number = fitted(TkType.label.copy(fontWeight = FontWeight.SemiBold), 0f).copy(fontWeight = null)
            val count = fitted(
                MONTH_PREVIEW_STYLE.copy(color = Tk.AccentText, fontWeight = FontWeight.Medium),
                MONTH_COUNT_SIDE.value * 2,
            )
            val previews = com.tokipin.app.rules.LargeText.monthCell(
                cell.value, 0f, size(com.tokipin.app.rules.LargeText.PREVIEW_SAMPLE, MONTH_PREVIEW_STYLE).width.toDp().value, itemCount = 1,
            ).content == com.tokipin.app.rules.LargeText.CellContent.PREVIEW
            MonthMetrics(
                width = width,
                previews = previews,
                number = number,
                count = count,
                title = maxOf(MONTH_TITLE, size("12", MONTH_TITLE_STYLE).height.toDp() + 8.dp),
                numberHeight = size("28", number).height.toDp(),
                previewHeight = size("가", MONTH_PREVIEW_STYLE).height.toDp(),
                countHeight = size("8", count).height.toDp() + MONTH_COUNT_PAD * 2,
            )
        }
    }
}

private val MONTH_COUNT_PAD = 1.dp
private val MONTH_COUNT_SIDE = 5.dp

/**
 * v0.9 monthWeekdays: the weekday row uses short names while the widest fits a column, else the
 * shortest names, shrunk only when even those do not fit.
 */
private class MonthWeekdays(val veryShort: Boolean, val style: androidx.compose.ui.text.TextStyle) {
    fun label(day: DayOfWeek): String =
        day.getDisplayName(if (veryShort) DateTextStyle.NARROW else DateTextStyle.SHORT, AppLocale.format)
}

@Composable
private fun rememberMonthWeekdays(width: Dp): MonthWeekdays {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val density = LocalDensity.current
    val locale = AppLocale.format
    return remember(measurer, density, locale, width) {
            with(density) {
                fun widest(style: DateTextStyle) = weekdays().maxOf {
                    measurer.measure(it.getDisplayName(style, locale), TkType.small, softWrap = false, maxLines = 1).size.width
                }.toDp().value
                // The row's 16 padding each side, then seven columns.
                val column = (width.value - 32f) / 7f
                val (veryShort, scale) = com.tokipin.app.rules.LargeText.monthWeekdays(column, widest(DateTextStyle.SHORT), widest(DateTextStyle.NARROW))
                MonthWeekdays(veryShort, TkType.small.copy(fontSize = TkType.small.fontSize * scale, lineHeight = TkType.small.lineHeight * scale))
            }
    }
}

@Composable
private fun MonthViewContent(vm: AppViewModel, metrics: MonthMetrics) {
    val haptics = LocalHaptics.current
    val density = LocalDensity.current
    val range = vm.range
    val recorded = vm.recordedMonths
    // From the first month of the range (it stops there) to the current month; long empty
    // stretches before the recent 12 months fold into one row.
    val rows = remember(range, recorded, vm.expandedMonthGaps) {
        com.tokipin.app.rules.CalendarFolding.months(range, recorded, vm.expandedMonthGaps)
    }
    val state = rememberLazyListState()
    val tour = vm.tour
    val dragging by state.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(dragging) {
        if (dragging && tour?.guided == true && tour.cue == BrowseCue.MonthScroll) {
            val initialRow = state.firstVisibleItemIndex
            val initialOffset = state.firstVisibleItemScrollOffset
            snapshotFlow { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }.first { (row, offset) ->
                row != initialRow || kotlin.math.abs(offset - initialOffset) > with(density) { 18.dp.roundToPx() }
            }
            tour.scrolled()
        }
    }
    LaunchedEffect(tour?.scrollTarget) {
        val target = tour?.scrollTarget ?: return@LaunchedEffect
        val index = rows.indexOfFirst {
            when (it) {
                is com.tokipin.app.rules.MonthRow.Month -> it.month == target
                is com.tokipin.app.rules.MonthRow.Gap -> target >= it.from && target <= it.to
            }
        }
        if (index >= 0) {
            state.scrollToItem(index)
            vm.scrolledTo(target)
            tour.scrolled()
        }
    }
    TrackScroll(vm, Level.MONTH, state) { y ->
        val month = YearMonth.from(vm.selectedDate)
        val idx = rows.indexOfFirst { it is com.tokipin.app.rules.MonthRow.Month && it.month == month }.takeIf { it >= 0 } ?: return@TrackScroll
        // Keep the selected date's row where the fingers were.
        val row = (CalendarRules.firstDayColumn(month, firstDayOfWeek()) + vm.selectedDate.dayOfMonth - 1) / 7
        val inner = with(density) { metrics.rowTop(month, row, vm.journal).toPx() }
        state.placeAt(idx, y, inner)
    }
    LaunchedEffect(state, rows) {
        snapshotFlow {
            when (val r = rows.getOrNull(state.firstVisibleItemIndex)) {
                is com.tokipin.app.rules.MonthRow.Month -> r.month
                is com.tokipin.app.rules.MonthRow.Gap -> r.from
                null -> null
            }
        }.distinctUntilChanged().collect { m -> if (m != null && state.isScrollInProgress) vm.scrolledTo(m) }
    }
    Column(Modifier.fillMaxSize()) {
        // Weekday header stays fixed while months scroll underneath (Figma 04 · 월간 해가 바뀌는 경계).
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
            val names = rememberMonthWeekdays(metrics.width)
            weekdays().forEach { Text(names.label(it), style = names.style.copy(color = Tk.Secondary), textAlign = TextAlign.Center, softWrap = false, maxLines = 1, modifier = Modifier.weight(1f)) }
        }
        LazyColumn(state = state, modifier = Modifier.testTag("calendarList"), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 110.dp)) {
            itemsIndexed(rows, key = { _, r ->
                when (r) {
                    is com.tokipin.app.rules.MonthRow.Month -> r.month.toString()
                    is com.tokipin.app.rules.MonthRow.Gap -> "gap_${r.from}"
                }
            }) { _, r ->
                when (r) {
                    is com.tokipin.app.rules.MonthRow.Month ->
                        MonthBlock(r.month, vm, metrics, onOpenDay = { haptics.commitIf(vm.openDay(it), NavEvent.TAP_DATE) })
                    is com.tokipin.app.rules.MonthRow.Gap -> GapRow(
                        tag = "gap_${r.from}",
                        label = "%04d.%02d – %04d.%02d".format(r.from.year, r.from.monthValue, r.to.year, r.to.monthValue),
                        description = pluralStringResource(R.plurals.cd_gap_months, r.months, DateWords.yearMonth(r.from), DateWords.yearMonth(r.to), r.months),
                        expanded = r.expanded,
                        onToggle = { vm.toggleMonthGap(r.from) },
                    )
                }
            }
        }
    }
}

/**
 * One row standing in for a stretch of empty months or years. Tapping opens just that stretch in
 * place (and closes it again); TalkBack reads the period and whether it is folded or open.
 */
@Composable
private fun GapRow(tag: String, label: String, description: String, expanded: Boolean, onToggle: () -> Unit) {
    val state = stringResource(if (expanded) R.string.cd_expanded else R.string.cd_collapsed)
    val action = stringResource(if (expanded) R.string.cd_collapse else R.string.cd_expand)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp)
            .heightIn(min = 48.dp)
            .glass(RoundedCornerShape(16.dp))
            .background(Tk.Surface.copy(alpha = 0.45f))
            .clickable(onClickLabel = action, role = Role.Button, onClick = onToggle)
            .testTag(tag)
            .semantics(mergeDescendants = true) {
                contentDescription = description
                stateDescription = state
            }
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = TkType.body, modifier = Modifier.weight(1f))
        TkIcon(R.drawable.ic_chevron_right, size = 18.dp, tint = Tk.Secondary, modifier = Modifier.graphicsLayer { rotationZ = if (expanded) -90f else 90f })
    }
}

@Composable
private fun MonthBlock(month: YearMonth, vm: AppViewModel, metrics: MonthMetrics, onOpenDay: (LocalDate) -> Unit) {
    val lead = CalendarRules.firstDayColumn(month, firstDayOfWeek())
    val cells = lead + month.lengthOfMonth()
    val weeks = (cells + 6) / 7
    val monthDescription = DateWords.yearMonth(month)
    Column(Modifier.testTag("month_$month")) {
        // The month number sits outside the frame, above the column of the 1st.
        Row(Modifier.fillMaxWidth().height(metrics.title).padding(horizontal = 4.dp), verticalAlignment = Alignment.Bottom) {
            repeat(7) { col ->
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    if (col == lead) {
                        Text(
                            month.monthValue.toString(),
                            style = MONTH_TITLE_STYLE,
                            softWrap = false,
                            modifier = Modifier
                                .testTag("monthLabel_$month")
                                .semantics { contentDescription = monthDescription; heading() },
                        )
                    }
                }
            }
        }
        val shape = RoundedCornerShape(20.dp)
        // The view model's today (re-read on return to the app), so a calendar left open past
        // midnight marks the same day as the rest of the screen.
        val today = vm.today
        Column(Modifier.padding(top = 6.dp).clip(shape).background(Tk.Surface.copy(alpha = 0.55f)).border(0.8.dp, Tk.CardBorder, shape).padding(4.dp)) {
            repeat(weeks) { week ->
                if (week > 0) HorizontalDivider(color = Tk.Divider, modifier = Modifier.padding(horizontal = 6.dp))
                Row(Modifier.fillMaxWidth().heightIn(min = MONTH_CELL_MIN)) {
                    repeat(7) { col ->
                        val day = week * 7 + col - lead + 1
                        Box(Modifier.weight(1f).heightIn(min = MONTH_CELL_MIN)) {
                            if (day in 1..month.lengthOfMonth()) {
                                val date = month.atDay(day)
                                MonthCell(date, vm.journal.itemsOn(date), metrics, date == vm.selectedDate, date == today) { onOpenDay(date) }
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun MonthCell(date: LocalDate, items: List<Entry>, metrics: MonthMetrics, selected: Boolean, today: Boolean, onClick: () -> Unit) {
    val time = LocalTimeDisplay.current
    val (shown, more) = CalendarRules.preview(items)
    Column(
        Modifier
            .pinchTarget(date)
            .testTag("day_$date")
            .fillMaxWidth()
            .heightIn(min = MONTH_CELL_MIN)
            .padding(2.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) Tk.AccentSoft else Color.Transparent)
            .clickable(role = Role.Button, onClick = onClick)
            // Built only when semantics are read (TalkBack, tests), not for every cell on every scroll.
            .semantics(mergeDescendants = true) {
                contentDescription = DateWords.spoken(date) + if (items.isEmpty()) "" else ", " + items.joinToString(", ") { time.text(it) }
                this.selected = selected
            }
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            date.dayOfMonth.toString(),
            style = metrics.number.copy(
                color = if (selected) Tk.Focus else Tk.Primary,
                fontWeight = if (items.isNotEmpty() || today) FontWeight.SemiBold else FontWeight.Normal,
            ),
            softWrap = false,
        )
        if (metrics.previews) {
            shown.forEach {
                Text(time.text(it), style = MONTH_PREVIEW_STYLE, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (more > 0) Text(stringResource(R.string.more_count, more), style = TkType.small.copy(fontSize = 10.sp))
        } else if (items.isNotEmpty()) {
            // Large text (M-A): previews no longer fit, so only how many fragments the day holds,
            // on a small pill in the focus tint. TalkBack still reads every fragment (above).
            Spacer(Modifier.height(MONTH_COUNT_GAP))
            Text(
                items.size.toString(), style = metrics.count, softWrap = false,
                modifier = Modifier
                    .background(Tk.Focus.copy(alpha = 0.14f), RoundedCornerShape(percent = 50))
                    .padding(horizontal = MONTH_COUNT_SIDE, vertical = MONTH_COUNT_PAD)
                    .testTag("dayCount_$date"),
            )
        }
    }
}

// endregion

// region Year

@Composable
private fun YearView(vm: AppViewModel) {
    val haptics = LocalHaptics.current
    val range = vm.range
    val journal = vm.journal
    val recordedYears = journal.years
    val rows = remember(range, recordedYears, vm.expandedYearGaps) {
        com.tokipin.app.rules.CalendarFolding.years(range, recordedYears, vm.expandedYearGaps)
    }
    val state = rememberLazyListState()
    TrackScroll(vm, Level.YEAR, state) { y ->
        val idx = rows.indexOfFirst { it is com.tokipin.app.rules.YearRow.Year && it.year == vm.selectedDate.year }
        if (idx >= 0) state.placeAt(idx, y?.let { it - 200f })
    }
    LaunchedEffect(state, rows) {
        snapshotFlow { (rows.getOrNull(state.firstVisibleItemIndex) as? com.tokipin.app.rules.YearRow.Year)?.year }
            .distinctUntilChanged()
            .collect { yr -> if (yr != null && state.isScrollInProgress) vm.scrolledTo(YearMonth.of(yr, 1)) }
    }
    val miniText = androidx.compose.ui.text.rememberTextMeasurer(cacheSize = 0).let { m ->
        val d = LocalDensity.current
        remember(m, d) { MiniDayText(m, d) }
    }
    // Three months per row on phones, four when there is room (tablets, foldables, landscape).
    CompositionLocalProvider(LocalMiniDayText provides miniText) {
    BoxWithConstraints {
    val perRow = com.tokipin.app.rules.Adaptive.yearColumns(maxWidth.value)
    LazyColumn(state = state, modifier = Modifier.testTag("calendarList"), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 110.dp)) {
        itemsIndexed(rows, key = { _, r ->
            when (r) {
                is com.tokipin.app.rules.YearRow.Year -> "y${r.year}"
                is com.tokipin.app.rules.YearRow.Gap -> "gap_${r.from}"
            }
        }) { _, r ->
            when (r) {
                is com.tokipin.app.rules.YearRow.Gap -> GapRow(
                    tag = "yearGap_${r.from}",
                    label = if (r.from == r.to) "${r.from}" else "${r.from} – ${r.to}",
                    description = if (r.from == r.to) stringResource(R.string.cd_gap_year, DateWords.year(r.from))
                    else pluralStringResource(R.plurals.cd_gap_years, r.to - r.from + 1, DateWords.year(r.from), DateWords.year(r.to), r.to - r.from + 1),
                    expanded = r.expanded,
                    onToggle = { vm.toggleYearGap(r.from) },
                )
                is com.tokipin.app.rules.YearRow.Year -> {
                    val year = r.year
                    // The year title scrolls together with its twelve months; a dot says the year has records.
                    Column(Modifier.padding(top = 12.dp, bottom = 12.dp).testTag("year_$year")) {
                        val hasRecords = year in recordedYears
                        val yearDescription = DateWords.year(year) + if (hasRecords) ", " + stringResource(R.string.cd_has_records) else ""
                        Row(
                            Modifier.padding(start = 4.dp, bottom = 8.dp).semantics(mergeDescendants = true) { contentDescription = yearDescription; heading() },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(year.toString(), style = TkType.title.copy(fontSize = 30.sp))
                            if (hasRecords) SummaryDot(Modifier.align(Alignment.Top).padding(start = 4.dp, top = 8.dp).testTag("yearDot_$year"), size = 6.dp)
                        }
                        (1..12).chunked(perRow).forEach { row ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                row.forEach { m ->
                                    val month = YearMonth.of(year, m)
                                    MiniMonth(
                                        month, journal,
                                        selected = YearMonth.from(vm.selectedDate) == month,
                                        enabled = month in range,
                                        modifier = Modifier.weight(1f),
                                    ) { haptics.commitIf(vm.openMonth(month), NavEvent.LEVEL_COMMIT) }
                                }
                                repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
        }
    }
    }
    }
}

/** A small dot next to a year or month title: it has at least one record. */
@Composable
private fun SummaryDot(modifier: Modifier = Modifier, size: androidx.compose.ui.unit.Dp = 5.dp) {
    Box(modifier.size(size).clip(CircleShape).background(Tk.Focus))
}

/**
 * One month in the year view. Three marks show together and never replace each other: (1) the
 * selected day's month keeps its slate background and border, (2) each recorded day is bold with a
 * small dot under its number, (3) the month title gets a summary dot. Months before the range or
 * after the current month are dimmed and cannot be opened.
 */
@Composable
private fun MiniMonth(month: YearMonth, journal: com.tokipin.app.data.Journal, selected: Boolean, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val lead = CalendarRules.firstDayColumn(month, firstDayOfWeek())
    val recorded = journal.dateSet
    val count = journal.datesIn(month).size
    val description = if (!enabled) stringResource(R.string.cd_out_of_range, DateWords.month(month))
    else DateWords.yearMonth(month) +
        (if (count > 0) ", " + pluralStringResource(R.plurals.cd_recorded_days, count, count) else "")
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier
            .then(if (enabled) Modifier.pinchTarget(month) else Modifier)
            .testTag("mini_$month")
            .clip(shape)
            .then(if (selected) Modifier.background(Tk.AccentSoft).border(1.dp, Tk.Focus.copy(alpha = 0.55f), shape) else Modifier)
            .graphicsLayer { alpha = if (enabled) 1f else 0.35f }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {
                contentDescription = description; this.selected = selected
                recordedDays = journal.datesIn(month)
            }
            .padding(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(month.monthValue.toString(), style = TkType.label.copy(color = Tk.Primary, fontWeight = FontWeight.Medium))
            if (count > 0) SummaryDot(Modifier.padding(start = 4.dp).testTag("monthDot_$month"), size = 4.dp)
        }
        Spacer(Modifier.height(4.dp))
        // The days are drawn in one Canvas rather than ~40 small composables each: a year row has
        // twelve of these, and composing ~2,000 nodes per year made the year view stutter on long
        // journals. Same layout as before: 7 columns, cells 0.9 wide per 1 tall, the number (7sp,
        // bold when recorded) above a 2.5dp dot that marks a recorded day.
        val weeks = (lead + month.lengthOfMonth() + 6) / 7
        val measurer = LocalMiniDayText.current
        val primary = Tk.Primary
        val muted = Tk.Muted
        val dot = Tk.Focus
        val faint = Tk.Secondary.copy(alpha = com.tokipin.app.rules.LargeText.OTHER_DOT_OPACITY)
        // Large text (stage 3, Y-C): once the widest number (1–31) no longer fits its cell, the
        // month is a dot grid of square cells: a larger focus dot for each recorded day, a faint
        // one for the others.
        BoxWithConstraints(Modifier.fillMaxWidth()) {
        val digits = with(LocalDensity.current) {
            com.tokipin.app.rules.LargeText.miniMonthDigits((maxWidth / 7).value, measurer.widest(primary).width.toDp().value)
        }
        androidx.compose.foundation.Canvas(
            Modifier.fillMaxWidth().aspectRatio(7 * (if (digits) 0.9f else 1f) / weeks)
                .testTag("miniDays_$month"),
        ) {
            val cellW = size.width / 7
            val cellH = size.height / weeks
            val dotR = 2.5.dp.toPx() / 2
            if (!digits) {
                val onR = MINI_DOT_ON.toPx() / 2
                val offR = MINI_DOT_OFF.toPx() / 2
                for (day in 1..month.lengthOfMonth()) {
                    val i = lead + day - 1
                    val center = androidx.compose.ui.geometry.Offset((i % 7) * cellW + cellW / 2, (i / 7) * cellH + cellH / 2)
                    if (month.atDay(day) in recorded) drawCircle(dot, onR, center) else drawCircle(faint, offR, center)
                }
                return@Canvas
            }
            for (day in 1..month.lengthOfMonth()) {
                val i = lead + day - 1
                val has = month.atDay(day) in recorded
                val text = measurer.layout(day, has, if (has) primary else muted)
                val blockH = text.size.height + dotR * 2
                val cx = (i % 7) * cellW + cellW / 2
                val top = (i / 7) * cellH + (cellH - blockH) / 2
                drawText(text, topLeft = androidx.compose.ui.geometry.Offset(cx - text.size.width / 2f, top))
                if (has) drawCircle(dot, dotR, androidx.compose.ui.geometry.Offset(cx, top + text.size.height + dotR))
            }
        }
        }
    }
}

/** The recorded days a mini month marks with a dot (its pixels are drawn, so tests read this). */
val RecordedDaysKey = androidx.compose.ui.semantics.SemanticsPropertyKey<List<LocalDate>>("RecordedDays")
private var androidx.compose.ui.semantics.SemanticsPropertyReceiver.recordedDays by RecordedDaysKey

/** Dot sizes of a mini month drawn as a dot grid (Y-C): a recorded day, any other day. */
private val MINI_DOT_ON = com.tokipin.app.rules.LargeText.RECORDED_DOT.dp
private val MINI_DOT_OFF = com.tokipin.app.rules.LargeText.OTHER_DOT.dp

/** Day numbers 1–31 of the mini months, measured once per style and colour. */
private class MiniDayText(private val measurer: androidx.compose.ui.text.TextMeasurer, private val density: androidx.compose.ui.unit.Density) {
    private data class Key(val day: Int, val bold: Boolean, val color: Color)
    private val cache = HashMap<Key, androidx.compose.ui.text.TextLayoutResult>()
    private var widestSize: IntSize? = null

    /** The widest day number (bold, 10–31) and the numbers' height, in px. */
    fun widest(color: Color): IntSize = widestSize ?: (10..31).map { layout(it, true, color).size }.let { sizes ->
        IntSize(sizes.maxOf { it.width }, sizes.maxOf { it.height })
    }.also { widestSize = it }

    fun layout(day: Int, bold: Boolean, color: Color): androidx.compose.ui.text.TextLayoutResult =
        // The whole colour is part of the key: a packed Long shifted its alpha bits away, so two
        // colours differing only in opacity (themes) could share one cached layout.
        cache.getOrPut(Key(day, bold, color)) {
            measurer.measure(
                day.toString(),
                androidx.compose.ui.text.TextStyle(
                    color = color, fontSize = 7.sp, lineHeight = 8.sp,
                    fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
                ),
                density = density,
            )
        }
}

private val LocalMiniDayText = androidx.compose.runtime.staticCompositionLocalOf<MiniDayText> { error("no MiniDayText") }

// endregion
