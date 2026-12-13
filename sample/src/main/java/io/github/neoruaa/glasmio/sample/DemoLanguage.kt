package io.github.neoruaa.glasmio.sample

import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.content.res.Resources
import android.os.LocaleList
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidedValue
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext

/**
 * Display language of the Demo. [System] follows the app locale, which includes the
 * per-app language that Android 13 and later can set in system settings.
 */
internal enum class DemoLanguage(val storageValue: String) {
    System("system"),
    English("en"),
    Chinese("zh-CN");

    fun usesChinese(configuration: Configuration): Boolean = when (this) {
        System -> configuration.locales[0]?.language == "zh"
        English -> false
        Chinese -> true
    }

    companion object {
        fun fromStorage(value: String?): DemoLanguage = entries.firstOrNull { it.storageValue == value } ?: System
    }
}

/**
 * Applies an explicit language choice to Android resource lookups inside the Demo, so text that
 * components read from resources, such as the system Cancel and OK labels in preference dialogs,
 * matches the language chosen in Settings. [DemoLanguage.System] keeps the app's own resources.
 * The wrapper keeps the Activity as its base context, so code that looks up the Activity still works.
 */
@Composable
internal fun demoLocaleLocals(language: DemoLanguage): Array<ProvidedValue<*>> {
    val baseContext = LocalContext.current
    val baseConfiguration = LocalConfiguration.current
    val tag = if (language == DemoLanguage.System) null else language.storageValue
    val configuration = remember(baseConfiguration, tag) {
        if (tag == null) baseConfiguration
        else Configuration(baseConfiguration).apply { setLocales(LocaleList.forLanguageTags(tag)) }
    }
    val context = remember(baseContext, configuration) {
        if (configuration === baseConfiguration) baseContext else DemoLocaleContext(baseContext, configuration)
    }
    return arrayOf(LocalContext provides context, LocalConfiguration provides configuration)
}

private class DemoLocaleContext(base: Context, configuration: Configuration) : ContextWrapper(base) {
    private val localizedResources = base.createConfigurationContext(configuration).resources
    override fun getResources(): Resources = localizedResources
}

/** True while the Demo shows Simplified Chinese. */
internal val LocalDemoChinese = compositionLocalOf { false }

/** The language row in Settings reads and changes the persisted choice through this. */
internal class DemoLanguageSetting(val selected: DemoLanguage, val onSelected: (DemoLanguage) -> Unit)

internal val LocalDemoLanguageSetting = compositionLocalOf { DemoLanguageSetting(DemoLanguage.System) {} }

/**
 * English text stays the key for routes, state and tests; translation happens only where
 * text is displayed. Text without a translation is shown unchanged.
 */
internal fun String.tr(chinese: Boolean): String = if (chinese) DemoChineseStrings[this] ?: this else this

@Composable
@ReadOnlyComposable
internal fun tr(text: String): String = text.tr(LocalDemoChinese.current)

/** Language names are shown in their own language, as in system settings. */
@Composable
@ReadOnlyComposable
internal fun DemoLanguage.displayName(): String = when (this) {
    DemoLanguage.System -> tr("System")
    DemoLanguage.English -> "English"
    DemoLanguage.Chinese -> "简体中文"
}

/** "Item 3" / "项目 3" for numbered example rows. */
@Composable
@ReadOnlyComposable
internal fun itemLabel(number: Int): String = if (LocalDemoChinese.current) "项目 $number" else "Item $number"
