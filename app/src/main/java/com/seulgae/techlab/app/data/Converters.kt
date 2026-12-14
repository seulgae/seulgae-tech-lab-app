package com.seulgae.techlab.app.data

import androidx.room.TypeConverter
import kotlinx.serialization.json.Json
import java.time.Instant

/**
 * Room 이 저장할 수 있는 값으로 바꾸는 변환기. 시각은 epoch millis, 문자열 목록은 JSON 배열이다.
 *
 * @author 길태형
 * @version 1.0, 로컬 글
 */
class Converters {
    @TypeConverter
    fun instantToMillis(value: Instant?): Long? = value?.toEpochMilli()

    @TypeConverter
    fun millisToInstant(value: Long?): Instant? = value?.let(Instant::ofEpochMilli)

    @TypeConverter
    fun listToJson(value: List<String>): String = Json.encodeToString(value)

    @TypeConverter
    fun jsonToList(value: String): List<String> = Json.decodeFromString(value)
}
