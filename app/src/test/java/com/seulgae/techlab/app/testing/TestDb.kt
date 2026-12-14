package com.seulgae.techlab.app.testing

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.seulgae.techlab.app.data.AppDatabase
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

/** 테스트에서 시각을 바꿀 수 있는 시계. */
class MutableClock(var now: Instant = Instant.parse("2026-12-15T01:00:00Z")) : Clock() {
    override fun getZone(): ZoneId = ZoneOffset.UTC
    override fun withZone(zone: ZoneId?): Clock = this
    override fun instant(): Instant = now
}

/** 메모리 Room DB(Robolectric 테스트 안에서만). */
fun memoryDb(): AppDatabase = Room.inMemoryDatabaseBuilder(
    ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java,
).allowMainThreadQueries().build()
