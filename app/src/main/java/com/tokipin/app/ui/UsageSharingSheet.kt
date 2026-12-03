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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tokipin.app.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun UsageSharingSheet(onPresented: () -> Unit, onChoice: (Boolean) -> Unit, onNotNow: () -> Unit) {
    val sheetShape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
    val (sheetWidth, sheetPlace) = rememberSheetPlacement()
    ModalBottomSheet(
        // Never across a separating fold (v0.4 §6.3).
        sheetMaxWidth = sheetWidth, modifier = sheetPlace,
        onDismissRequest = { onChoice(false) },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Tk.Sheet,
        shape = sheetShape,
        dragHandle = null,
    ) {
        LaunchedEffect(Unit) { onPresented() }
        Column(
            // Figma 561:7878: the question, the body, then two equal glass capsules; 함께하기 in
            // the confirming sage.
            Modifier.fillMaxWidth().testTag("usageInvitation")
                .verticalScroll(rememberScrollState())
                .padding(start = 21.dp, end = 21.dp, top = 24.dp, bottom = 28.dp),
        ) {
            Text(stringResource(R.string.usage_prompt), style = boldTitle(22.sp, 32.sp),
                modifier = Modifier.semantics { heading() })
            Spacer(Modifier.height(18.dp))
            Text(stringResource(R.string.usage_body), style = TkType.label.copy(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.Normal, color = Tk.Primary))
            Spacer(Modifier.height(30.dp))
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                if (maxWidth < 280.dp || LocalDensity.current.fontScale >= 1.3f) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ChoiceButton(stringResource(R.string.usage_later), Modifier.fillMaxWidth().testTag("usageLater"), GlassTokens.cancelText, onNotNow)
                        ChoiceButton(stringResource(R.string.usage_share), Modifier.fillMaxWidth().testTag("usageShare"), GlassTokens.confirmText) { onChoice(true) }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        ChoiceButton(stringResource(R.string.usage_later), Modifier.weight(1f).testTag("usageLater"), GlassTokens.cancelText, onNotNow)
                        ChoiceButton(stringResource(R.string.usage_share), Modifier.weight(1f).testTag("usageShare"), GlassTokens.confirmText) { onChoice(true) }
                    }
                }
            }
        }
    }
}

@Composable
internal fun UsageLaterHint() {
    Text(
        text = stringResource(R.string.usage_later_hint),
        style = TkType.label,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            .background(Tk.Surface, RoundedCornerShape(12.dp))
            .semantics { liveRegion = LiveRegionMode.Polite }
            .padding(horizontal = 14.dp, vertical = 9.dp),
    )
}

@Composable
private fun ChoiceButton(label: String, modifier: Modifier, color: Color, action: () -> Unit) {
    GlassCapsule(label, action, modifier, color = color, horizontalPadding = 8.dp)
}
