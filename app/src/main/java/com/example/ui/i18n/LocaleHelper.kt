package com.example.ui.i18n

import android.content.Context
import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import java.util.Locale

val LocalLocalizedContext = staticCompositionLocalOf<Context> {
    error("LocalLocalizedContext not provided")
}

@Composable
fun ProvideAppLocale(
    languageCode: String,
    content: @Composable () -> Unit
) {
    val baseContext = LocalContext.current
    val localizedContext = remember(baseContext, languageCode) {
        val locale = Locale.forLanguageTag(languageCode)
        val config = Configuration(baseContext.resources.configuration)
        config.setLocale(locale)
        baseContext.createConfigurationContext(config)
    }
    CompositionLocalProvider(LocalLocalizedContext provides localizedContext) {
        content()
    }
}

@Composable
fun lString(@StringRes resId: Int, vararg formatArgs: Any): String {
    val context = LocalLocalizedContext.current
    return if (formatArgs.isEmpty()) {
        context.getString(resId)
    } else {
        context.getString(resId, *formatArgs)
    }
}
