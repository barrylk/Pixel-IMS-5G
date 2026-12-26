package dev.bluehouse.enablevolte

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.time.LocalDate
import java.time.Month

/** A season the app dresses up for. */
enum class Festival { CHRISTMAS, NEW_YEAR }

data class Season(val festival: Festival, val newYear: Int) {
    val title: String get() = when (festival) {
        Festival.CHRISTMAS -> "Merry Christmas! 🎄"
        Festival.NEW_YEAR -> "Happy New Year $newYear! 🎉"
    }
    val message: String get() = when (festival) {
        Festival.CHRISTMAS -> "And a very happy New Year $newYear to you and your family. Thank you for being part of Pixel IMS 5G.\n— Nadeeja"
        Festival.NEW_YEAR -> "Wishing you health, happiness and strong signal all year long. Thank you for being part of Pixel IMS 5G.\n— Nadeeja"
    }
}

/** The Christmas and New Year look. It follows the date and can be switched off. */
object Festivity {
    private const val PREFS = "pixel_ims_appearance"
    private const val KEY_ENABLED = "festive_theme"

    /** What the app shows now; null outside the season or when switched off. */
    var current by mutableStateOf<Season?>(null)
        private set

    /** Christmas from 1 December, New Year from the evening before it until 7 January. */
    fun seasonOn(date: LocalDate): Season? = when {
        date.month == Month.DECEMBER && date.dayOfMonth == 31 -> Season(Festival.NEW_YEAR, date.year + 1)
        date.month == Month.DECEMBER -> Season(Festival.CHRISTMAS, date.year + 1)
        date.month == Month.JANUARY && date.dayOfMonth <= 7 -> Season(Festival.NEW_YEAR, date.year)
        else -> null
    }

    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ENABLED, enabled).apply()
        current = if (enabled) seasonOn(LocalDate.now()) else null
    }

    /** Called whenever the app comes to the front, so the date can change while it is open in the background. */
    fun refresh(context: Context) {
        current = if (isEnabled(context)) seasonOn(LocalDate.now()) else null
    }
}
