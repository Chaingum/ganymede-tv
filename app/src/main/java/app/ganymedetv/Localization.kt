package app.ganymedetv

import android.content.Context
import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import java.util.Locale

/**
 * A text to show, as a resource id plus its arguments, so that logic classes
 * (chat menu, chat status) stay free of Android and are translated on display.
 */
data class Txt(@StringRes val id: Int, val args: List<Any> = emptyList()) {
    constructor(@StringRes id: Int, vararg args: Any) : this(id, args.toList())

    fun resolve(context: Context): String = context.getString(id, *args.toTypedArray())

    @Composable
    fun get(): String = stringResource(id, *args.toTypedArray())
}

/** Language chosen in the app's settings; an empty tag follows the TV. */
object AppLanguage {
    /** Tags offered in Settings, besides "automatic". A new language: its values-xx folder, this list and resourceConfigurations. */
    val AVAILABLE = listOf("en", "fr")

    private const val PREFS = "ganymede"
    private const val KEY = "language"

    fun get(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "") ?: ""

    fun set(context: Context, tag: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, tag).apply()
    }

    /** Name of a language in that language (English, Français). */
    fun displayName(tag: String): String =
        Locale.forLanguageTag(tag).let { it.getDisplayLanguage(it).replaceFirstChar { c -> c.titlecase(it) } }

    /** Context whose resources use the chosen language (used in each activity's attachBaseContext). */
    fun wrap(base: Context): Context {
        val tag = get(base)
        if (tag.isBlank()) return base
        val locale = Locale.forLanguageTag(tag)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        return base.createConfigurationContext(config)
    }
}
