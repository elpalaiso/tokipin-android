package com.tokipin.app.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tokipin.app.R
import java.time.LocalDate

/** Opened from the last entry of the browse view menu (Figma 04 · 설정). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(vm: AppViewModel) {
    var confirmRangeSamples by rememberSaveable { mutableStateOf(false) }
    var confirmLargeSamples by rememberSaveable { mutableStateOf(false) }
    // Tokipin에 한마디 opens inside the same sheet; back returns to the settings as they were.
    var feedbackOpen by rememberSaveable { mutableStateOf(false) }
    // 테마 opens inside the same sheet too (v0.10 theme · settingsRow).
    var themeOpen by rememberSaveable { mutableStateOf(false) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.export(uri)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.previewImport(uri)
    }
    val canImport = vm.tour == null && !vm.importReading && !vm.importWriting
    val canExport = vm.tour == null && !vm.journal.isEmpty
    val (sheetWidth, sheetPlace) = rememberSheetPlacement()
    ModalBottomSheet(
        // Never across a separating fold (v0.4 §6.3).
        sheetMaxWidth = sheetWidth, modifier = sheetPlace,
        onDismissRequest = vm::closeSettings,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Tk.Sheet,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        dragHandle = { SheetHandle() },
    ) {
        if (feedbackOpen) {
            BackHandler { feedbackOpen = false }
            FeedbackPage(onBack = { feedbackOpen = false })
            return@ModalBottomSheet
        }
        if (themeOpen) {
            BackHandler { themeOpen = false }
            ThemePage(onBack = { themeOpen = false })
            return@ModalBottomSheet
        }
        // Figma 561:7447: 설정 with a glass ×, then three sections of plain 52dp rows
        // (사용 환경 · 기록 · 도움말 및 정보). What each row does is read by TalkBack instead of
        // being printed under it (the same as iOS).
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 22.dp, end = 19.dp).padding(bottom = 28.dp)) {
            // Design review 2026-12-03: no ×; the sheet closes by its handle, a swipe down or back.
            Text(stringResource(R.string.settings), style = boldTitle(25.sp, 36.sp),
                modifier = Modifier.padding(top = 6.dp, bottom = 6.dp).semantics { heading() })
            Column(Modifier.padding(end = 3.dp)) {
                SectionTitle(stringResource(R.string.settings_section_general), top = 10.dp)
                // First in 사용 환경: the theme's name and ›; opens the picker in this sheet.
                SettingsRow(stringResource(R.string.settings_theme), tag = "themeRow",
                    value = stringResource(TkTheme.key.nameRes)) { themeOpen = true }
                SettingsSwitch(stringResource(R.string.settings_haptics), stringResource(R.string.settings_haptics_body),
                    vm.hapticsEnabled, "hapticsRow", vm::setHaptics)
                if (vm.usageAvailable) {
                    SettingsSwitch(stringResource(R.string.usage_label), stringResource(R.string.usage_body),
                        vm.usageEnabled, "usageRow", vm::chooseUsageSharing)
                }
                SectionTitle(stringResource(R.string.settings_section_records))
                SettingsRow(
                    stringResource(R.string.settings_export_short),
                    stringResource(if (canExport) R.string.settings_export_body else R.string.settings_export_empty),
                    enabled = canExport,
                ) { exportLauncher.launch("tokipin-records-${com.tokipin.app.rules.AppClock.today()}.json") }
                if (vm.tour == null) {
                    // Some document providers label exported .json files as generic data.
                    SettingsRow(
                        stringResource(R.string.settings_import_short), stringResource(R.string.settings_import_body),
                        enabled = canImport, busy = vm.importReading, tag = "importRecords",
                    ) { importLauncher.launch(arrayOf("*/*")) }
                }
                SectionTitle(stringResource(R.string.settings_section_help))
                // Available with or without records.
                SettingsRow(stringResource(R.string.settings_feedback), tag = "feedbackRow") { feedbackOpen = true }
                SettingsRow(stringResource(R.string.terms), tag = "termsRow") { vm.openPolicy(Policy.TERMS) }
                SettingsRow(stringResource(R.string.privacy_policy), tag = "privacyRow") { vm.openPolicy(Policy.PRIVACY) }
                if (vm.tour == null && com.tokipin.app.data.SampleData.AVAILABLE) {
                    // Debug builds only (src/debug); release builds omit these seed replacement controls.
                    SectionTitle(stringResource(R.string.debug_section))
                    SettingsRow(stringResource(R.string.debug_replay_onboarding), onClick = vm::replayOnboarding)
                    SettingsRow(stringResource(R.string.debug_samples)) { vm.replaceWithSamples(); vm.closeSettings() }
                    SettingsRow(stringResource(R.string.debug_range_samples)) { confirmRangeSamples = true }
                    SettingsRow(stringResource(R.string.debug_large_samples)) { confirmLargeSamples = true }
                    SettingsRow(stringResource(R.string.debug_clear)) { vm.clearAllRecords(); vm.closeSettings() }
                }
            }
        }
    }
    vm.importCounts?.let { counts ->
        AlertDialog(
            onDismissRequest = vm::cancelImport,
            title = { Text(stringResource(R.string.settings_import)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(if (!counts.hasAdditions) R.string.settings_import_none else R.string.settings_import_summary))
                    Text(stringResource(R.string.settings_import_new, counts.added))
                    // v0.8 storyImport: the stories that come in, hidden when there are none.
                    if (counts.stories > 0) Text(stringResource(R.string.settings_import_stories, counts.stories))
                    Text(stringResource(R.string.settings_import_existing, counts.existing))
                    Text(stringResource(R.string.settings_import_drafts, counts.drafted))
                }
            },
            confirmButton = {
                if (counts.hasAdditions) {
                    TextButton(onClick = vm::confirmImport, enabled = !vm.importWriting) {
                        Text(stringResource(R.string.settings_import_confirm))
                    }
                } else {
                    TextButton(onClick = vm::cancelImport) { Text(stringResource(R.string.cd_close)) }
                }
            },
            dismissButton = {
                if (counts.hasAdditions) {
                    TextButton(onClick = vm::cancelImport, enabled = !vm.importWriting) { Text(stringResource(R.string.cancel)) }
                }
            },
        )
    }
    if (confirmRangeSamples && com.tokipin.app.data.SampleData.AVAILABLE) {
        AlertDialog(
            onDismissRequest = { confirmRangeSamples = false },
            title = { Text(stringResource(R.string.debug_range_samples)) },
            text = { Text(stringResource(R.string.debug_range_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmRangeSamples = false
                    vm.replaceWithCalendarRangeSamples()
                    vm.closeSettings()
                }) { Text(stringResource(R.string.debug_range_replace)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmRangeSamples = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
    if (confirmLargeSamples && com.tokipin.app.data.SampleData.AVAILABLE) {
        AlertDialog(
            onDismissRequest = { confirmLargeSamples = false },
            title = { Text(stringResource(R.string.debug_large_samples)) },
            text = { Text(stringResource(R.string.debug_large_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmLargeSamples = false
                    vm.replaceWithLargeSamples()
                    vm.closeSettings()
                }) { Text(stringResource(R.string.debug_range_replace)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmLargeSamples = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

/**
 * Tokipin에 한마디 (Figma 267-1266): a mail draft to the support address, or the address copied.
 * Nothing is attached and nothing is sent by the app; sending stays the person's choice. When no
 * mail app opens or copying fails, the address is shown to select by hand.
 */
@Composable
private fun FeedbackPage(onBack: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val view = androidx.compose.ui.platform.LocalView.current
    val reduceMotion = LocalReduceMotion.current
    val address = stringResource(R.string.support_contact).trim()
    val copiedText = stringResource(R.string.feedback_copied)
    var copied by remember { mutableStateOf(false) }
    var showAddress by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(copied) { if (copied) { kotlinx.coroutines.delay(2_000); copied = false } }

    fun sendMail() {
        if (address.isEmpty()) { showAddress = true; return }
        val intent = android.content.Intent(android.content.Intent.ACTION_SENDTO, android.net.Uri.parse("mailto:$address"))
            .putExtra(android.content.Intent.EXTRA_EMAIL, arrayOf(address))
        try {
            context.startActivity(intent)
        } catch (e: android.content.ActivityNotFoundException) {
            showAddress = true
        } catch (e: SecurityException) {
            showAddress = true
        }
    }

    fun copyAddress() {
        if (address.isEmpty()) { showAddress = true; return }
        val ok = runCatching {
            val clipboard = context.getSystemService(android.content.ClipboardManager::class.java)!!
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText(address, address))
        }.isSuccess
        if (!ok) { showAddress = true; return }
        copied = true
        view.announceForAccessibility(copiedText)
    }

    val fade = androidx.compose.animation.core.tween<Float>(if (reduceMotion) 0 else 200)
    // Figma 561:7542 · 561:7612: "‹ 설정" capsule, the title, the lead, then two full-width glass
    // buttons; when no mail app opens, the address under them to select by hand.
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 28.dp).testTag("feedbackPage")) {
        GlassBackCapsule(
            stringResource(R.string.settings), stringResource(R.string.cd_back_to_settings), onBack,
            Modifier.padding(start = 18.dp, top = 10.dp).testTag("feedbackBack"),
        )
        Column(Modifier.padding(horizontal = 22.dp)) {
            Text(stringResource(R.string.settings_feedback), style = boldTitle(25.sp, 36.sp),
                modifier = Modifier.padding(top = 25.dp).semantics { heading() })
            Text(
                stringResource(R.string.feedback_lead),
                style = TkType.body.copy(fontSize = 19.sp, lineHeight = 27.sp, fontWeight = FontWeight.Normal),
                modifier = Modifier.padding(top = 25.dp),
            )
            GlassCapsule(
                stringResource(R.string.feedback_mail), ::sendMail,
                Modifier.padding(top = 36.dp).fillMaxWidth().heightIn(min = 52.dp).testTag("feedbackMail"),
                leading = R.drawable.ic_mail, iconSize = 22.dp, iconGap = 6.dp,
            )
            Box(
                Modifier.padding(top = 15.dp).fillMaxWidth().heightIn(min = 52.dp)
                    .glassButton(::copyAddress, CapsuleShape)
                    .testTag("feedbackCopy")
                    .semantics(mergeDescendants = true) { },
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.animation.Crossfade(copied, animationSpec = fade, label = "copied") { done ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TkIcon(if (done) R.drawable.ic_check else R.drawable.ic_copy, size = 22.dp)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(if (done) R.string.feedback_copied else R.string.feedback_copy), style = GlassLabel.copy(color = Tk.Primary))
                    }
                }
            }
            androidx.compose.animation.AnimatedVisibility(
                showAddress,
                enter = androidx.compose.animation.fadeIn(fade),
                exit = androidx.compose.animation.fadeOut(fade),
            ) {
                Column(Modifier.fillMaxWidth().padding(top = 34.dp)) {
                    Text(stringResource(R.string.feedback_fallback), style = TkType.small.copy(fontSize = 14.sp, lineHeight = 20.sp, color = Tk.Secondary))
                    Spacer(Modifier.height(19.dp))
                    androidx.compose.foundation.text.selection.SelectionContainer {
                        Text(address, style = boldTitle(18.sp, 26.sp), modifier = Modifier.testTag("feedbackAddress"))
                    }
                }
            }
        }
    }
}

/** 42 × 4dp handle of the settings sheets (Figma 561:7490). */
@Composable
internal fun SheetHandle(width: androidx.compose.ui.unit.Dp = 42.dp) {
    Box(Modifier.padding(top = 10.dp).size(width, 4.dp).background(Tk.Handle, RoundedCornerShape(2.dp)))
}

/** A section title (13sp bold sage) over its rows. */
@Composable
private fun SectionTitle(text: String, top: androidx.compose.ui.unit.Dp = 18.dp) {
    Text(
        text, style = boldTitle(13.sp, 19.sp, Tk.Secondary),
        modifier = Modifier.padding(top = top, bottom = 6.dp).semantics { heading() },
    )
}

private val RowLine get() = Tk.Divider

/** A 52dp row that opens something: label, chevron (or a spinner while busy), the line under it. */
@Composable
private fun SettingsRow(
    label: String,
    hint: String? = null,
    enabled: Boolean = true,
    busy: Boolean = false,
    tag: String? = null,
    value: String? = null,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .then(if (tag != null) Modifier.testTag(tag) else Modifier)
            .semantics(mergeDescendants = true) { if (hint != null) contentDescription = "$label, $hint" }
            .drawBehind { drawLine(RowLine, androidx.compose.ui.geometry.Offset(0f, size.height - 0.5f), androidx.compose.ui.geometry.Offset(size.width, size.height - 0.5f), 1.dp.toPx()) }
            .padding(start = 4.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = TkType.body.copy(fontSize = 16.sp, fontWeight = FontWeight.Normal, color = if (enabled) Tk.Primary else Tk.Muted),
            modifier = Modifier.weight(1f).padding(vertical = 12.dp))
        if (value != null) {
            Text(value, style = TkType.body.copy(fontSize = 15.sp, fontWeight = FontWeight.Normal, color = Tk.Secondary),
                modifier = Modifier.padding(start = 12.dp, end = 6.dp))
        }
        if (busy) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
        else TkIcon(R.drawable.ic_chevron_right, size = 18.dp, tint = if (enabled) Tk.Primary else Tk.Muted)
    }
}

@Composable
private fun SettingsSwitch(label: String, description: String, checked: Boolean, tag: String, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).toggleable(checked, role = Role.Switch, onValueChange = onChange)
            .testTag(tag)
            .semantics(mergeDescendants = true) { contentDescription = "$label, $description" }
            .drawBehind { drawLine(RowLine, androidx.compose.ui.geometry.Offset(0f, size.height - 0.5f), androidx.compose.ui.geometry.Offset(size.width, size.height - 0.5f), 1.dp.toPx()) }
            .padding(start = 4.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = TkType.body.copy(fontSize = 16.sp, fontWeight = FontWeight.Normal), modifier = Modifier.weight(1f).padding(vertical = 12.dp))
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked, onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedTrackColor = Tk.Focus, checkedThumbColor = Tk.Primary, checkedBorderColor = Tk.Focus,
                uncheckedTrackColor = Tk.SheetRow, uncheckedThumbColor = Tk.Primary, uncheckedBorderColor = Tk.SheetRow,
            ),
        )
    }
}

@Composable
fun PolicyScreen(policy: Policy, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val privacy = policy == Policy.PRIVACY
    val title = if (privacy) R.string.privacy_policy else R.string.terms
    val lead = if (privacy) R.string.privacy_lead else R.string.terms_lead
    TkBackground {
        Column(Modifier.fillMaxSize().contentColumn().statusBarsPadding()) {
            // Same chrome as Tokipin에 한마디: "‹ 설정" glass capsule, then the title (iOS matches).
            GlassBackCapsule(
                stringResource(R.string.settings), stringResource(R.string.cd_back_to_settings), onBack,
                Modifier.padding(start = 16.dp, top = 12.dp).testTag("policyBack"),
            )
            Text(stringResource(title), style = boldTitle(25.sp, 36.sp),
                modifier = Modifier.padding(start = 22.dp, end = 22.dp, top = 22.dp, bottom = 14.dp).semantics { heading() })
            HorizontalDivider(color = Tk.Divider, modifier = Modifier.padding(horizontal = 20.dp))
            Column(
                Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 24.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.policy_revision), style = TkType.small.copy(color = Tk.Focus))
                Text(stringResource(lead), style = TkType.body.copy(fontSize = 17.sp, lineHeight = 27.sp))
                if (privacy) {
                    PolicySection(R.string.privacy_h1, R.string.privacy_b1)
                    PolicySection(R.string.privacy_h2, R.string.privacy_b2)
                    PolicySection(R.string.privacy_h3, R.string.privacy_b3)
                    PolicySection(R.string.privacy_usage_title, R.string.privacy_usage_choice, R.string.privacy_usage_body, R.string.privacy_usage_transfer)
                    PolicyLink(stringResource(R.string.privacy_google_info), "https://policies.google.com/technologies/partner-sites")
                    PolicyLink(stringResource(R.string.privacy_google_retention), "https://support.google.com/analytics/answer/7667196")
                    PolicyLink(stringResource(R.string.privacy_google_contact), "https://support.google.com/policies/contact/general_privacy_form")
                    PolicySection(R.string.privacy_h4, R.string.privacy_b4)
                    PolicySection(R.string.privacy_web_title, R.string.privacy_web_body)
                    PolicySection(R.string.privacy_support_title, R.string.privacy_support_body)
                    PolicySection(R.string.privacy_h5, R.string.privacy_b5)
                } else {
                    PolicySection(R.string.terms_h1, R.string.terms_b1)
                    PolicySection(R.string.terms_practice_title, R.string.terms_practice_body)
                    PolicySection(R.string.terms_h2, R.string.terms_b2)
                    PolicySection(R.string.terms_h3, R.string.terms_b3)
                    PolicySection(R.string.terms_h4, R.string.terms_b4)
                }
                val address = stringResource(R.string.support_contact)
                PolicyLink(address, "mailto:$address")
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun PolicySection(headingId: Int, vararg paragraphIds: Int) {
    Spacer(Modifier.height(6.dp))
    Text(stringResource(headingId), style = TkType.body.copy(fontSize = 17.sp), modifier = Modifier.semantics { heading() })
    paragraphIds.forEach { id ->
        Text(stringResource(id), style = TkType.label.copy(fontSize = 15.sp, lineHeight = 24.sp, color = Tk.Secondary))
    }
}

@Composable
private fun PolicyLink(label: String, url: String) {
    val uriHandler = LocalUriHandler.current
    var showAddress by rememberSaveable(url) { mutableStateOf(false) }
    TextButton(onClick = {
        try {
            uriHandler.openUri(url)
        } catch (_: IllegalArgumentException) {
            showAddress = true
        }
    }) {
        Text(label, style = TkType.label.copy(color = Tk.Focus, textDecoration = TextDecoration.Underline))
    }
    if (showAddress) {
        SelectionContainer {
            Text(url.removePrefix("mailto:"), style = TkType.small)
        }
    }
}

/** Shown only when the read takes long enough to notice (Figma 04 · 기록 불러오기, 벤토 스켈레톤). */
@Composable
fun LoadingSkeleton() {
    val description = stringResource(R.string.loading)
    TkBackground {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().padding(16.dp).semantics(mergeDescendants = true) {
                contentDescription = description
            },
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row { Bone(Modifier.width(76.dp).height(34.dp)); Spacer(Modifier.weight(1f)); Bone(Modifier.width(34.dp).height(34.dp)); Spacer(Modifier.width(18.dp)); Bone(Modifier.width(34.dp).height(34.dp)) }
            Bone(Modifier.width(74.dp).height(12.dp))
            Bone(Modifier.fillMaxWidth().height(150.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Bone(Modifier.weight(1f).height(130.dp)); Bone(Modifier.weight(1f).height(130.dp))
            }
        }
    }
}

@Composable
private fun Bone(modifier: Modifier) {
    Box(modifier.clip(RoundedCornerShape(18.dp)).background(Tk.Primary.copy(alpha = 0.07f)))
}

@Composable
fun LoadFailedScreen(onRetry: () -> Unit) {
    TkBackground {
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(24.dp).padding(top = 48.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(stringResource(R.string.load_failed_title), style = TkType.title, modifier = Modifier.semantics { heading() })
            Text(stringResource(R.string.load_failed_body), style = TkType.label)
            GlassCapsule(stringResource(R.string.editor_retry), onRetry, Modifier.testTag("loadRetry"))
        }
    }
}
