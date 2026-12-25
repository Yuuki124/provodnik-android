package com.provodnik.app.ui.components

import androidx.compose.runtime.staticCompositionLocalOf
import com.provodnik.app.AppContainer

val LocalContainer = staticCompositionLocalOf<AppContainer> {
    error("AppContainer не предоставлен")
}

val LocalOpenTransfers = staticCompositionLocalOf<() -> Unit> { {} }
