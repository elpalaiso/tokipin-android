package com.tokipin.app.ui

import android.view.KeyEvent
import com.tokipin.app.rules.Level
import com.tokipin.app.rules.NavEvent

/**
 * UX v0.4 §6.3: hardware keyboard. Ctrl is the shortcut modifier on Android (⌘ on iOS); the same
 * keys do the same things in both apps.
 *
 * | Key | Action |
 * |---|---|
 * | Ctrl+N | 새 기록 (as "+": the day on screen, or today) |
 * | Ctrl+F | 검색 |
 * | Ctrl+T | 오늘 |
 * | Ctrl+1/2/3/4 | 연간·월간·기록한 날·일간 (two panes: 1–3, the calendar pane's views) |
 * | Ctrl+, | 설정 |
 * | Ctrl+Enter | 편집: 저장 (✓) |
 * | Esc | 편집 닫기(초안 보관) → 검색 닫기 → 위 단계로 (never leaves the app) |
 * | ←/→, Shift+←/→ | 일간 (one column) or the day pane: one day, one week |
 *
 * Tab and Shift+Tab move the focus between controls (the system's own handling). Arrow keys are
 * left to text fields while one is in use (editor, search).
 */
object Shortcuts {
    /** Returns true when [event] was a shortcut and has been handled (on key down). */
    fun handle(vm: AppViewModel, haptics: Haptics, event: KeyEvent): Boolean {
        val code = event.keyCode
        val down = event.action == KeyEvent.ACTION_DOWN
        val ctrl = event.isCtrlPressed && !event.isAltPressed && !event.isMetaPressed
        if (vm.policy != null || vm.settingsOpen || vm.usagePromptOpen) {
            // Sheets and the policy screen handle their own keys (Esc closes them as back does).
            return false
        }
        when (vm.screen) {
            Screen.Editor -> return when {
                ctrl && (code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER) -> { if (down) vm.saveDraft(); true }
                code == KeyEvent.KEYCODE_ESCAPE -> { if (down) vm.leaveEditor(); true }
                else -> false
            }
            Screen.Story -> return when {
                ctrl && (code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER) -> { if (down) vm.saveStory(); true }
                code == KeyEvent.KEYCODE_ESCAPE -> { if (down) vm.leaveStory(); true }
                else -> false
            }
            Screen.Search -> return when {
                code == KeyEvent.KEYCODE_ESCAPE -> { if (down) vm.closeSearch(); true }
                else -> false
            }
            Screen.Browse -> Unit
            else -> return false
        }
        if (ctrl) {
            val action: (() -> Unit)? = when (code) {
                KeyEvent.KEYCODE_N -> { { vm.openEditor() } }
                KeyEvent.KEYCODE_F -> { { vm.openSearch() } }
                KeyEvent.KEYCODE_T -> { { vm.goToday(); haptics.report(NavEvent.TODAY) } }
                KeyEvent.KEYCODE_COMMA -> { { vm.openSettings() } }
                KeyEvent.KEYCODE_1 -> level(vm, haptics, Level.YEAR)
                KeyEvent.KEYCODE_2 -> level(vm, haptics, Level.MONTH)
                KeyEvent.KEYCODE_3 -> level(vm, haptics, Level.RECORDS)
                KeyEvent.KEYCODE_4 -> if (vm.twoPane) null else level(vm, haptics, Level.DAILY)
                else -> null
            }
            if (action != null) { if (down) action(); return true }
            return false
        }
        if (event.isAltPressed || event.isMetaPressed) return false
        return when (code) {
            KeyEvent.KEYCODE_ESCAPE -> {
                if (down) haptics.commitIf(vm.goUp(), NavEvent.LEVEL_COMMIT)
                true
            }
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                // The day view: 일간 in one column, the day pane in two.
                if (!vm.twoPane && vm.level != Level.DAILY) return false
                if (down) {
                    val week = event.isShiftPressed
                    val step = (if (week) 7L else 1L) * if (code == KeyEvent.KEYCODE_DPAD_RIGHT) 1 else -1
                    if (vm.selectDay(vm.selectedDate.plusDays(step))) {
                        haptics.report(if (week) NavEvent.WEEK_SWIPE_COMMIT else NavEvent.DAY_SWIPE_COMMIT)
                    }
                }
                true
            }
            else -> false
        }
    }

    private fun level(vm: AppViewModel, haptics: Haptics, next: Level): () -> Unit = {
        haptics.commitIf(vm.changeLevel(next), NavEvent.LEVEL_COMMIT)
    }
}
