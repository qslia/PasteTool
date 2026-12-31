package com.example.codereader

import android.content.Context

/**
 * Maps the phone's selected app theme to CSS custom properties so the Web Admin
 * page and login page match the same palette.
 */
object WebAdminTheme {

    private val palettes: Map<String, Map<String, String>> = mapOf(
        ThemeManager.THEME_LIGHT to mapOf(
            "--primary" to "#6200ee",
            "--primary-dark" to "#3700b3",
            "--on-primary" to "#ffffff",
            "--danger" to "#d32f2f",
            "--success" to "#2e7d32",
            "--border" to "#e0e0e0",
            "--input-border" to "#e0e0e0",
            "--bg" to "#f5f5f7",
            "--card" to "#ffffff",
            "--text" to "#222222",
            "--muted" to "#666666",
            "--chat-bg" to "#f7f7fb",
            "--bubble-phone" to "#6200ee",
            "--on-bubble-phone" to "#ffffff",
            "--bubble-computer" to "#ededf5",
            "--on-bubble-computer" to "#222222",
            "--input-bg" to "#ffffff",
            "--button-bg" to "#ffffff",
            "--button-hover" to "#f5f5f5",
            "--focus-ring" to "rgba(98, 0, 238, 0.25)",
        ),
        ThemeManager.THEME_DARK to mapOf(
            "--primary" to "#bb86fc",
            "--primary-dark" to "#9a6ee0",
            "--on-primary" to "#000000",
            "--danger" to "#ff6b6b",
            "--success" to "#7bd88f",
            "--border" to "#2e2e36",
            "--input-border" to "#5c5c66",
            "--bg" to "#121212",
            "--card" to "#1e1e1e",
            "--text" to "#e6e1e5",
            "--muted" to "#b0aeb3",
            "--chat-bg" to "#26262c",
            "--bubble-phone" to "#4e3f7a",
            "--on-bubble-phone" to "#f3eeff",
            "--bubble-computer" to "#26262c",
            "--on-bubble-computer" to "#e6e1e5",
            "--input-bg" to "#26262c",
            "--button-bg" to "#1e1e1e",
            "--button-hover" to "#2a2a30",
            "--focus-ring" to "rgba(187, 134, 252, 0.35)",
        ),
        ThemeManager.THEME_MORI_SOFT to mapOf(
            "--primary" to "#2f7d4a",
            "--primary-dark" to "#24633a",
            "--on-primary" to "#ffffff",
            "--danger" to "#b3261e",
            "--success" to "#1f6b4a",
            "--border" to "#b5d7bc",
            "--input-border" to "#b5d7bc",
            "--bg" to "#e2f2e5",
            "--card" to "#fbfefb",
            "--text" to "#12220f",
            "--muted" to "#334d38",
            "--chat-bg" to "#eef6ef",
            "--bubble-phone" to "#2f7d4a",
            "--on-bubble-phone" to "#ffffff",
            "--bubble-computer" to "#eef6ef",
            "--on-bubble-computer" to "#12220f",
            "--input-bg" to "#fbfefb",
            "--button-bg" to "#fbfefb",
            "--button-hover" to "#eef6ef",
            "--focus-ring" to "rgba(47, 125, 74, 0.3)",
        ),
        ThemeManager.THEME_MORI_FOREST to mapOf(
            "--primary" to "#2f7d4a",
            "--primary-dark" to "#24633a",
            "--on-primary" to "#ffffff",
            "--danger" to "#b3261e",
            "--success" to "#143a1f",
            "--border" to "#74a37d",
            "--input-border" to "#74a37d",
            "--bg" to "#a9d2ae",
            "--card" to "#c8e4cc",
            "--text" to "#0e1e10",
            "--muted" to "#2b4632",
            "--chat-bg" to "#b7d9bc",
            "--bubble-phone" to "#143a1f",
            "--on-bubble-phone" to "#ffffff",
            "--bubble-computer" to "#b7d9bc",
            "--on-bubble-computer" to "#0e1e10",
            "--input-bg" to "#c8e4cc",
            "--button-bg" to "#c8e4cc",
            "--button-hover" to "#b7d9bc",
            "--focus-ring" to "rgba(47, 125, 74, 0.35)",
        ),
    )

    fun css(context: Context): String {
        val themeId = ThemeManager.getTheme(context)
        val palette = palettes[themeId] ?: palettes.getValue(ThemeManager.THEME_LIGHT)
        val declarations = palette.entries.joinToString("") { (name, value) ->
            "$name:$value;"
        }
        return ":root{$declarations}"
    }
}
