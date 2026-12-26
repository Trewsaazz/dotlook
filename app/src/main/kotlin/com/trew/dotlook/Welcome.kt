package com.trew.dotlook

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.activity.compose.BackHandler
import com.trew.dotlook.core.Permission
import com.trew.dotlook.core.pref
import com.trew.dotlook.core.rememberSettings
import com.trew.dotlook.design.*
import com.trew.dotlook.core.R as Core

val ONBOARDED = pref("onboarded", false)
private const val PAGES = 4

/** First start: what this is, what One UI needs, how to get out again, and then the choice. Nothing changes here. */
@Composable
fun WelcomeScreen(nav: Nav) {
    val store = rememberSettings(); val look = Dot.look
    var page by rememberSaveable { mutableIntStateOf(0) }
    fun leave(route: String?) { store.put(ONBOARDED, true); nav.home(); route?.let(nav.go) }
    BackHandler(page > 0) { page-- }
    DotScreen(stringResource(listOf(Core.string.wel_1, Core.string.wel_2, Core.string.wel_3, Core.string.wel_4)[page]), footer = {
        Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { repeat(PAGES) { Box(Modifier.size(8.dp).clip(CircleShape).background(if (it == page) look.accent else look.line)) } }
            if (page < PAGES - 1) TwoButtons(
                { m -> DotButton(stringResource(Core.string.wel_skip), m, primary = false) { leave(null) } },
                { m -> DotButton(stringResource(Core.string.next), m) { page++ } },
            )
        }
    }) {
        when (page) {
            0 -> {
                item { DotText(stringResource(Core.string.wel_1_text)) }
                item { BeforeAfter() }
            }
            1 -> samsungSteps()
            2 -> {
                item { DotText(stringResource(Core.string.wel_3_text)) }
                item { DotRow(stringResource(Core.string.exit_keys), summary = stringResource(Core.string.exit_keys_sum), glyph = "volume") }
                item { DotRow(stringResource(Core.string.exit_note), summary = stringResource(Core.string.exit_note_sum), glyph = "bell") }
                item { DotRow(stringResource(Core.string.revert), summary = stringResource(Core.string.exit_revert_sum), glyph = "undo") }
                item { DotRow(stringResource(Core.string.backup), summary = stringResource(Core.string.backup_how), glyph = "terminal") }
            }
            else -> {
                item { DotText(stringResource(Core.string.wel_4_text)) }
                item { NavRow(stringResource(Core.string.transform), stringResource(Core.string.transform_sum), "sparkle") { leave("transform") } }
                item { NavRow(stringResource(Core.string.wel_alone), stringResource(Core.string.wel_alone_sum), "sliders") { leave(null) } }
            }
        }
    }
}

/** The three One UI obstacles for an app that does not come from a store. Also shown in the health check. */
fun androidx.compose.foundation.lazy.LazyListScope.samsungSteps() {
    item { DotText(stringResource(Core.string.sam_intro), color = Dot.look.dim) }
    item { val c = LocalContext.current; NavRow(stringResource(Core.string.sam_restricted), stringResource(Core.string.sam_restricted_sum), "info") { c.openSafely(c.appInfo()) } }
    item { PermissionRow(Permission.BATTERY) }
    item { DotText(stringResource(Core.string.sam_sleep), style = Type.small, color = Dot.look.dim) }
    item { val c = LocalContext.current; NavRow(stringResource(Core.string.sam_blocker), stringResource(Core.string.sam_blocker_sum), "shield") { c.openSafely(Intent(Settings.ACTION_SECURITY_SETTINGS)) } }
}
