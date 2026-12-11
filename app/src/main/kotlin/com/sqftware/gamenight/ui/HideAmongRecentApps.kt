package com.sqftware.gamenight.ui

import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect

/** Has no picture of the app among the recent ones for as long as this is shown, where that might give away what its player types. */
@Composable
fun HideAmongRecentApps() {
    val activity = LocalActivity.current

    DisposableEffect(activity) {
        activity?.setRecentsScreenshotEnabled(false)
        onDispose { activity?.setRecentsScreenshotEnabled(true) }
    }
}
