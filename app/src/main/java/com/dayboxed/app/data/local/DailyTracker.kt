package com.dayboxed.app.data.local

import androidx.room.TypeConverter
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

data class DailyTracker(
    val id: String,
    val name: String
)

object DailyTrackerConverters {
    private val gson = Gson()
    private val trackersType = object : TypeToken<List<DailyTracker>>() {}.type
    private val valuesType = object : TypeToken<Map<String, Boolean>>() {}.type

    @TypeConverter
    fun trackersToJson(value: List<DailyTracker>): String = gson.toJson(value, trackersType)

    @TypeConverter
    fun jsonToTrackers(value: String): List<DailyTracker> =
        gson.fromJson<List<DailyTracker>>(value, trackersType).orEmpty()

    @TypeConverter
    fun trackerValuesToJson(value: Map<String, Boolean>): String = gson.toJson(value, valuesType)

    @TypeConverter
    fun jsonToTrackerValues(value: String): Map<String, Boolean> =
        gson.fromJson<Map<String, Boolean>>(value, valuesType).orEmpty()
}
