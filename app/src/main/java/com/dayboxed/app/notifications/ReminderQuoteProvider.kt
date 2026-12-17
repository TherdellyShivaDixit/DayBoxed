package com.dayboxed.app.notifications

import android.content.Context
import com.dayboxed.app.R
import org.json.JSONArray
import java.time.LocalDate

object ReminderQuoteProvider {
    fun forDate(context: Context, date: LocalDate): String {
        val quotes = context.resources.openRawResource(R.raw.reminder_quotes)
            .bufferedReader()
            .use { JSONArray(it.readText()) }
        check(quotes.length() > 0) { "Reminder quote resource must contain at least one quote." }

        val index = Math.floorMod(date.toEpochDay(), quotes.length().toLong()).toInt()
        val quote = quotes.getString(index).trim()
        check(quote.isNotEmpty()) { "Reminder quote entries must not be blank." }
        return quote
    }
}
