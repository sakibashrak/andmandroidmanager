package com.example.admandroidmanager.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Purple80 = Color(0xFFD0BCFF)
val PurpleGrey80 = Color(0xFFCCC2DC)
val Pink80 = Color(0xFFEFB8C8)

val Purple40 = Color(0xFF6650a4)
val PurpleGrey40 = Color(0xFF625b71)
val Pink40 = Color(0xFF7D5260)
/** Badge colours of the web dashboard (mdm_frontend/src/style.css), for dark and light themes. */
enum class Tone(private val dark: Color, private val light: Color) {
    Ok(Color(0xFF3EC776), Color(0xFF1F9D55)),
    Warn(Color(0xFFE0A537), Color(0xFFB7791F)),
    Err(Color(0xFFE0525A), Color(0xFFC93A42)),
    Info(Color(0xFF5B8DEF), Color(0xFF3A6FD8)),
    Neutral(Color(0xFF8B92A5), Color(0xFF646B7D)),
    ;

    val color: Color
        @Composable get() = if (isSystemInDarkTheme()) dark else light
}
