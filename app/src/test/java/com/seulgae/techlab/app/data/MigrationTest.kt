package com.seulgae.techlab.app.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.seulgae.techlab.app.note.NoteDiff
import com.seulgae.techlab.app.note.NoteGroup
import com.seulgae.techlab.app.note.NoteTool
import com.seulgae.techlab.app.note.data.NoteRepository
import com.seulgae.techlab.app.study.QuestionDraft
import com.seulgae.techlab.app.study.data.StudyRepository
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode
import java.io.File
import java.time.Clock

/**
 * 1단계(v1) DB 를 깔아 둔 폰이 v2 로 열어도 글이 남고 필기 표가 생기는지.
 * v1 표는 내보낸 스키마(app/schemas/.../1.json)의 SQL 그대로 만든다.
 *
 * @author 길태형
 * @version 1.0, 손글씨 필기
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@SQLiteMode(SQLiteMode.Mode.LEGACY)
class MigrationTest {

    @Test
    fun version1DatabaseOpensWithPostsKept() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "migration-test.db"
        context.deleteDatabase(name)
        createVersion1(context.getDatabasePath(name).apply { parentFile?.mkdirs() })

        val db = Room.databaseBuilder(context, AppDatabase::class.java, name).allowMainThreadQueries().build()
        assertEquals("남아 있는 글", db.postDao().getLive("kept")?.post?.title)
        val notes = NoteRepository(db.noteDao(), Clock.systemUTC())
        val group = NoteGroup("n1", 0, "h", 0.0, 0.0, 300.0, NoteTool.PEN, "#1f2328", 2.5, emptyList(), false)
        notes.save("p1", NoteDiff(listOf(group), emptyList(), emptyList()))
        assertEquals(listOf(group), notes.load("p1"))
        val study = StudyRepository(db, Clock.systemUTC())
        study.createAll("p1", listOf(QuestionDraft(type = "short", difficulty = "basic", question = "q", acceptedAnswers = listOf("a"), explanation = "e")))
        assertEquals(listOf("q"), study.listForPost("p1").map { it.draft.question })
        db.close()
        context.deleteDatabase(name)
        Unit
    }

    private fun createVersion1(file: File) {
        val schema = Json.parseToJsonElement(File("schemas/com.seulgae.techlab.app.data.AppDatabase/1.json").readText())
            .jsonObject.getValue("database").jsonObject
        val sqlite = SQLiteDatabase.openOrCreateDatabase(file, null)
        for (entity in schema.getValue("entities").jsonArray) {
            val e = entity.jsonObject
            val table = e.getValue("tableName").jsonPrimitive.content
            sqlite.execSQL(e.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", table))
            e["indices"]?.jsonArray?.forEach {
                sqlite.execSQL(it.jsonObject.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", table))
            }
        }
        schema.getValue("setupQueries").jsonArray.forEach { sqlite.execSQL(it.jsonPrimitive.content) }
        sqlite.execSQL(
            "INSERT INTO post (uid, slug, title, summary, bodyMd, categoryUid, tags, status, createdAt, updatedAt, " +
                "contentChangedAt, doneAt, deletedAt, serverVersion, dirty) VALUES ('p1', 'kept', '남아 있는 글', '', '본문', NULL, '[]', " +
                "'draft', 0, 0, 0, NULL, NULL, NULL, 1)",
        )
        sqlite.version = 1
        sqlite.close()
    }
}
