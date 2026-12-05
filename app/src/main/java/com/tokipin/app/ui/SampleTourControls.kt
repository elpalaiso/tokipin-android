package com.tokipin.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import com.tokipin.app.R
import com.tokipin.app.rules.Chrome
import com.tokipin.app.rules.NavEvent
import com.tokipin.app.rules.ThemeRules
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import kotlinx.coroutines.delay

internal val LocalCloseDeveloperReplay = androidx.compose.runtime.staticCompositionLocalOf<(() -> Unit)?> { null }

private val accent get() = Tk.Focus
private val ink get() = Tk.OnFocus
private val shape = RoundedCornerShape(14.dp)

/** The sage ring on the control a hint points at (Figma 561:7745: 2dp, 85 %, radius 15). */
internal fun Modifier.tourTarget(active: Boolean, ring: androidx.compose.ui.graphics.Shape = RoundedCornerShape(15.dp)) =
    if (active) border(2.dp, Tk.Focus.copy(alpha = 0.85f), ring) else this

@Composable
/** [replayClose]: false where the screen's own header already shows the developer replay's ×. */
internal fun SampleControls(vm: AppViewModel, inline: Boolean = false, replayClose: Boolean = true, onNext: () -> Unit = { vm.tour?.next(vm) }) {
    val tour = vm.tour ?: return
    if (tour.sheet == TourSheet.Invitation || tour.sheet == TourSheet.PreviewUsage) return
    val rail = if (inline) Modifier else Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp)
    Row(rail.testTag("onboarding"),
        horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
        val close = LocalCloseDeveloperReplay.current
        if (close != null && !inline && replayClose) {
            DeveloperReplayClose(close)
            Spacer(Modifier.weight(1f))
        }
        if (tour.guided) {
            if (vm.screen == Screen.Search) GlassIconButton(R.drawable.ic_close, stringResource(R.string.onboarding_dismiss_guide), tour::exitOptions)
            val screen = vm.screen
            val currentCue = tour.currentCue(vm)
            SampleAction(stringResource(R.string.onboarding_next), {
                // A real gesture or IME commit may already have advanced the button that received this tap.
                if (vm.screen == screen && currentCue == tour.currentCue(vm)) onNext()
            }, Modifier.testTag("sampleNext"), actionLabel = stringResource(R.string.onboarding_run_action))
        } else {
            val replay = if (vm.screen == Screen.Editor) R.string.onboarding_replay_editor else R.string.onboarding_replay_explore
            GlassIconButton(R.drawable.ic_bubble, stringResource(replay), { tour.replay(vm) }, Modifier.testTag("sampleReplay"))
            Spacer(Modifier.width(9.dp))
            SampleAction(stringResource(R.string.onboarding_start), tour::invite, Modifier.testTag("sampleEarlyStart"))
        }
    }
}

@Composable
internal fun DeveloperReplayClose(onClose: () -> Unit) {
    GlassIconButton(R.drawable.ic_close, stringResource(R.string.cd_close), onClose, Modifier.testTag("developerReplayClose"))
}

@Composable
internal fun SampleHint(vm: AppViewModel, message: Int, modifier: Modifier = Modifier, inset: androidx.compose.ui.unit.Dp = 18.dp) {
    val tour = vm.tour ?: return
    if (!tour.guided || tour.sheet == TourSheet.Invitation) return
    // Figma 561:7732: a light sage bubble (radius 14) with its own 48dp ×.
    Row(modifier.padding(horizontal = inset, vertical = 2.dp).widthIn(max = 380.dp).heightIn(min = 52.dp).background(accent, shape).testTag("sampleGuide"),
        verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(message), style = TkType.label.copy(color = ink, fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.Normal),
            modifier = Modifier.weight(1f, fill = false).padding(start = 12.dp, top = 8.dp, bottom = 8.dp)
                .semantics { liveRegion = LiveRegionMode.Polite })
        val close = if (vm.screen == Screen.Editor) R.string.onboarding_dismiss_editor else R.string.onboarding_dismiss_guide
        RoundIconButton(R.drawable.ic_close, stringResource(close), tour::exitOptions, Modifier.testTag("sampleDismiss"), glass = false, tint = ink, iconSize = 16.dp)
    }
}

@Composable
internal fun SampleReceipt(tour: SampleTour) {
    val text = tour.receipt
    if (text == 0) return
    val a11y = LocalAccessibilityManager.current
    LaunchedEffect(text) {
        delay(a11y?.calculateRecommendedTimeoutMillis(4_000, containsText = true) ?: 4_000)
        tour.clearReceipt()
    }
    Text(stringResource(text), style = TkType.label, modifier = Modifier.padding(horizontal = 16.dp, vertical = 3.dp)
        .semantics { liveRegion = LiveRegionMode.Polite }.testTag("sampleReceipt"))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SampleExitSheet(vm: AppViewModel, onStart: () -> Unit) {
    val tour = vm.tour ?: return
    val sheet = tour.sheet ?: return
    if (sheet == TourSheet.PreviewUsage) {
        val close = LocalCloseDeveloperReplay.current ?: return
        FullTextScale { UsageSharingSheet(onPresented = {}, onChoice = { close() }, onNotNow = close) }
        return
    }
    val finish = sheet == TourSheet.Invitation
    val chrome = Chrome.sheet(if (finish) Chrome.Sheet.START_OWN_RECORDS else Chrome.Sheet.TOUR_GUIDE_CLOSE)
    val dismiss = if (finish) tour::explore else tour::cancelOptions
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(sheet) { keyboard?.hide() }
    val (sheetWidth, sheetPlace) = rememberSheetPlacement()
    ModalBottomSheet(onDismissRequest = dismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        // v0.4 §3: the tour's last question stays within the single column's width, and never
        // across a separating fold (§6.3).
        containerColor = Tk.Sheet, dragHandle = if (chrome.handle) { { SheetHandle() } } else null, sheetMaxWidth = sheetWidth, modifier = sheetPlace,
        // v0.5 sheetChrome: 내 기록 시작 asks for 시작 alone; a tap outside, a drag and system back
        // all leave it open. The guide sheet closes every way.
        sheetGesturesEnabled = Chrome.Dismiss.SWIPE_DOWN in chrome.dismiss,
        properties = androidx.compose.material3.ModalBottomSheetProperties(
            shouldDismissOnBackPress = Chrome.Dismiss.SYSTEM_BACK in chrome.dismiss,
            shouldDismissOnClickOutside = Chrome.Dismiss.SCRIM_TAP in chrome.dismiss,
        )) { FullTextScale {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Design review 2026-12-03: neither sheet has an ×. 내 기록 시작 asks only for 시작; the
            // guide sheet's own 계속 둘러보기 returns to the tour.
            val title = if (finish) R.string.onboarding_invitation else if (vm.screen == Screen.Editor) R.string.onboarding_dismiss_editor else R.string.onboarding_dismiss_guide
            Text(stringResource(title), style = TkType.title, modifier = Modifier.padding(top = 6.dp, bottom = 4.dp).semantics { heading() })
            if (finish) {
                // v0.11 sheetChrome.startOwnRecords actions: theme dots, then 시작. The column's 12dp
                // spacing plus these paddings give theme.startSheet's 31 · 20 · 24 (title bottom pad 4).
                StartThemeDots(Modifier.padding(top = (ThemeRules.START_TITLE_TO_DOTS - 4 - 12).dp))
                Text(stringResource(R.string.onboarding_theme_hint), style = TkType.label.copy(color = Tk.Secondary, fontSize = 13.sp, lineHeight = 18.sp),
                    modifier = Modifier.padding(top = (ThemeRules.START_DOTS_TO_HINT - 12).dp, bottom = (ThemeRules.START_HINT_TO_START - 12).dp)
                        .testTag("startThemeHint"))
            }
            if (!finish) SampleAction(stringResource(R.string.onboarding_keep_exploring), tour::explore, Modifier.fillMaxWidth().testTag("sampleExplore"), primary = false)
            SampleAction(stringResource(R.string.onboarding_start), if (finish) onStart else tour::invite,
                Modifier.fillMaxWidth().testTag(if (finish) "onboardingStart" else "sampleEarlyStart"))
        }
    } }
}

/**
 * Native UX v0.11 `theme.startSheet`: the colour dots on '내 기록 시작' — cocoa, moon, sage, ink, each
 * its theme's backdrop with a 1dp `line.cardBorder` and its accent in the middle. The current theme
 * carries a ring in the current `accent.fill`, drawn outside the dot. A tap applies and stores the
 * theme at once (the same key as Settings › 테마); the sheet stays. One single-choice group, read by
 * theme name. Dot size and gaps are dp, so they do not grow with the text.
 */
@Composable
private fun StartThemeDots(modifier: Modifier = Modifier) {
    val haptics = LocalHaptics.current
    val current = TkTheme.key
    val ringColour = Tk.Focus
    Row(modifier.selectableGroup().testTag("startThemeDots"),
        horizontalArrangement = Arrangement.spacedBy(ThemeRules.START_DOT_GAP.dp)) {
        ThemeKey.entries.forEach { key ->
            val p = key.palette
            val selected = key == current
            val name = stringResource(key.nameRes)
            Box(Modifier.size(ThemeRules.START_DOT.dp)
                .drawBehind {
                    if (selected) {
                        val w = ThemeRules.START_RING_WIDTH.dp.toPx()
                        drawCircle(ringColour, radius = (ThemeRules.START_RING.dp.toPx() - w) / 2, style = Stroke(w))
                    }
                }
                .clip(CircleShape)
                .selectable(selected, role = Role.RadioButton) { if (TkTheme.choose(key)) haptics.report(NavEvent.THEME_PICK) }
                .semantics { contentDescription = name }
                .background(backgroundBrush(p))
                .border(ThemeRules.START_DOT_BORDER.dp, p.lineCardBorder, CircleShape)
                .testTag("startTheme_${key.key}"),
                contentAlignment = Alignment.Center) {
                Box(Modifier.size(ThemeRules.START_ACCENT_DOT.dp).background(p.accentFill, CircleShape))
            }
        }
    }
}

/** 다음 · 시작 and the sheet choices: glass capsules (Figma 561:7698 · 561:7783). */
@Composable
private fun SampleAction(text: String, click: () -> Unit, modifier: Modifier, primary: Boolean = true, actionLabel: String? = null) {
    GlassCapsule(
        text, click, modifier, color = if (primary) GlassTokens.onboardingText else GlassTokens.cancelText,
        horizontalPadding = 20.dp, onClickLabel = actionLabel,
    )
}
