package com.example.codereader

import android.app.Activity
import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.updatePadding

/**
 * Draws content edge-to-edge and pads the custom header and root layout for the system
 * bars, display cutout and (optionally) the keyboard, so nothing is hidden behind them
 * with targetSdk 35+.
 */
fun Activity.applyEdgeToEdgeInsets(
    root: View,
    header: View,
    handleIme: Boolean = false,
) {
    WindowCompat.setDecorFitsSystemWindows(window, false)

    val controller = WindowInsetsControllerCompat(window, window.decorView)
    controller.isAppearanceLightStatusBars = false
    controller.isAppearanceLightNavigationBars = !ThemeManager.isDarkTheme(this)

    val baseLeft = root.paddingLeft
    val baseRight = root.paddingRight
    val baseBottom = root.paddingBottom
    val baseHeaderTop = header.paddingTop

    ViewCompat.setOnApplyWindowInsetsListener(root) { view, windowInsets ->
        val bars = windowInsets.getInsets(
            WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
        )
        val bottomInset = if (handleIme) {
            maxOf(bars.bottom, windowInsets.getInsets(WindowInsetsCompat.Type.ime()).bottom)
        } else {
            bars.bottom
        }

        view.updatePadding(
            left = baseLeft + bars.left,
            right = baseRight + bars.right,
            bottom = baseBottom + bottomInset,
        )
        header.updatePadding(top = baseHeaderTop + bars.top)
        windowInsets
    }
    ViewCompat.requestApplyInsets(root)
}
