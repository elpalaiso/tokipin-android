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
    ) {
        if (feedbackOpen) {
            BackHandler { feedbackOpen = false }
            FeedbackPage(onBack = { feedbackOpen = false })
            return@ModalBottomSheet
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.settings), style = TkType.title, modifier = Modifier.weight(1f).semantics { heading() })
                RoundIconButton(R.drawable.ic_close, stringResource(R.string.cd_close), vm::closeSettings, glass = false, background = Tk.SheetRow)
            }
            Group {
                SettingsSwitch(stringResource(R.string.settings_haptics), stringResource(R.string.settings_haptics_body),
                    vm.hapticsEnabled, "hapticsRow", vm::setHaptics)
                if (vm.usageAvailable) {
                    HorizontalDivider(color = Tk.Divider, modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsSwitch(stringResource(R.string.usage_label), stringResource(R.string.usage_body),
                        vm.usageEnabled, "usageRow", vm::chooseUsageSharing)
                }
                HorizontalDivider(color = Tk.Divider, modifier = Modifier.padding(horizontal = 16.dp))
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 64.dp)
                        .clickable(enabled = canExport, role = Role.Button) {
                            exportLauncher.launch("tokipin-records-${com.tokipin.app.rules.AppClock.today()}.json")
                        }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.settings_export), style = TkType.body.copy(color = if (canExport) Tk.Primary else Tk.Muted))
                        Text(
                            stringResource(if (canExport) R.string.settings_export_body else R.string.settings_export_empty),
                            style = TkType.small,
                        )
                    }
                    TkIcon(R.drawable.ic_download, size = 20.dp, tint = if (canExport) Tk.Primary else Tk.Muted)
                }
                HorizontalDivider(color = Tk.Divider, modifier = Modifier.padding(horizontal = 16.dp))
                if (vm.tour == null) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 64.dp)
                            .clickable(enabled = canImport, role = Role.Button) {
                                // Some document providers label exported .json files as generic data.
                                importLauncher.launch(arrayOf("*/*"))
                            }
                            .testTag("importRecords")
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.settings_import), style = TkType.body)
                            Text(stringResource(R.string.settings_import_body), style = TkType.small)
                        }
                        if (vm.importReading) CircularProgressIndicator(modifier = Modifier.size(20.dp))
                        else TkIcon(R.drawable.ic_upload, size = 20.dp)
                    }
                    HorizontalDivider(color = Tk.Divider, modifier = Modifier.padding(horizontal = 16.dp))
                }
                // Available with or without records.
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp)
                        .clickable(role = Role.Button) { feedbackOpen = true }
                        .testTag("feedbackRow")
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TkIcon(R.drawable.ic_bubble, size = 20.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.settings_feedback), style = TkType.body, modifier = Modifier.weight(1f))
                    TkIcon(R.drawable.ic_chevron_right, size = 18.dp)
                }
            }
            if (vm.tour == null && com.tokipin.app.data.SampleData.AVAILABLE) {
                // Debug builds only (src/debug); release builds omit these seed replacement controls.
                Text(stringResource(R.string.debug_section), style = TkType.body.copy(fontSize = 15.sp), modifier = Modifier.padding(top = 4.dp))
                Group {
                    LinkRow(stringResource(R.string.debug_replay_onboarding), vm::replayOnboarding)
                    HorizontalDivider(color = Tk.Divider, modifier = Modifier.padding(horizontal = 16.dp))
                    LinkRow(stringResource(R.string.debug_samples)) { vm.replaceWithSamples(); vm.closeSettings() }
                    HorizontalDivider(color = Tk.Divider, modifier = Modifier.padding(horizontal = 16.dp))
                    LinkRow(stringResource(R.string.debug_range_samples)) { confirmRangeSamples = true }
                    HorizontalDivider(color = Tk.Divider, modifier = Modifier.padding(horizontal = 16.dp))
                    LinkRow(stringResource(R.string.debug_large_samples)) { confirmLargeSamples = true }
                    HorizontalDivider(color = Tk.Divider, modifier = Modifier.padding(horizontal = 16.dp))
                    LinkRow(stringResource(R.string.debug_clear)) { vm.clearAllRecords(); vm.closeSettings() }
                }
            }
            Text(stringResource(R.string.settings_storage_title), style = TkType.body.copy(fontSize = 15.sp), modifier = Modifier.padding(top = 4.dp))
            Text(stringResource(R.string.settings_storage_body), style = TkType.label)
            Group {
                LinkRow(stringResource(R.string.privacy_policy)) { vm.openPolicy(Policy.PRIVACY) }
                HorizontalDivider(color = Tk.Divider, modifier = Modifier.padding(horizontal = 16.dp))
                LinkRow(stringResource(R.string.terms)) { vm.openPolicy(Policy.TERMS) }
            }
        }
    }
    vm.importCounts?.let { counts ->
        AlertDialog(
            onDismissRequest = vm::cancelImport,
            title = { Text(stringResource(R.string.settings_import)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(if (counts.added == 0) R.string.settings_import_none else R.string.settings_import_summary))
                    Text(stringResource(R.string.settings_import_new, counts.added))
                    Text(stringResource(R.string.settings_import_existing, counts.existing))
                    Text(stringResource(R.string.settings_import_drafts, counts.drafted))
                }
            },
            confirmButton = {
                if (counts.added > 0) {
                    TextButton(onClick = vm::confirmImport, enabled = !vm.importWriting) {
                        Text(stringResource(R.string.settings_import_confirm))
                    }
                } else {
                    TextButton(onClick = vm::cancelImport) { Text(stringResource(R.string.cd_close)) }
                }
            },
            dismissButton = {
                if (counts.added > 0) {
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
    Column(Modifier.fillMaxWidth().padding(bottom = 28.dp).testTag("feedbackPage")) {
        Row(Modifier.fillMaxWidth().height(62.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundIconButton(R.drawable.ic_back, stringResource(R.string.cd_back_to_settings), onBack, glass = false)
            Spacer(Modifier.width(2.dp))
            Text(stringResource(R.string.settings_feedback), style = TkType.title, modifier = Modifier.semantics { heading() })
        }
        Column(Modifier.padding(horizontal = 22.dp)) {
            Text(
                stringResource(R.string.feedback_lead),
                style = TkType.body.copy(fontSize = 19.sp, lineHeight = 30.sp),
                modifier = Modifier.padding(top = 28.dp),
            )
            Row(
                Modifier.padding(top = 40.dp).fillMaxWidth().heightIn(min = 52.dp)
                    .clip(RoundedCornerShape(26.dp)).background(Color(0xFFD5E0CC))
                    .clickable(role = Role.Button, onClick = ::sendMail)
                    .testTag("feedbackMail"),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TkIcon(R.drawable.ic_mail, size = 18.dp, tint = Color(0xFF263028))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.feedback_mail), style = TkType.body.copy(fontSize = 16.sp, color = Color(0xFF263028)))
            }
            Row(
                Modifier.padding(top = 16.dp).fillMaxWidth().heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .clickable(role = Role.Button, onClick = ::copyAddress)
                    .testTag("feedbackCopy")
                    .semantics(mergeDescendants = true) { },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                androidx.compose.animation.Crossfade(copied, animationSpec = fade, label = "copied") { done ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TkIcon(if (done) R.drawable.ic_check else R.drawable.ic_copy, size = 16.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(if (done) R.string.feedback_copied else R.string.feedback_copy), style = TkType.label.copy(fontSize = 15.sp, color = Tk.Primary))
                    }
                }
            }
            androidx.compose.animation.AnimatedVisibility(
                showAddress,
                enter = androidx.compose.animation.fadeIn(fade),
                exit = androidx.compose.animation.fadeOut(fade),
            ) {
                Column(Modifier.fillMaxWidth().padding(top = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.feedback_fallback), style = TkType.small.copy(fontSize = 13.sp, color = Tk.Secondary), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    Spacer(Modifier.height(12.dp))
                    androidx.compose.foundation.text.selection.SelectionContainer {
                        Text(address, style = TkType.body.copy(fontSize = 16.sp), modifier = Modifier.testTag("feedbackAddress"))
                    }
                }
            }
        }
    }
}

@Composable
private fun Group(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Tk.SheetRow.copy(alpha = 0.7f))) { content() }
}

@Composable
private fun SettingsSwitch(label: String, description: String, checked: Boolean, tag: String, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 62.dp).toggleable(checked, role = Role.Switch, onValueChange = onChange)
            .testTag(tag).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = TkType.body)
            Text(description, style = TkType.small.copy(fontSize = 13.sp, lineHeight = 19.sp))
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = null,
            colors = SwitchDefaults.colors(checkedTrackColor = Tk.Focus, checkedThumbColor = Tk.Surface))
    }
}

@Composable
private fun LinkRow(text: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = TkType.body, modifier = Modifier.weight(1f))
        TkIcon(R.drawable.ic_chevron_right, size = 18.dp)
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
            Row(Modifier.fillMaxWidth().height(62.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundIconButton(R.drawable.ic_back, stringResource(R.string.cd_close), onBack)
                Spacer(Modifier.width(10.dp))
                Text(stringResource(title), style = TkType.title, modifier = Modifier.semantics { heading() })
            }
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
            GlassPill(stringResource(R.string.editor_retry), onClick = onRetry)
        }
    }
}
