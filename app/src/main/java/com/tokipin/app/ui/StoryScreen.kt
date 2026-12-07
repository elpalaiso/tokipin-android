package com.tokipin.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tokipin.app.R
import com.tokipin.app.data.DayStory

/**
 * Proposal day-story · 쓰기 화면: ‹, the date capsule (shown only, never changed) and ✓ — no tools,
 * no ⋯, no date picker; placed like the editor header without ⋯. One multi-line field, focused
 * on open, "이날의 이야기" while empty, line breaks but no formatting, 1,000 characters at most with
 * the count from 900 at the bottom trailing corner. ✓ saves (blank removes the story); ‹ and system
 * back keep the text as the day's draft.
 */
@Composable
fun StoryScreen(vm: AppViewModel) {
    val date = vm.storyDate ?: return
    val keyboard = LocalSoftwareKeyboardController.current
    val view = LocalView.current
    val focus = remember { FocusRequester() }
    // Saveable so a rotation, fold/unfold or resize keeps the cursor (UX v0.4 §5).
    var field by rememberSaveable(date, stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(vm.storyText, TextRange(vm.storyText.length)))
    }
    if (field.text != vm.storyText && field.composition == null) field = TextFieldValue(vm.storyText, TextRange(vm.storyText.length))
    // Counted on every keystroke: below the counter's threshold in UTF-16 units it is below it in
    // characters too, and the exact count is not shown, so the grapheme walk is skipped.
    val length = if (field.text.length < DayStory.COUNTER_FROM) field.text.length else DayStory.length(field.text)
    val format = remember(com.tokipin.app.AppLocale.format) { java.text.NumberFormat.getIntegerInstance(com.tokipin.app.AppLocale.format) }
    val limitText = format.format(DayStory.LIMIT)
    val spokenCount = stringResource(R.string.cd_story_count, format.format(length), limitText)

    BackHandler { vm.leaveStory() }
    // Recreated (language or font size change) with the keyboard down: leave it down.
    val keyboardWasDown = rememberKeyboardWasDown()
    LaunchedEffect(date) {
        androidx.compose.runtime.withFrameNanos { }
        if (!keyboardWasDown) { runCatching { focus.requestFocus() }; keyboard?.show() }
    }
    // TalkBack hears the count ("1,000자, 최대 1,000자") once when it appears and once at the limit.
    var announcedCount by remember { mutableStateOf(length >= DayStory.COUNTER_FROM) }
    var announcedLimit by remember { mutableStateOf(length >= DayStory.LIMIT) }
    LaunchedEffect(length >= DayStory.COUNTER_FROM, length >= DayStory.LIMIT) {
        if (length >= DayStory.LIMIT) {
            if (!announcedLimit) { announcedLimit = true; @Suppress("DEPRECATION") view.announceForAccessibility(spokenCount) }
        } else announcedLimit = false
        if (length >= DayStory.COUNTER_FROM) {
            if (!announcedCount && length < DayStory.LIMIT) { announcedCount = true; @Suppress("DEPRECATION") view.announceForAccessibility(spokenCount) }
        } else announcedCount = false
    }

    TkBackground {
        Column(Modifier.fillMaxSize().contentColumn().statusBarsPadding().navigationBarsPadding().imePadding()) {
            BarTextScale { StoryHeader(vm, date) }
            val placeholder = stringResource(R.string.story_placeholder)
            FullTextScale {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    BasicTextField(
                        value = field,
                        onValueChange = { value ->
                            val limited = DayStory.limit(field.text, value.text)
                            val next = when {
                                limited == null -> value
                                limited.cursor < 0 && limited.text == field.text -> field
                                limited.cursor < 0 -> value.copy(text = limited.text)
                                else -> TextFieldValue(limited.text, TextRange(limited.cursor))
                            }
                            field = next
                            if (next.text != vm.storyText) vm.updateStory(next.text)
                        },
                        textStyle = StoryStyle,
                        cursorBrush = SolidColor(Tk.Primary),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                            .padding(horizontal = 24.dp).padding(top = 20.dp, bottom = 48.dp)
                            .focusRequester(focus).keepFocusAcrossLayouts(focus)
                            .testTag("storyField")
                            .semantics { contentDescription = placeholder },
                        decorationBox = { inner ->
                            Box {
                                if (field.text.isEmpty()) Text(placeholder, style = StoryStyle.copy(color = Tk.Muted))
                                inner()
                            }
                        },
                    )
                    // v0.8 §3: 13, secondary, right above the keyboard (or the bottom safe area), 20 from
                    // the trailing edge. An imported story over the limit shows "1,200 / 1,000".
                    if (length >= DayStory.COUNTER_FROM) {
                        Text(
                            stringResource(R.string.story_count, format.format(length), limitText),
                            style = TkType.small.copy(fontSize = 13.sp, lineHeight = 18.sp, color = Tk.Secondary),
                            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 12.dp)
                                .testTag("storyCount").semantics { contentDescription = spokenCount },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StoryHeader(vm: AppViewModel, date: java.time.LocalDate) {
    val label = com.tokipin.app.rules.DateHeaders.editor(date)
    EditorTopBar(
        hasMore = false,
        back = { GlassIconButton(R.drawable.ic_back, stringResource(R.string.cd_story_back), vm::leaveStory, Modifier.testTag("storyBack")) },
        date = {
            // Shown only: the date of the story cannot be changed here, so no ⌄ and no action.
            Box(
                Modifier.heightIn(min = com.tokipin.app.rules.Chrome.DATE_CAPSULE_HEIGHT.dp)
                    .glassSurface(if (LocalHighContrast.current) GlassSurface.Opaque else GlassSurface.Normal, CapsuleShape)
                    .padding(horizontal = DATE_CAPSULE_PADDING)
                    .testTag("storyDate")
                    .semantics(mergeDescendants = true) { contentDescription = DateWords.spoken(date) },
                contentAlignment = Alignment.Center,
            ) { Text(label, style = GlassLabel.copy(color = Tk.Primary), maxLines = 1) }
        },
        actions = {
            GlassIconButton(R.drawable.ic_check, stringResource(R.string.cd_save_story), vm::saveStory, Modifier.testTag("storySave"), enabled = !vm.storySaveBlocked)
        },
    )
}
