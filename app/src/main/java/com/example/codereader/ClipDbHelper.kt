package com.example.codereader

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * Stores clipboard snippets sent from the phone or from the computer webpage.
 * Newest clips have the highest id and are returned first.
 */
class ClipDbHelper(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_CLIPS (
                $COLUMN_ID INTEGER PRIMARY KEY,
                $COLUMN_CONTENT TEXT NOT NULL,
                $COLUMN_SOURCE TEXT NOT NULL,
                $COLUMN_CREATED_AT INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX idx_clips_created_at ON $TABLE_CLIPS ($COLUMN_CREATED_AT)"
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    /**
     * Returns up to [limit] newest clips, newest first.
     */
    fun getAllClips(limit: Int = MAX_CLIPS_RETURNED): List<Clip> =
        readableDatabase.rawQuery(
            """
            SELECT $COLUMN_ID, $COLUMN_CONTENT, $COLUMN_SOURCE, $COLUMN_CREATED_AT
            FROM $TABLE_CLIPS
            ORDER BY $COLUMN_ID DESC
            LIMIT ?
            """.trimIndent(),
            arrayOf(limit.toString()),
        ).use { cursor -> readClips(cursor) }

    private fun readClips(cursor: Cursor): List<Clip> {
        val result = mutableListOf<Clip>()
        val idIndex = cursor.getColumnIndexOrThrow(COLUMN_ID)
        val contentIndex = cursor.getColumnIndexOrThrow(COLUMN_CONTENT)
        val sourceIndex = cursor.getColumnIndexOrThrow(COLUMN_SOURCE)
        val createdAtIndex = cursor.getColumnIndexOrThrow(COLUMN_CREATED_AT)
        while (cursor.moveToNext()) {
            result += Clip(
                id = cursor.getLong(idIndex),
                content = cursor.getString(contentIndex),
                source = cursor.getString(sourceIndex),
                createdAt = cursor.getLong(createdAtIndex),
            )
        }
        return result
    }

    /**
     * Inserts a clip with the next continuous id and returns the stored row.
     */
    fun insertClip(
        content: String,
        source: String,
        createdAt: Long = System.currentTimeMillis(),
    ): Clip {
        val db = writableDatabase
        var newId = 0L
        db.beginTransaction()
        try {
            newId = getNextId(db)
            db.insertOrThrow(
                TABLE_CLIPS,
                null,
                ContentValues().apply {
                    put(COLUMN_ID, newId)
                    put(COLUMN_CONTENT, content)
                    put(COLUMN_SOURCE, source)
                    put(COLUMN_CREATED_AT, createdAt)
                },
            )
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return Clip(id = newId, content = content, source = source, createdAt = createdAt)
    }

    fun deleteClip(id: Long): Boolean =
        writableDatabase.delete(TABLE_CLIPS, "$COLUMN_ID = ?", arrayOf(id.toString())) > 0

    fun deleteClipsBySource(source: String): Int =
        writableDatabase.delete(TABLE_CLIPS, "$COLUMN_SOURCE = ?", arrayOf(source))

    fun deleteAllClips(): Int =
        writableDatabase.delete(TABLE_CLIPS, null, null)

    private fun getNextId(db: SQLiteDatabase): Long {
        db.rawQuery(
            "SELECT COALESCE(MAX($COLUMN_ID), 0) FROM $TABLE_CLIPS",
            null,
        ).use { cursor ->
            cursor.moveToFirst()
            return cursor.getLong(0) + 1
        }
    }

    companion object {
        private const val DB_NAME = "paste_tool.db"
        private const val DB_VERSION = 1
        private const val MAX_CLIPS_RETURNED = 200

        const val TABLE_CLIPS = "clips"
        const val COLUMN_ID = "id"
        const val COLUMN_CONTENT = "content"
        const val COLUMN_SOURCE = "source"
        const val COLUMN_CREATED_AT = "created_at"
    }
}
