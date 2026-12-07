package com.tokipin.app

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.tokipin.app.ui.AppViewModel
import com.tokipin.app.ui.BrowseScreen
import com.tokipin.app.ui.EditorScreen
import com.tokipin.app.ui.Haptics
import com.tokipin.app.ui.LoadFailedScreen
import com.tokipin.app.ui.LoadingSkeleton
import com.tokipin.app.ui.LocalHaptics
import com.tokipin.app.ui.PolicyScreen
import com.tokipin.app.ui.Screen
import com.tokipin.app.ui.SampleExitSheet
import com.tokipin.app.ui.SearchScreen
import com.tokipin.app.ui.UsageSharingSheet
import com.tokipin.app.ui.SettingsSheet
import com.tokipin.app.ui.TkBackground
import com.tokipin.app.ui.TokipinTheme
import android.provider.Settings as SystemSettings

class MainActivity : ComponentActivity() {
    internal val vm: AppViewModel by viewModels()

    private val keyHaptics by lazy { Haptics(window.decorView) { (vm.sample ?: vm).hapticsEnabled } }

    /** Hardware-keyboard shortcuts (UX v0.4 §6.3), before views and text fields see the key. */
    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean =
        com.tokipin.app.ui.Shortcuts.handle(vm.sample ?: vm, keyHaptics, event) || super.dispatchKeyEvent(event)

    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(AppLocale.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        // Keep the system splash only while a quick read is still running; a slow read shows the skeleton.
        splash.setKeepOnScreenCondition { vm.screen == Screen.Loading && !vm.showSkeleton }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        val reduceMotion = runCatching {
            SystemSettings.Global.getFloat(contentResolver, SystemSettings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)

        // Debug and benchmark builds only: `--es tokipin.seed large` starts from with the
        // ten-year sample, so performance checks start from the same data. Release omits this debug seed override.
        if (savedInstanceState == null && com.tokipin.app.data.SampleData.AVAILABLE &&
            intent?.getStringExtra("tokipin.seed") == "large"
        ) vm.seedRequest = "large"

        // The chosen colour theme (device-only setting), read before the first frame.
        com.tokipin.app.ui.TkTheme.load(this)
        setContent {
            val personal = this@MainActivity.vm
            val vm = personal.sample ?: personal
            TokipinTheme(reduceMotion) {
              // Test tags double as resource ids so UI Automator (benchmarks) can find the same nodes.
              androidx.compose.foundation.layout.Box(
                  androidx.compose.ui.Modifier.semantics { testTagsAsResourceId = true },
              ) {
                val view = LocalView.current
                val haptics = remember(view, vm) { Haptics(view) { vm.hapticsEnabled } }
                val context = androidx.compose.ui.platform.LocalContext.current
                // Re-read the 12/24-hour setting whenever the app comes back to the foreground.
                var resumes by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
                androidx.lifecycle.compose.LifecycleResumeEffect(vm) { resumes++; vm.refreshToday(); onPauseOrDispose { } }
                // While the app stays in front (also beside Settings in split screen): midnight, a
                // new time zone or a changed clock moves "today"; a changed clock or 12/24-hour
                // setting is read again. The minute tick covers devices that skip the date broadcast.
                androidx.compose.runtime.DisposableEffect(vm) {
                    val receiver = object : android.content.BroadcastReceiver() {
                        override fun onReceive(context: android.content.Context?, intent: android.content.Intent?) {
                            if (intent?.action == android.content.Intent.ACTION_TIME_CHANGED) resumes++
                            vm.refreshTodayIfChanged()
                        }
                    }
                    val filter = android.content.IntentFilter().apply {
                        addAction(android.content.Intent.ACTION_DATE_CHANGED)
                        addAction(android.content.Intent.ACTION_TIMEZONE_CHANGED)
                        addAction(android.content.Intent.ACTION_TIME_CHANGED)
                        addAction(android.content.Intent.ACTION_TIME_TICK)
                    }
                    androidx.core.content.ContextCompat.registerReceiver(
                        context, receiver, filter, androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
                    )
                    onDispose { runCatching { context.unregisterReceiver(receiver) } }
                }
                // The same instance is kept while the setting reads the same: a new one would redraw every
                // screen, measure the day cards again and rebuild the search index on each return to the app.
                val readTime = androidx.compose.runtime.remember(resumes) { com.tokipin.app.ui.TimeDisplay.from(context) }
                val keptTime = androidx.compose.runtime.remember { arrayOf(readTime) }
                if (keptTime[0] != readTime) keptTime[0] = readTime
                val timeDisplay = keptTime[0]
                val retainedSettings = if (personal.settingsOpen) androidx.compose.runtime.saveable.rememberSaveableStateHolder() else null
                val fold = com.tokipin.app.ui.rememberFold()
                CompositionLocalProvider(
                    com.tokipin.app.ui.LocalWindowFold provides fold,
                    com.tokipin.app.ui.LocalCloseDeveloperReplay provides if (personal.replayingOnboarding) personal::closeDeveloperReplay else null,
                    LocalHaptics provides haptics,
                    com.tokipin.app.ui.LocalReduceMotion provides reduceMotion,
                    com.tokipin.app.ui.LocalTimeDisplay provides timeDisplay,
                    com.tokipin.app.ui.LocalHighContrast provides com.tokipin.app.ui.rememberHighContrast(resumes),
                ) {
                    var showUsageHint by remember(vm, vm.screen, vm.settingsOpen) { mutableStateOf(false) }
                    val accessibility = LocalAccessibilityManager.current
                    LaunchedEffect(showUsageHint) {
                        if (showUsageHint) {
                            val timeout = accessibility?.calculateRecommendedTimeoutMillis(5_000L, containsText = true) ?: 5_000L
                            kotlinx.coroutines.delay(timeout)
                            showUsageHint = false
                        }
                    }
                    LaunchedEffect(vm.transientMessage) {
                        vm.transientMessage?.let {
                            Toast.makeText(this@MainActivity, it, Toast.LENGTH_SHORT).show()
                            vm.transientMessage = null
                        }
                    }
                    val policy = vm.policy
                    if (policy != null) {
                        com.tokipin.app.ui.FullTextScale { PolicyScreen(policy) { vm.openPolicy(null) } }
                        return@CompositionLocalProvider
                    }
                    // Editor ↔ home: a short fade (Figma 04 · 180–240ms 시작값), instant when motion is reduced.
                    val duration = if (reduceMotion) com.tokipin.app.rules.UxSpec.REDUCED_MOTION_FADE_MS else com.tokipin.app.rules.UxSpec.COMMIT_MS
                    androidx.compose.runtime.key(vm) {
                        // The editor and search move between one column and the panes as the same
                        // composition, so text, cursor, focus and keyboard stay through a fold (v0.4 §5).
                        val hint = androidx.compose.runtime.rememberUpdatedState(showUsageHint)
                        val editor = remember(vm) { androidx.compose.runtime.movableContentOf { EditorScreen(vm, hint.value) } }
                        val search = remember(vm) { androidx.compose.runtime.movableContentOf { SearchScreen(vm) } }
                        val story = remember(vm) { androidx.compose.runtime.movableContentOf { com.tokipin.app.ui.StoryScreen(vm) } }
                        com.tokipin.app.ui.PaneHost(
                            vm,
                            single = {
                                AnimatedContent(
                                    targetState = vm.screen,
                                    transitionSpec = { fadeIn(tween(duration)) togetherWith fadeOut(tween(duration)) },
                                    label = "screen",
                                ) { screen ->
                                    when (screen) {
                                        Screen.Loading -> if (vm.showSkeleton) LoadingSkeleton() else TkBackground {}
                                        Screen.LoadFailed -> com.tokipin.app.ui.FullTextScale { LoadFailedScreen(onRetry = vm::load) }
                                        Screen.Sample -> TkBackground {}
                                        Screen.Editor -> editor()
                                        Screen.Browse -> BrowseScreen(vm, showUsageHint)
                                        Screen.Search -> search()
                                        Screen.Story -> story()
                                    }
                                }
                            },
                            pane = { role ->
                                when (role) {
                                    com.tokipin.app.ui.PaneRole.CALENDAR ->
                                        // The search list takes the calendar pane while searching and while
                                        // a result opened from it is highlighted in the day pane.
                                        if (vm.screen == Screen.Search || vm.openedFromSearch) search() else BrowseScreen(vm, showUsageHint)
                                    // The usage hint shows once, in the calendar pane.
                                    else -> when (vm.screen) {
                                        Screen.Editor -> editor()
                                        Screen.Story -> story()
                                        else -> BrowseScreen(vm, false)
                                    }
                                }
                            },
                        )
                    }
                    if (vm.usagePromptOpen && vm.screen != Screen.Loading && vm.screen != Screen.LoadFailed) {
                        com.tokipin.app.ui.FullTextScale {
                            UsageSharingSheet(vm::usagePromptPresented, vm::chooseUsageSharing) {
                                vm.chooseUsageSharing(false)
                                showUsageHint = true
                            }
                        }
                    } else if (vm.settingsOpen) {
                        if (vm === personal && retainedSettings != null) {
                            retainedSettings.SaveableStateProvider("personalSettings") { com.tokipin.app.ui.FullTextScale { SettingsSheet(vm) } }
                        } else com.tokipin.app.ui.FullTextScale { SettingsSheet(vm) }
                    } else SampleExitSheet(vm, personal::startPersonalJournal)
                }
              }
            }
        }
    }
}
