package com.trew.dotlook

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import com.trew.dotlook.design.Dot
import com.trew.dotlook.design.DotTheme
import com.trew.dotlook.revert.Backup
import com.trew.dotlook.revert.RevertEngine
import com.trew.dotlook.revert.Targets
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/** The objects the settings screens need, passed down as one value. */
class Deps(val engine: RevertEngine, val targets: Targets, val backup: Backup)

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var engine: RevertEngine
    @Inject lateinit var targets: Targets
    @Inject lateinit var backup: Backup

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val deps = Deps(engine, targets, backup)
        val first = intent.getStringExtra("route")
        setContent { DotTheme { Navigator(first) { route, nav -> Screen(route, nav, deps) } } }
    }
}

class Nav(val go: (String) -> Unit, val back: () -> Unit)

/** A back stack of route strings such as "category/HOME". Saved as one string, so it survives rotation. */
@Composable
private fun Navigator(first: String?, screen: @Composable (String, Nav) -> Unit) {
    var stack by rememberSaveable { mutableStateOf(listOfNotNull("home", first).joinToString("\n")) }
    val routes = stack.split('\n')
    val nav = Nav(go = { stack += "\n$it" }, back = { stack = routes.dropLast(1).ifEmpty { listOf("home") }.joinToString("\n") })
    BackHandler(routes.size > 1) { nav.back() }
    val holder = rememberSaveableStateHolder() // keeps the scroll position of screens further down
    val look = Dot.look
    AnimatedContent(
        routes.size to routes.last(),
        transitionSpec = {
            val forward = targetState.first >= initialState.first
            (slideInHorizontally(look.move()) { if (forward) it / 6 else -it / 6 } + fadeIn(look.move(140))) togetherWith fadeOut(look.move(90))
        },
        label = "screen",
    ) { (depth, route) -> holder.SaveableStateProvider("$depth/$route") { screen(route, nav) } }
}
