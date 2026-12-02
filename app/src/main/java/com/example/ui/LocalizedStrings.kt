package com.example.ui

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import java.util.Locale

@Immutable
class LocalizedStrings(private val resources: Resources) {
    fun get(@StringRes id: Int): String = resources.getString(id)
    fun get(@StringRes id: Int, vararg args: Any): String = resources.getString(id, *args)
}

val LocalStrings = staticCompositionLocalOf<LocalizedStrings> {
    error("LocalStrings not provided")
}

@Composable
fun rememberLocalizedStrings(context: Context, languageCode: String): LocalizedStrings {
    return remember(context, languageCode) {
        val locale = if (languageCode == "bn") Locale("bn", "BD") else Locale.ENGLISH
        val config = Configuration(context.resources.configuration).apply {
            setLocale(locale)
        }
        val localizedContext = context.createConfigurationContext(config)
        LocalizedStrings(localizedContext.resources)
    }
}
