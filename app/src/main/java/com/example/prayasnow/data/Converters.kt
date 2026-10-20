package com.example.prayasnow.data

import androidx.room.TypeConverter
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.util.*

class Converters {
    
    @TypeConverter
    fun fromTimestamp(value: Long?): Date? {
        return value?.let { Date(it) }
    }

    @TypeConverter
    fun dateToTimestamp(date: Date?): Long? {
        return date?.time
    }

    @TypeConverter
    fun fromStringMap(value: String): Map<Int, String> {
        val mapType = object : TypeToken<Map<Int, String>>() {}.type
        return Gson().fromJson(value, mapType) ?: emptyMap()
    }

    @TypeConverter
    fun fromMapToString(map: Map<Int, String>): String {
        return Gson().toJson(map)
    }

    @TypeConverter
    fun fromStringList(value: String): List<String> {
        val listType = object : TypeToken<List<String>>() {}.type
        return Gson().fromJson(value, listType) ?: emptyList()
    }

    @TypeConverter
    fun fromListToString(list: List<String>): String {
        return Gson().toJson(list)
    }

    @TypeConverter
    fun fromStringStringMap(value: String): Map<String, String> {
        val mapType = object : TypeToken<Map<String, String>>() {}.type
        return Gson().fromJson(value, mapType) ?: emptyMap()
    }

    @TypeConverter
    fun fromStringStringMapToString(map: Map<String, String>): String {
        return Gson().toJson(map)
    }

    @TypeConverter
    fun fromQuestionAnswerMap(value: String): Map<String, QuestionAnswer> {
        val mapType = object : TypeToken<Map<String, QuestionAnswer>>() {}.type
        return Gson().fromJson(value, mapType) ?: emptyMap()
    }

    @TypeConverter
    fun fromQuestionAnswerMapToString(map: Map<String, QuestionAnswer>): String {
        return Gson().toJson(map)
    }
}
