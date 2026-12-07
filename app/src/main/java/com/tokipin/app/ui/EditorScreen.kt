package com.tokipin.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tokipin.app.R
import com.tokipin.app.data.Entry
import com.tokipin.app.data.EntryKind
import com.tokipin.app.rules.EmojiRules
import androidx.compose.material3.TimeInput


fun EntryKind.textStyle(): TextStyle = when (this) {
    EntryKind.WORD, EntryKind.EMOJI -> TkType.word
    EntryKind.PLACE, EntryKind.TIME -> TkType.itemSecondary
}

/**
 * Figma 211-3000: saved fragments all read at the same size (like the day view). Only the very
 * first fragment typed on an empty day ([large]) stays large while it is being written.
 */
fun EntryKind.editorStyle(large: Boolean): TextStyle = if (large) textStyle() else TkType.title

@Composable
fun EditorScreen(vm: AppViewModel, showUsageHint: Boolean) {
    val draft = vm.draft ?: return
    val listState = rememberLazyListState()
    val selection = vm.selection
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val haptics = LocalHaptics.current
    val focus = remember { FocusRequester() }
    var revealedId by remember { mutableStateOf<String?>(null) }
    var emojiBlocked by remember { mutableStateOf(false) }
    // Saveable so a rotation, fold/unfold or resize (activity recreation) keeps the cursor (UX v0.4 §5).
    var field by rememberSaveable(draft.editId, draft.kind, stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(draft.raw, TextRange(draft.raw.length)))
    }
    if (field.text != draft.raw && field.composition == null) field = TextFieldValue(draft.raw, TextRange(draft.raw.length))

    fun focusField() {
        if (draft.kind == EntryKind.TIME) return
        runCatching { focus.requestFocus() }
        keyboard?.show()
    }

    fun onFieldChange(value: TextFieldValue) {
        // Emoji tool (UX v0.1 §4): an IME composition (e.g. Hangul) is left alone; once committed,
        // typed or pasted text keeps only its emoji, and a change that adds nothing valid keeps the
        // previous text and selection as they were.
        val next = if (draft.kind == EntryKind.EMOJI) {
            val before = EmojiRules.Edit(field.text, field.selection.start, field.selection.end)
            val after = EmojiRules.Edit(value.text, value.selection.start, value.selection.end)
            val result = EmojiRules.fieldChange(before, after, composing = value.composition != null)
            emojiBlocked = result != after
            when (result) {
                after -> value
                before -> field
                else -> TextFieldValue(result.text, TextRange(result.selectionStart, result.selectionEnd))
            }
        } else value
        vm.tour?.composing = next.composition != null
        field = next
        if (next.text != draft.raw) vm.updateRaw(next.text)
    }

    BackHandler {
        when {
            selection != null -> vm.endSelection()
            revealedId != null -> revealedId = null
            else -> vm.leaveEditor()
        }
    }

    // "+" opens with the keyboard; the pencil opens with it closed until a fragment or tool is tapped.
    // Saveable: a fragment or tool tapped after the pencil must still allow focus after recreation.
    var allowFocus by rememberSaveable { mutableStateOf(vm.editorAutoFocus) }
    // Recreated (language or font size change) with the keyboard down: skip the first automatic
    // focus once, so the keyboard stays down. A fresh editor reads false and behaves as before.
    val keyboardWasDown = rememberKeyboardWasDown()
    var skipFocusOnce by remember { mutableStateOf(keyboardWasDown) }
    val tour = vm.tour
    val cue = tour?.takeIf { it.guided && selection == null }?.editorCue(draft)
    val imeHeight = WindowInsets.ime.getBottom(LocalDensity.current)
    val heightDp = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp
    val compactTour = tour != null && selection == null && imeHeight > 0 &&
        heightDp - with(LocalDensity.current) { imeHeight.toDp().value } < 470f
    fun nextGuideAction() {
        if (selection != null) vm.endSelection()
        if (field.composition != null || tour?.composing == true || (draft.kind == EntryKind.EMOJI && EmojiRules.filter(field.text) != field.text)) {
            // Explicitly finish the IME composition before using the committed value as a guide action.
            val committed = if (draft.kind == EntryKind.EMOJI) EmojiRules.filter(field.text) else field.text
            allowFocus = false
            focusManager.clearFocus(force = true)
            keyboard?.hide()
            field = TextFieldValue(committed, TextRange(committed.length))
            tour?.composing = false
            vm.updateRaw(committed)
            if (committed.isNotBlank()) return
        }
        if (cue == R.string.onboarding_emoji_tool) allowFocus = true
        tour?.next(vm)
    }
    val editingIndex = draft.items.indexOfFirst { it.id == draft.editId }.takeIf { it >= 0 } ?: draft.items.size
    LaunchedEffect(tour, imeHeight > 0, draft.kind) {
        if (tour != null && imeHeight > 0 && selection == null && draft.kind != EntryKind.TIME) listState.scrollToItem(editingIndex)
    }
    LaunchedEffect(allowFocus, draft.kind, draft.editId, selection == null, vm.usagePromptOpen) {
        if (vm.usagePromptOpen) return@LaunchedEffect
        if (draft.editId != null) allowFocus = true
        if (allowFocus && selection == null && draft.kind != EntryKind.TIME) {
            if (tour != null) listState.scrollToItem(editingIndex)
            // The tool's own field is laid out on the next frame; focus it then.
            androidx.compose.runtime.withFrameNanos { }
            if (skipFocusOnce) { skipFocusOnce = false; return@LaunchedEffect }
            focusField()
        }
    }

    TkBackground {
        Column(Modifier.fillMaxSize().contentColumn().statusBarsPadding().navigationBarsPadding().imePadding()) {
            // The editor header's back slot is the replay's × (not the selection header), so the rail leaves its own out.
            if (!compactTour) SampleControls(vm, replayClose = selection != null, onNext = ::nextGuideAction)
            BarTextScale { if (selection != null) SelectionHeader(vm, selection) else EditorHeader(vm, draft.items.isNotEmpty(), compactTour, ::nextGuideAction) }
            // Hints under the header are prose and follow the system text size (responsive-layout stage 2).
            if (showUsageHint) FullTextScale { UsageLaterHint() }
            if (cue == R.string.onboarding_save_guide) FullTextScale { SampleHint(vm, cue, Modifier.align(Alignment.End)) }

            val edge = with(LocalDensity.current) { 64.dp.toPx() }
            val listBounds = remember { arrayOfNulls<androidx.compose.ui.geometry.Rect>(1) }
            fun edgeScroll(windowY: Float): Float {
                val b = listBounds[0] ?: return 0f
                val delta = when {
                    windowY < b.top + edge -> -(b.top + edge - windowY) * 0.3f
                    windowY > b.bottom - edge -> (windowY - (b.bottom - edge)) * 0.3f
                    else -> 0f
                }
                return if (delta == 0f) 0f else listState.dispatchRawDelta(delta)
            }
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("editorList")
                    .onGloballyPositioned { listBounds[0] = it.boundsInWindow() },
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp, vertical = if (compactTour) 2.dp else 24.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(draft.items, key = { it.id }) { item ->
                    if (item.id == draft.editId && selection == null && draft.kind == EntryKind.TIME) {
                        PendingTime(draft.raw.ifEmpty { item.value }, large = false)
                    } else if (item.id == draft.editId && selection == null) {
                        FullTextScale {
                        Composer(draft.kind, field, focus, large = draft.items.isEmpty(), onChange = { onFieldChange(it) }, onDone = {
                            if (vm.commitRaw()) focusField()
                        })
                        }
                    } else {
                        FullTextScale { EditorRow(
                            item = item,
                            index = draft.items.indexOf(item),
                            count = draft.items.size,
                            selecting = selection != null,
                            checked = selection?.contains(item.id) == true,
                            revealed = revealedId == item.id,
                            onReveal = { revealedId = if (it) item.id else null },
                            onClick = {
                                revealedId = null
                                allowFocus = true
                                when {
                                    selection != null -> vm.toggleSelected(item.id)
                                    else -> vm.startEditing(item)
                                }
                            },
                            onDelete = { revealedId = null; vm.deleteDraftItems(setOf(item.id)) },
                            onMove = { to -> revealedId = null; vm.moveDraftItem(item.id, to) },
                            onPickUp = { haptics.report(com.tokipin.app.rules.NavEvent.FRAGMENT_PICK_UP) },
                            edgeScroll = { y -> edgeScroll(y) },
                            // Heights (not positions) of the rows around the held one: sizes do not
                            // change when rows trade places, so they are never stale after a move.
                            heightAt = { i ->
                                val id = vm.draft?.items?.getOrNull(i)?.id
                                if (id == null) null else listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == id }?.size?.toFloat()
                            },
                        ) }
                    }
                }
                if (draft.editId == null && selection == null && draft.kind != EntryKind.TIME) {
                    item(key = "composer_${draft.kind}") {
                        FullTextScale {
                        Composer(draft.kind, field, focus, large = draft.items.isEmpty(), onChange = { onFieldChange(it) }, onDone = {
                            if (vm.commitRaw()) focusField()
                        })
                        }
                    }
                }
                if (draft.editId == null && selection == null && draft.kind == EntryKind.TIME) {
                    // The time tool has no text field (the time is chosen below), so the waiting row shows
                    // the same "시간" placeholder as the other tools, or the time chosen but not yet added.
                    item(key = "composer_TIME") { TimeSlot(draft.raw, large = draft.items.isEmpty()) }
                }
            }
            LaunchedEffect(draft.items.size) {
                if (draft.items.isNotEmpty()) listState.animateScrollToItem(listState.layoutInfo.totalItemsCount.coerceAtLeast(1) - 1)
            }

            // In a window too short for all of it (split screen, a small landscape window) the tools
            // scroll instead of being squeezed: the time fields were cut to half their height there.
            Column(
                Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                vm.editorMessage?.let {
                    Text(it, style = TkType.label.copy(color = Tk.DangerText), modifier = Modifier.padding(horizontal = 6.dp))
                }
                if (vm.saveFailed) SaveFailedBanner(onRetry = vm::saveDraft)
                vm.undo?.let { UndoBar(it) }
                if (cue != null && cue != R.string.onboarding_save_guide) SampleHint(vm, cue, inset = 2.dp)
                if (tour == null && draft.kind == EntryKind.EMOJI && selection == null && (field.text.isEmpty() || emojiBlocked)) {
                    // Android cannot open an arbitrary keyboard on its emoji panel, so a short hint shows
                    // only while it helps: the field is empty, or something that is not an emoji was typed.
                    EmojiKeyHint()
                }
                if (draft.kind == EntryKind.TIME && selection == null) {
                    BarTextScale {
                    TimePanel(
                        key = Triple(draft.editId, draft.items.size, draft.raw.isEmpty()),
                        initial = draft.raw.takeIf { it.isNotEmpty() },
                        onDisplayed = { tour?.displayedTime = it },
                        onChoose = { vm.updateRaw(it) },
                        onAdd = { value -> vm.updateRaw(value); vm.commitRaw() },
                        onCancel = vm::cancelPending,
                    )
                    }
                }
                KindToolbar(draft.kind, guideEmoji = cue == R.string.onboarding_emoji_tool) { kind ->
                    revealedId = null
                    allowFocus = true
                    if (vm.setKind(kind)) {
                        when (kind) {
                            EntryKind.TIME -> keyboard?.hide()
                            else -> focusField()
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    // ✓ would take the day's last fragment: its story goes too, so ask once (proposal day-story).
    vm.lastDeleteSheet?.let { ask ->
        DeleteConfirmSheet(
            ask.date, ask.count,
            pluralStringResource(R.plurals.delete_last_with_story, ask.count, ask.count),
            onDelete = vm::confirmLastDelete, onDismiss = vm::cancelLastDelete,
            deleteTag = "deleteLastWithStory", cancelTag = "cancelLastDelete",
        )
    }
}

/**
 * v0.6 editorHeader (chrome.cjs): back at the leading edge, ⋯ and ✓ at the trailing edge (16dp
 * insets), and the date capsule placed by [com.tokipin.app.rules.Chrome.editorHeader] from the
 * width it wants (150dp, more with larger text) and the width its label needs: centred, moved
 * clear of its neighbours, narrowed, or on a row of its own. 8dp stays between it and each button.
 */
internal val DATE_CAPSULE_PADDING = 18.dp
private val DATE_CAPSULE_TIGHT_PADDING = 8.dp

@Composable
internal fun EditorTopBar(hasMore: Boolean, back: @Composable () -> Unit, date: @Composable () -> Unit, actions: @Composable () -> Unit) {
    val chrome = com.tokipin.app.rules.Chrome
    androidx.compose.ui.layout.Layout(
        contents = listOf(back, date, actions),
        modifier = Modifier.fillMaxWidth().testTag("editorTopBar"),
    ) { (backM, dateM, actionsM), constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val b = backM.first().measure(loose)
        val a = actionsM.first().measure(loose)
        val w = constraints.maxWidth
        val edge = chrome.EDGE_INSET.dp.roundToPx()
        // What the label, ⌄ and padding need at this text size; the capsule is never narrower.
        val needed = dateM.first().maxIntrinsicWidth(androidx.compose.ui.unit.Constraints.Infinity).toDp().value
        // Its narrowest: the label alone with the tight padding (the capsule drops the ⌄ itself).
        val tightest = needed - ((DATE_CAPSULE_PADDING - DATE_CAPSULE_TIGHT_PADDING) * 2 + 18.dp).value
        val spec = chrome.editorHeader(w.toDp().value, hasMore, maxOf(chrome.DATE_CAPSULE_WIDTH, needed), tightest)
        val d = dateM.first().measure(androidx.compose.ui.unit.Constraints.fixedWidth(spec.dateWidth.dp.roundToPx()))
        val oneRow = spec.row == 1
        val rowH = maxOf(62.dp.roundToPx(), b.height, a.height, if (oneRow) d.height else 0)
        val h = if (oneRow) rowH else rowH + d.height + 4.dp.roundToPx()
        layout(w, h) {
            b.placeRelative(edge, (rowH - b.height) / 2)
            a.placeRelative(w - edge - a.width, (rowH - a.height) / 2)
            d.placeRelative(spec.dateX.dp.roundToPx(), if (oneRow) (rowH - d.height) / 2 else rowH)
        }
    }
}

@Composable
private fun EditorHeader(vm: AppViewModel, hasItems: Boolean, compactTour: Boolean, nextAction: () -> Unit) {
    val draft = vm.draft ?: return
    // v0.6 editorHeader: the draft's whole date ("2026.11.25 ⌄") in a 150dp capsule, one button;
    // choosing a date in the picker moves the draft only, ✓ saves.
    var picking by rememberSaveable { mutableStateOf(false) }
    val dateLabel = com.tokipin.app.rules.DateHeaders.editor(draft.localDate)
    val spoken = DateWords.spoken(draft.localDate)
    val changeDate = stringResource(R.string.cd_change_date)
    // Figma 561:7683: glass ‹, the glass date capsule, then glass ⋯ (only with fragments) and ✓,
    // 8dp apart.
    @Composable fun EditorActions() {
        if (hasItems) GlassIconButton(R.drawable.ic_more, stringResource(R.string.cd_select_items), vm::beginSelection, Modifier.testTag("editorSelect"))
        GlassIconButton(R.drawable.ic_check, stringResource(R.string.cd_save_record), vm::saveDraft,
            Modifier.testTag("editorSave").tourTarget(vm.tour?.let { it.guided && it.editorCue(draft) == R.string.onboarding_save_guide } == true, CircleShape))
    }
    @Composable fun BackButton() {
        val closeReplay = LocalCloseDeveloperReplay.current
        if (closeReplay != null) DeveloperReplayClose(closeReplay)
        else GlassIconButton(R.drawable.ic_back, stringResource(R.string.cd_back_keep_draft), vm::leaveEditor, Modifier.testTag("editorBack"))
    }
    if (compactTour) {
        // Leave space for the actual composing line above a tall IME on a short screen.
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).testTag("editorTopBar"),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            BackButton()
            GlassIconButton(R.drawable.ic_view_month, "$spoken, $changeDate", { picking = true }, Modifier.testTag("editorDate"))
            Spacer(Modifier.weight(1f))
            EditorActions()
            SampleControls(vm, inline = true, onNext = nextAction)
        }
    } else EditorTopBar(
        hasMore = hasItems,
        back = { BackButton() },
        date = {
            // The width comes from EditorTopBar (v0.6 editorHeader); the label is centred in it. In
            // a narrow pane the capsule gives up its side padding (18 → 8) and then the ⌄ before
            // the header takes a second row.
            androidx.compose.ui.layout.Layout(
                content = {
                    Text(dateLabel, style = GlassLabel.copy(color = Tk.Primary), maxLines = 1)
                    TkIcon(R.drawable.ic_chevron_down, size = 12.dp, tint = Tk.Secondary)
                },
                modifier = Modifier
                    .heightIn(min = com.tokipin.app.rules.Chrome.DATE_CAPSULE_HEIGHT.dp)
                    .glassButton({ picking = true }, CapsuleShape, onClickLabel = changeDate)
                    .testTag("editorDate")
                    .semantics(mergeDescendants = true) { contentDescription = spoken },
            ) { (labelM, chevronM), c ->
                val loose = c.copy(minWidth = 0, minHeight = 0)
                val label = labelM.measure(loose)
                val chevron = chevronM.measure(loose)
                val full = label.width + 6.dp.roundToPx() + chevron.width
                val w = if (c.hasFixedWidth) c.maxWidth else full + DATE_CAPSULE_PADDING.roundToPx() * 2
                val withChevron = w >= full + DATE_CAPSULE_TIGHT_PADDING.roundToPx() * 2
                val contentW = if (withChevron) full else label.width
                val h = maxOf(c.minHeight, label.height)
                layout(w, h) {
                    val x = (w - contentW) / 2
                    label.placeRelative(x, (h - label.height) / 2)
                    if (withChevron) chevron.placeRelative(x + contentW - chevron.width, (h - chevron.height) / 2)
                }
            }
        },
        actions = {
            Row(horizontalArrangement = Arrangement.spacedBy(com.tokipin.app.rules.Chrome.EDITOR_ACTION_GAP.dp)) {
                EditorActions()
            }
        },
    )
    if (picking) {
        EntryDatePicker(
            initial = draft.localDate,
            lastMonth = vm.range.last,
            onDismiss = { picking = false },
            onConfirm = { picking = false; vm.changeDraftDate(it) },
        )
    }
}

/**
 * Native (Material) date picker for the entry date. Past years and months can be chosen directly;
 * nothing after the current month can be a new record's date. Confirming only moves the draft;
 * ✓ in the editor saves. Cancel changes nothing.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EntryDatePicker(initial: java.time.LocalDate, lastMonth: java.time.YearMonth, onDismiss: () -> Unit, onConfirm: (java.time.LocalDate) -> Unit) {
    val utc = java.time.ZoneOffset.UTC
    val lastDay = lastMonth.atEndOfMonth()
    val state = androidx.compose.material3.rememberDatePickerState(
        initialSelectedDateMillis = initial.atStartOfDay(utc).toInstant().toEpochMilli(),
        yearRange = 1900..lastMonth.year,
        selectableDates = object : androidx.compose.material3.SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) =
                !java.time.Instant.ofEpochMilli(utcTimeMillis).atZone(utc).toLocalDate().isAfter(lastDay)
            override fun isSelectableYear(year: Int) = year <= lastMonth.year
        },
    )
    androidx.compose.material3.DatePickerDialog(
        onDismissRequest = onDismiss,
        // A dialog is a window of its own and starts again from the system's font scale, so the
        // limited group (calendars and sheet buttons, v0.6 §1) is set inside each of its slots.
        confirmButton = {
            LimitedTextScale {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { onConfirm(java.time.Instant.ofEpochMilli(it).atZone(utc).toLocalDate()) } ?: onDismiss()
                    },
                    modifier = Modifier.testTag("datePickerOk"),
                ) { Text(stringResource(R.string.time_picker_ok), color = Tk.Focus) }
            }
        },
        dismissButton = { LimitedTextScale { TextButton(onClick = onDismiss) { Text(stringResource(R.string.time_picker_cancel), color = Tk.Secondary) } } },
        colors = androidx.compose.material3.DatePickerDefaults.colors(containerColor = Tk.Sheet),
    ) {
        LimitedTextScale {
            androidx.compose.material3.DatePicker(
                state = state,
                colors = androidx.compose.material3.DatePickerDefaults.colors(
                    containerColor = Tk.Sheet,
                    selectedDayContainerColor = Tk.Focus,
                    selectedDayContentColor = Tk.OnFocus,
                    todayDateBorderColor = Tk.Secondary,
                    selectedYearContainerColor = Tk.Focus,
                    selectedYearContentColor = Tk.OnFocus,
                ),
            )
        }
    }
}

@Composable
private fun SelectionHeader(vm: AppViewModel, selection: Set<String>) {
    val draft = vm.draft ?: return
    // Same as iOS: 취소 and 삭제 are glass capsules; 삭제 is dimmed until something is chosen.
    // v0.6 selectionHeader: the three are placed by their measured widths, and a count that does
    // not fit between the buttons (long translations, narrow panes) gets a row of its own.
    val chrome = com.tokipin.app.rules.Chrome
    val cancelText = stringResource(R.string.editor_cancel)
    val deleteText = stringResource(R.string.cd_delete)
    val countText = pluralStringResource(R.plurals.editor_selected_count, selection.size, selection.size)
    val countStyle = TkType.body.copy(fontWeight = FontWeight.Medium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    androidx.compose.ui.layout.Layout(
        content = {
            GlassCapsule(cancelText, vm::endSelection, Modifier.testTag("selectionCancel"),
                color = GlassTokens.cancelText)
            Text(countText, style = countStyle, modifier = Modifier.testTag("selectionCount"))
            GlassCapsule(
                deleteText,
                { vm.deleteDraftItems(selection.filter { id -> draft.items.any { it.id == id } }.toSet()) },
                Modifier.testTag("selectionDelete"),
                color = GlassTokens.dangerText, enabled = selection.isNotEmpty(),
            )
        },
        modifier = Modifier.fillMaxWidth().testTag("selectionHeader"),
    ) { (cancelM, countM, deleteM), constraints ->
        val w = constraints.maxWidth
        val edge = chrome.EDGE_INSET.dp.roundToPx()
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val cancel = cancelM.measure(loose)
        val delete = deleteM.measure(loose)
        // On its own row the count may wrap, but never past the pane's insets.
        val count = countM.measure(loose.copy(maxWidth = (w - 2 * edge).coerceAtLeast(0)))
        val spec = chrome.selectionHeader(w.toDp().value, cancel.width.toDp().value, count.width.toDp().value, delete.width.toDp().value)
        val oneRow = spec.countRow == 1
        val rowH = maxOf(62.dp.roundToPx(), cancel.height, delete.height, if (oneRow) count.height else 0)
        val h = if (oneRow) rowH else rowH + count.height + 8.dp.roundToPx()
        layout(w, h) {
            cancel.placeRelative(edge, (rowH - cancel.height) / 2)
            delete.placeRelative(w - edge - delete.width, (rowH - delete.height) / 2)
            count.placeRelative(spec.countX.dp.roundToPx(), if (oneRow) (rowH - count.height) / 2 else rowH)
        }
    }
}

@Composable
private fun Composer(
    kind: EntryKind,
    value: TextFieldValue,
    focus: FocusRequester,
    large: Boolean,
    onChange: (TextFieldValue) -> Unit,
    onDone: () -> Unit,
) {
    val label = stringResource(kind.label())
    // Each tool uses the web's own phrase (TP-0108…0111) so word order fits every language.
    val description = stringResource(
        when (kind) {
            EntryKind.WORD -> R.string.cd_tool_word
            EntryKind.EMOJI -> R.string.cd_tool_emoji
            EntryKind.PLACE -> R.string.cd_tool_place
            EntryKind.TIME -> R.string.cd_tool_time
        },
    )
    BasicTextField(
        value = value,
        onValueChange = onChange,
        textStyle = kind.editorStyle(large),
        cursorBrush = SolidColor(Tk.Primary),
        singleLine = true,
        // Each tool is its own input session with its own options, so switching tools makes the
        // keyboard restart: word and place come back to letters (even if the emoji panel was open),
        // and the emoji tool starts a session without suggestions for emoji input.
        keyboardOptions = if (kind == EntryKind.EMOJI) {
            KeyboardOptions(keyboardType = KeyboardType.Text, autoCorrectEnabled = false, imeAction = ImeAction.Done)
        } else {
            KeyboardOptions(keyboardType = KeyboardType.Text, autoCorrectEnabled = true, imeAction = ImeAction.Done)
        },
        // Enter confirms one item. The IME finishes a Hangul composition before it sends the action.
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .focusRequester(focus)
            .keepFocusAcrossLayouts(focus)
            .semantics { contentDescription = description },
        decorationBox = { inner ->
            Box(contentAlignment = Alignment.CenterStart) {
                if (value.text.isEmpty()) Text(label, style = kind.editorStyle(large).copy(color = Tk.Muted.copy(alpha = 0.6f)))
                inner()
            }
        },
    )
}

/**
 * One fragment in the editor. Tap: edit it. Long press and release in place: a 삭제 menu (delete
 * only when chosen). Long press and drag up/down: carry it to another place, across kinds; a
 * dropped drag never opens the menu, and a cancelled one returns to where it started. Swipe left
 * still uncovers delete. TalkBack gets 위로 이동 / 아래로 이동 / 삭제 actions.
 */
@Composable
private fun EditorRow(
    item: Entry,
    index: Int,
    count: Int,
    selecting: Boolean,
    checked: Boolean,
    revealed: Boolean,
    onReveal: (Boolean) -> Unit,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    onMove: (Int) -> Unit,
    onPickUp: () -> Unit,
    edgeScroll: (Float) -> Float,
    heightAt: (Int) -> Float?,
) {
    val density = LocalDensity.current
    val reduceMotion = LocalReduceMotion.current
    val revealWidth = with(density) { 76.dp.toPx() }
    val spacing = with(density) { 4.dp.toPx() }
    var drag by remember { mutableFloatStateOf(0f) }
    val target = if (revealed) -revealWidth else 0f
    val animated by animateFloatAsState(if (drag != 0f) drag else target, label = "reveal")
    val draggableState = rememberDraggableState { delta -> drag = ((if (drag == 0f) target else drag) + delta).coerceIn(-revealWidth, 0f) }
    val kindLabel = stringResource(item.kind.label())
    val shownText = item.shown()
    val selectedText = stringResource(R.string.cd_selected)
    val moveUp = stringResource(R.string.move_up)
    val moveDown = stringResource(R.string.move_down)
    val deleteText = stringResource(R.string.item_delete)
    // The swipe-revealed button deletes this one fragment: TalkBack hears the action and its target.
    val deleteTarget = stringResource(R.string.cd_delete_item, "$kindLabel $shownText")

    var lifted by remember { mutableStateOf(false) }
    var liftY by remember { mutableFloatStateOf(0f) }
    var rowHeight by remember { mutableFloatStateOf(0f) }
    var menuOpen by remember { mutableStateOf(false) }
    val currentIndex by androidx.compose.runtime.rememberUpdatedState(index)
    val currentCount by androidx.compose.runtime.rememberUpdatedState(count)
    // The row's own coordinates, inside the lifted layer, so a finger position maps to the window exactly.
    val coords = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }

    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .onGloballyPositioned { rowHeight = it.size.height.toFloat() }
            .zIndex(if (lifted) 1f else 0f)
            .graphicsLayer {
                translationY = liftY
                if (lifted && !reduceMotion) { scaleX = 1.02f; scaleY = 1.02f; shadowElevation = 12f }
            },
    ) {
        if (!selecting && (revealed || drag != 0f)) {
            Box(
                Modifier
                    .align(Alignment.CenterEnd)
                    .size(width = 60.dp, height = 52.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Tk.Danger)
                    .clickable(role = Role.Button, onClick = onDelete)
                    .semantics { contentDescription = deleteTarget },
                contentAlignment = Alignment.Center,
            ) { TkIcon(R.drawable.ic_trash) }
        }
        Row(
            Modifier
                // The row keeps its text in place and its edge pulls back to uncover the delete button.
                .fillMaxWidth()
                .padding(end = with(density) { (if (selecting) 0f else -animated).toDp() })
                .clip(RoundedCornerShape(12.dp))
                .background(
                    when {
                        lifted || menuOpen -> Tk.SheetRow.copy(alpha = 0.95f)
                        selecting && checked -> Tk.SheetRow.copy(alpha = 0.85f)
                        revealed || drag != 0f -> Tk.Surface.copy(alpha = 0.5f)
                        else -> androidx.compose.ui.graphics.Color.Transparent
                    },
                )
                .testTag("editRow_${item.id}")
                .onGloballyPositioned { coords[0] = it }
                // One gesture handler for tap, long press in place (menu) and long-press drag (move).
                .pointerInput(item.id, selecting) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val long = awaitLongPressOrCancellation(down.id)
                        if (long == null) {
                            // Lifted before the long-press time without anyone taking it: a tap.
                            val up = currentEvent.changes.firstOrNull { it.id == down.id }
                            if (up != null && !up.pressed && !up.isConsumed) { up.consume(); onClick() }
                            return@awaitEachGesture
                        }
                        if (selecting) { onClick(); return@awaitEachGesture }
                        lifted = true
                        val start = currentIndex
                        var at = start
                        var travelled = 0f
                        liftY = 0f
                        // The held row stays pinned to the finger: its offset is the finger's travel in
                        // the window, plus what the list scrolled, minus how far its slot has moved.
                        // Slot moves are summed from the neighbours' heights, never read back from a
                        // layout that may not have caught up with the last move yet.
                        fun windowY(p: androidx.compose.ui.geometry.Offset) = coords[0]?.takeIf { it.isAttached }?.localToWindow(p)?.y
                        val startY = windowY(down.position) ?: 0f
                        var lastY = startY
                        var scrolled = 0f
                        var slotShift = 0f
                        onPickUp() // one light tick, only when picked up
                        var cancelled = false
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null || change.isConsumed) { cancelled = true; break }
                            if (!change.pressed) { change.consume(); break }
                            change.consume()
                            val fingerY = windowY(change.position) ?: lastY
                            travelled += kotlin.math.abs(fingerY - lastY)
                            lastY = fingerY
                            // Near the list's top or bottom edge, scroll so far places can be reached.
                            scrolled += edgeScroll(fingerY)
                            liftY = fingerY - startY + scrolled - slotShift
                            // Trade places once the row's centre passes a neighbour's middle; a fast drag
                            // may pass several rows in one event.
                            while (at < currentCount - 1) {
                                val next = (heightAt(at + 1) ?: rowHeight) + spacing
                                if (liftY <= next / 2) break
                                at++; onMove(at); slotShift += next; liftY -= next
                            }
                            while (at > 0) {
                                val prev = (heightAt(at - 1) ?: rowHeight) + spacing
                                if (liftY >= -prev / 2) break
                                at--; onMove(at); slotShift -= prev; liftY += prev
                            }
                        }
                        lifted = false
                        liftY = 0f
                        when {
                            cancelled -> if (at != start) onMove(start) // back to where it began
                            at == start && travelled < viewConfiguration.touchSlop -> menuOpen = true
                        }
                    }
                }
                .draggable(
                    state = draggableState,
                    orientation = Orientation.Horizontal,
                    enabled = !selecting && !lifted,
                    onDragStopped = {
                        onReveal(drag < -revealWidth / 2)
                        drag = 0f
                    },
                )
                .semantics {
                    contentDescription = "$kindLabel, $shownText"
                    onClick { onClick(); true }
                    if (selecting) {
                        selected = checked
                        stateDescription = if (checked) selectedText else ""
                    } else {
                        customActions = buildList {
                            if (currentIndex > 0) add(CustomAccessibilityAction(moveUp) { onMove(currentIndex - 1); true })
                            if (currentIndex < currentCount - 1) add(CustomAccessibilityAction(moveDown) { onMove(currentIndex + 1); true })
                            add(CustomAccessibilityAction(deleteText) { onDelete(); true })
                        }
                    }
                }
                .padding(horizontal = if (selecting) 12.dp else 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selecting) {
                Box(
                    Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(if (checked) Tk.Secondary else androidx.compose.ui.graphics.Color.Transparent)
                        .then(if (!checked) Modifier.glass() else Modifier),
                    contentAlignment = Alignment.Center,
                ) { if (checked) TkIcon(R.drawable.ic_check, tint = Tk.Surface, size = 14.dp) }
                Spacer(Modifier.width(14.dp))
            }
            // Figma 594:27005: a place reads with its 18dp pin, the text 24dp after the pin's start.
            // A time gets its clock the same way, as it does in the day view, the cards and search.
            if (item.kind == EntryKind.PLACE || item.kind == EntryKind.TIME) {
                TkIcon(item.kind.icon(), size = 18.dp, tint = Tk.Secondary)
                Spacer(Modifier.width(6.dp))
            }
            Text(shownText, style = TkType.title)
        }
        Box(Modifier.align(Alignment.BottomStart)) {
            DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false },
                containerColor = Tk.Sheet,
                shape = RoundedCornerShape(14.dp),
            ) { FullTextScale {
                DropdownMenuItem(
                    text = { Text(deleteText, style = TkType.body.copy(color = Tk.DangerText)) },
                    leadingIcon = { TkIcon(R.drawable.ic_trash, size = 18.dp, tint = Tk.DangerText) },
                    onClick = { menuOpen = false; onDelete() },
                    modifier = Modifier.testTag("deleteMenu"),
                )
            } }
        }
    }
}

@Composable
private fun SaveFailedBanner(onRetry: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .glassSurface(GlassSurface.Opaque, RoundedCornerShape(28.dp))
            .padding(start = 16.dp, end = 5.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.editor_save_failed), style = TkType.small.copy(color = Tk.Primary), modifier = Modifier.weight(1f))
        GlassCapsule(stringResource(R.string.editor_retry), onRetry, Modifier.testTag("saveRetry"))
    }
}

/** The four tools stay above the keyboard (Figma 02 · 고정 입력도구의 활성 상태). */
@Composable
fun KindToolbar(current: EntryKind, guideEmoji: Boolean = false, onSelect: (EntryKind) -> Unit) {
    val selectedText = stringResource(R.string.cd_selected)
    // Figma 561:7739: one glass capsule, 56dp, four 48dp tools; the chosen one on a 42dp
    // #BBD2F2 pill (radius 16). The tool a hint points at gets the sage ring. 352dp at most, centred
    // in a wide editor pane (Figma 09 편집).
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
    Row(
        Modifier.widthIn(max = 352.dp).fillMaxWidth().height(56.dp)
            .glassSurface(if (LocalHighContrast.current) GlassSurface.Opaque else GlassSurface.Normal, CapsuleShape)
            .padding(horizontal = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EntryKind.entries.forEach { kind ->
            val active = kind == current
            val label = stringResource(kind.label())
            Box(
                Modifier
                    .weight(1f)
                    .height(48.dp)
                    .tourTarget(guideEmoji && kind == EntryKind.EMOJI)
                    .clip(RoundedCornerShape(15.dp))
                    .clickable(role = Role.Tab) { onSelect(kind) }
                    .semantics {
                        contentDescription = label
                        selected = active
                        if (active) stateDescription = selectedText
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (active) Box(Modifier.fillMaxWidth().height(42.dp).padding(horizontal = 1.dp).background(Tk.Focus, RoundedCornerShape(16.dp)))
                TkIcon(kind.icon(), tint = if (active) Tk.OnFocus else Tk.Primary, size = 23.dp)
            }
        }
    }
    }
}

/**
 * Android has no API that opens another app's keyboard (Gboard, Samsung Keyboard…) on its emoji
 * panel, so the emoji tool opens the person's keyboard and this bubble, tied to the emoji tool,
 * tells them to switch it themselves. It names no key position, so it fits any keyboard.
 */
@Composable
private fun EmojiKeyHint() {
    Row(
        Modifier
            .padding(start = 4.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Tk.Focus)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TkIcon(R.drawable.ic_emoji, tint = Tk.OnFocus, size = 18.dp)
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.editor_emoji_prompt), style = TkType.label.copy(color = Tk.OnFocus, fontWeight = FontWeight.Medium))
    }
}

@Composable
private fun TimeSlot(pending: String, large: Boolean) {
    if (pending.isNotEmpty()) { PendingTime(pending, large); return }
    val label = stringResource(EntryKind.TIME.label())
    Box(Modifier.fillMaxWidth().heightIn(min = 52.dp).semantics { contentDescription = label }, contentAlignment = Alignment.CenterStart) {
        Text(label, style = EntryKind.TIME.editorStyle(large).copy(color = Tk.Muted.copy(alpha = 0.6f)))
    }
}

@Composable
private fun PendingTime(value: String, large: Boolean) {
    Box(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(12.dp))
            .background(Tk.SheetRow.copy(alpha = 0.8f)).padding(horizontal = 4.dp),
        contentAlignment = Alignment.CenterStart,
    ) { Text(LocalTimeDisplay.current.format(value), style = EntryKind.TIME.editorStyle(large)) }
}

/**
 * Time tool (UX v0.1 §4 · 시간): Material's numeric time input inline above the tools, following the
 * device 12/24-hour setting. Only an explicit choice becomes pending (so ✓ never adds the default
 * time of an untouched picker); "+" confirms one time fragment (the current value, if untouched);
 * ✕ leaves everything as it was. Stored values are ASCII "HH:mm".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimePanel(
    key: Any,
    initial: String?,
    onDisplayed: (String) -> Unit,
    onChoose: (String) -> Unit,
    onAdd: (String) -> Unit,
    onCancel: () -> Unit,
) {
    val is24 = LocalTimeDisplay.current.is24Hour
    val start = initial?.let { com.tokipin.app.rules.TimeRules.parse(it) } ?: java.time.LocalTime.now()
    val state = androidx.compose.runtime.key(key, is24) {
        rememberTimePickerState(initialHour = start.hour, initialMinute = start.minute, is24Hour = is24)
    }
    LaunchedEffect(state) {
        androidx.compose.runtime.snapshotFlow { state.hour to state.minute }
            .collect { (h, m) ->
                val value = com.tokipin.app.rules.TimeRules.canonical(h, m)
                onDisplayed(value)
                if (value != initial && !(initial == null && h == start.hour && m == start.minute)) onChoose(value)
            }
    }
    val cancelText = stringResource(R.string.time_picker_cancel)
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val density = LocalDensity.current
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
    // The 취소 capsule is used only where the time fields keep their full width beside it (Material's
    // input is 96 + 24 + 96dp, and 12 + 52dp more for 오전/오후). On a narrow screen, with large text
    // or a long word (Abbrechen) it would squeeze the 오전/오후 choice, so it becomes the × circle.
    val capsuleWidth = with(density) { measurer.measure(cancelText, GlassLabel, maxLines = 1).size.width.toDp() } + 28.dp
    val fieldsWidth = if (is24) 216.dp else 280.dp
    val cancelAsCapsule = maxWidth - 18.dp - fieldsWidth >= capsuleWidth
    // Beside the buttons the fields need their full width, or Material squeezes the 오전/오후 choice
    // away (seen at 320dp: it disappears). When they are a little short of it they are drawn
    // slightly smaller with the panel's padding trimmed, which keeps the panel's height (a 320dp
    // phone is short too, and a taller panel pushes the tool bar under the keyboard). In a pane
    // narrower than that (300dp, always a tall window) the buttons go under the fields.
    val panelWidth = maxWidth
    val narrowInset = 4.dp
    // Scaled beside the buttons the fields keep 8dp from the panel's edge and 4dp before the buttons.
    val besideStart = 8.dp
    val besideScale = ((panelWidth - besideStart - narrowInset * 2 - 48.dp) / fieldsWidth).coerceAtMost(1f)
    // Material's input still shows every field when it is up to 18dp short of its full width, which
    // is what a 360dp phone gives it (328 - 18 - 48 = 262 of 280): that width keeps the plain layout.
    val fits = panelWidth - 18.dp - 48.dp >= fieldsWidth - 18.dp
    // Under the fields the buttons make the panel taller, so that needs a tall window; a short one
    // (a phone with the display zoomed) keeps them beside smaller fields, or the tool bar is crushed.
    val tall = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp >= 640
    val stacked = !fits && besideScale < 0.8f && tall
    // A short window (split screen, landscape): + and cancel go side by side, so the panel is as
    // low as the fields; the fields give up the width for the second button.
    val short = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 480
    val shortScale = ((panelWidth - besideStart - narrowInset * 2 - 48.dp * 2 - 8.dp) / fieldsWidth).coerceAtMost(1f)
    val panel = Modifier.fillMaxWidth().glass(RoundedCornerShape(22.dp)).background(Tk.Surface.copy(alpha = 0.6f))
    val fields: @Composable (Modifier) -> Unit = { modifier ->
        TimeInput(
            state = state,
            modifier = modifier,
            colors = TimePickerDefaults.colors(
                timeSelectorSelectedContainerColor = Tk.Focus,
                timeSelectorSelectedContentColor = Tk.OnFocus,
                timeSelectorUnselectedContainerColor = Tk.SheetRow,
                timeSelectorUnselectedContentColor = Tk.Primary,
                periodSelectorSelectedContainerColor = Tk.Focus,
                periodSelectorSelectedContentColor = Tk.OnFocus,
                periodSelectorUnselectedContentColor = Tk.Primary,
                periodSelectorBorderColor = Tk.GlassBorder,
            ),
        )
    }
    val add: @Composable () -> Unit = {
        // Same as iOS: + on the sage 강조 glass, 취소 as a glass capsule.
        GlassIconButton(
            R.drawable.ic_plus, stringResource(R.string.cd_add_time),
            { onAdd(com.tokipin.app.rules.TimeRules.canonical(state.hour, state.minute)) },
            Modifier.testTag("timeAdd"), accent = true,
        )
    }
    val cancel: @Composable (Boolean) -> Unit = { capsule ->
        if (capsule) {
            GlassCapsule(cancelText, onCancel, Modifier.testTag("timeCancel"),
                color = GlassTokens.cancelText, horizontalPadding = 14.dp)
        } else {
            GlassIconButton(R.drawable.ic_close, cancelText, onCancel, Modifier.testTag("timeCancel"), tint = GlassTokens.cancelText)
        }
    }
    fun scaled(scale: Float) = Modifier.layout { measurable, _ ->
        val wanted = fieldsWidth.roundToPx()
        val placeable = measurable.measure(androidx.compose.ui.unit.Constraints(minWidth = wanted, maxWidth = wanted))
        layout((placeable.width * scale).toInt(), (placeable.height * scale).toInt()) {
            placeable.placeWithLayer(0, 0) {
                scaleX = scale
                scaleY = scale
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
            }
        }
    }
    if (short && shortScale >= 0.7f) {
        Row(panel.padding(start = besideStart, end = narrowInset).padding(top = 10.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            fields(scaled(shortScale))
            Spacer(Modifier.weight(1f))
            cancel(false)
            Spacer(Modifier.width(8.dp))
            add()
        }
    } else if (stacked) {
        val scale = ((panelWidth - narrowInset * 2) / fieldsWidth).coerceAtMost(1f)
        Column(panel.padding(horizontal = narrowInset).padding(top = 10.dp, bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            fields(scaled(scale))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                cancel(panelWidth - 16.dp - 48.dp - 8.dp >= capsuleWidth)
                add()
            }
        }
    } else if (!fits) {
        Row(panel.padding(start = besideStart, end = narrowInset).padding(top = 10.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            fields(scaled(besideScale))
            Spacer(Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                add()
                Spacer(Modifier.height(8.dp))
                cancel(false)
            }
        }
    } else {
        Row(panel.padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            fields(Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                add()
                Spacer(Modifier.height(8.dp))
                cancel(cancelAsCapsule)
            }
        }
    }
    }
}
