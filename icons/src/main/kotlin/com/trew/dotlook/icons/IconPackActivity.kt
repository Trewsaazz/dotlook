package com.trew.dotlook.icons

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.trew.dotlook.design.DotTheme

/** Opened by other launchers when they look for icon packs. */
class IconPackActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { DotTheme { IconScreen(::finish) } }
    }
}
