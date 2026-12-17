package com.dayboxed.app.notifications

import android.content.Context
import com.dayboxed.app.R
import org.json.JSONArray

object ReminderQuoteProvider {
    private const val PREFERENCES = "dayboxed_prefs"
    private const val QUOTE_INDEX_KEY = "reminder_quote_index"

    fun next(context: Context): String {
        val quotes = context.resources.openRawResource(R.raw.reminder_quotes)
            .bufferedReader()
            .use { JSONArray(it.readText()) }
        check(quotes.length() > 0) { "Reminder quote resource must contain at least one quote." }

        val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        val index = preferences.getInt(QUOTE_INDEX_KEY, 0).mod(quotes.length())
        val quote = quotes.getString(index).trim()
        check(quote.isNotEmpty()) { "Reminder quote entries must not be blank." }
        preferences.edit().putInt(QUOTE_INDEX_KEY, (index + 1) % quotes.length()).apply()
        return quote
    }
}
