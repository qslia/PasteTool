package com.example.codereader

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * Stores messages (text clips and shared images/videos/files) sent from the phone or
 * from the computer webpage. Newest clips have the highest id and are returned first.
 * Media and file data live in the app's private media directory and are removed
 * together with their rows.
 */
class ClipDbHelper(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    private val appContext = context.applicationContext

    override fun onCreate(db: SQLiteDatabase) {
        createClipsTable(db)
        createIndexes(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL(
                "ALTER TABLE $TABLE_CLIPS ADD COLUMN $COLUMN_TYPE TEXT NOT NULL DEFAULT '${Clip.TYPE_TEXT}'"
            )
            db.execSQL("ALTER TABLE $TABLE_CLIPS ADD COLUMN $COLUMN_FILE_NAME TEXT")
            db.execSQL("ALTER TABLE $TABLE_CLIPS ADD COLUMN $COLUMN_MIME_TYPE TEXT")
            db.execSQL(
                "ALTER TABLE $TABLE_CLIPS ADD COLUMN $COLUMN_WIDTH INTEGER NOT NULL DEFAULT 0"
            )
            db.execSQL(
                "ALTER TABLE $TABLE_CLIPS ADD COLUMN $COLUMN_HEIGHT INTEGER NOT NULL DEFAULT 0"
            )
        }
        if (oldVersion < 3) {
            db.execSQL(
                "ALTER TABLE $TABLE_CLIPS ADD COLUMN $COLUMN_DURATION_MS INTEGER NOT NULL DEFAULT 0"
            )
            db.execSQL(
                "ALTER TABLE $TABLE_CLIPS ADD COLUMN $COLUMN_SIZE_BYTES INTEGER NOT NULL DEFAULT 0"
            )
        }
        if (oldVersion < 4) {
            db.execSQL(
                "ALTER TABLE $TABLE_CLIPS ADD COLUMN $COLUMN_DISPLAY_NAME TEXT"
            )
        }
    }

    private fun createClipsTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_CLIPS (
                $COLUMN_ID INTEGER PRIMARY KEY,
                $COLUMN_CONTENT TEXT NOT NULL,
                $COLUMN_SOURCE TEXT NOT NULL,
                $COLUMN_CREATED_AT INTEGER NOT NULL,
                $COLUMN_TYPE TEXT NOT NULL DEFAULT '${Clip.TYPE_TEXT}',
                $COLUMN_FILE_NAME TEXT,
                $COLUMN_MIME_TYPE TEXT,
                $COLUMN_WIDTH INTEGER NOT NULL DEFAULT 0,
                $COLUMN_HEIGHT INTEGER NOT NULL DEFAULT 0,
                $COLUMN_DURATION_MS INTEGER NOT NULL DEFAULT 0,
                $COLUMN_SIZE_BYTES INTEGER NOT NULL DEFAULT 0,
                $COLUMN_DISPLAY_NAME TEXT
            )
            """.trimIndent()
        )
    }

    private fun createIndexes(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE INDEX idx_clips_created_at ON $TABLE_CLIPS ($COLUMN_CREATED_AT)"
        )
    }

    /**
     * Returns up to [limit] newest clips, newest first.
     */
    fun getAllClips(limit: Int = MAX_CLIPS_RETURNED): List<Clip> =
        readableDatabase.rawQuery(
            """
            SELECT $COLUMN_ID, $COLUMN_CONTENT, $COLUMN_SOURCE, $COLUMN_CREATED_AT,
                   $COLUMN_TYPE, $COLUMN_FILE_NAME, $COLUMN_MIME_TYPE,
                   $COLUMN_WIDTH, $COLUMN_HEIGHT, $COLUMN_DURATION_MS, $COLUMN_SIZE_BYTES,
                   $COLUMN_DISPLAY_NAME
            FROM $TABLE_CLIPS
            ORDER BY $COLUMN_ID DESC
            LIMIT ?
            """.trimIndent(),
            arrayOf(limit.toString()),
        ).use { cursor -> readClips(cursor) }

    private fun getClip(id: Long): Clip? =
        readableDatabase.query(
            TABLE_CLIPS,
            CLIP_COLUMNS,
            "$COLUMN_ID = ?",
            arrayOf(id.toString()),
            null,
            null,
            null,
        ).use { cursor -> readClips(cursor).firstOrNull() }

    private fun readClips(cursor: Cursor): List<Clip> {
        val result = mutableListOf<Clip>()
        val idIndex = cursor.getColumnIndexOrThrow(COLUMN_ID)
        val contentIndex = cursor.getColumnIndexOrThrow(COLUMN_CONTENT)
        val sourceIndex = cursor.getColumnIndexOrThrow(COLUMN_SOURCE)
        val createdAtIndex = cursor.getColumnIndexOrThrow(COLUMN_CREATED_AT)
        val typeIndex = cursor.getColumnIndexOrThrow(COLUMN_TYPE)
        val fileNameIndex = cursor.getColumnIndexOrThrow(COLUMN_FILE_NAME)
        val mimeTypeIndex = cursor.getColumnIndexOrThrow(COLUMN_MIME_TYPE)
        val widthIndex = cursor.getColumnIndexOrThrow(COLUMN_WIDTH)
        val heightIndex = cursor.getColumnIndexOrThrow(COLUMN_HEIGHT)
        val durationIndex = cursor.getColumnIndexOrThrow(COLUMN_DURATION_MS)
        val sizeIndex = cursor.getColumnIndexOrThrow(COLUMN_SIZE_BYTES)
        val displayNameIndex = cursor.getColumnIndexOrThrow(COLUMN_DISPLAY_NAME)
        while (cursor.moveToNext()) {
            result += Clip(
                id = cursor.getLong(idIndex),
                content = cursor.getString(contentIndex),
                source = cursor.getString(sourceIndex),
                createdAt = cursor.getLong(createdAtIndex),
                type = cursor.getString(typeIndex),
                fileName = if (cursor.isNull(fileNameIndex)) null else cursor.getString(fileNameIndex),
                mimeType = if (cursor.isNull(mimeTypeIndex)) null else cursor.getString(mimeTypeIndex),
                width = cursor.getInt(widthIndex),
                height = cursor.getInt(heightIndex),
                durationMs = cursor.getLong(durationIndex),
                sizeBytes = cursor.getLong(sizeIndex),
                displayName = if (cursor.isNull(displayNameIndex)) null
                    else cursor.getString(displayNameIndex),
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
        type: String = Clip.TYPE_TEXT,
        fileName: String? = null,
        mimeType: String? = null,
        width: Int = 0,
        height: Int = 0,
        durationMs: Long = 0L,
        sizeBytes: Long = 0L,
        displayName: String? = null,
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
                    put(COLUMN_TYPE, type)
                    put(COLUMN_FILE_NAME, fileName)
                    put(COLUMN_MIME_TYPE, mimeType)
                    put(COLUMN_WIDTH, width)
                    put(COLUMN_HEIGHT, height)
                    put(COLUMN_DURATION_MS, durationMs)
                    put(COLUMN_SIZE_BYTES, sizeBytes)
                    put(COLUMN_DISPLAY_NAME, displayName)
                },
            )
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return Clip(
            id = newId,
            content = content,
            source = source,
            createdAt = createdAt,
            type = type,
            fileName = fileName,
            mimeType = mimeType,
            width = width,
            height = height,
            durationMs = durationMs,
            sizeBytes = sizeBytes,
            displayName = displayName,
        )
    }

    fun deleteClip(id: Long): Boolean {
        val clip = getClip(id) ?: return false
        val deleted = writableDatabase.delete(
            TABLE_CLIPS,
            "$COLUMN_ID = ?",
            arrayOf(id.toString()),
        ) > 0
        if (deleted) {
            ClipMedia.deleteFile(appContext, clip.fileName)
        }
        return deleted
    }

    fun deleteClipsBySource(source: String): Int {
        val files = mutableListOf<String>()
        readableDatabase.rawQuery(
            "SELECT $COLUMN_FILE_NAME FROM $TABLE_CLIPS WHERE $COLUMN_SOURCE = ? AND $COLUMN_FILE_NAME IS NOT NULL",
            arrayOf(source),
        ).use { cursor ->
            while (cursor.moveToNext()) {
                cursor.getString(0)?.let { files += it }
            }
        }
        val count = writableDatabase.delete(
            TABLE_CLIPS,
            "$COLUMN_SOURCE = ?",
            arrayOf(source),
        )
        files.forEach { ClipMedia.deleteFile(appContext, it) }
        return count
    }

    fun deleteAllClips(): Int {
        val files = mutableListOf<String>()
        readableDatabase.rawQuery(
            "SELECT $COLUMN_FILE_NAME FROM $TABLE_CLIPS WHERE $COLUMN_FILE_NAME IS NOT NULL",
            null,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                cursor.getString(0)?.let { files += it }
            }
        }
        val count = writableDatabase.delete(TABLE_CLIPS, null, null)
        files.forEach { ClipMedia.deleteFile(appContext, it) }
        return count
    }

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
        private const val DB_VERSION = 4
        private const val MAX_CLIPS_RETURNED = 1000

        const val TABLE_CLIPS = "clips"
        const val COLUMN_ID = "id"
        const val COLUMN_CONTENT = "content"
        const val COLUMN_SOURCE = "source"
        const val COLUMN_CREATED_AT = "created_at"
        const val COLUMN_TYPE = "type"
        const val COLUMN_FILE_NAME = "file_name"
        const val COLUMN_MIME_TYPE = "mime_type"
        const val COLUMN_WIDTH = "width"
        const val COLUMN_HEIGHT = "height"
        const val COLUMN_DURATION_MS = "duration_ms"
        const val COLUMN_SIZE_BYTES = "size_bytes"
        const val COLUMN_DISPLAY_NAME = "display_name"

        private val CLIP_COLUMNS = arrayOf(
            COLUMN_ID,
            COLUMN_CONTENT,
            COLUMN_SOURCE,
            COLUMN_CREATED_AT,
            COLUMN_TYPE,
            COLUMN_FILE_NAME,
            COLUMN_MIME_TYPE,
            COLUMN_WIDTH,
            COLUMN_HEIGHT,
            COLUMN_DURATION_MS,
            COLUMN_SIZE_BYTES,
            COLUMN_DISPLAY_NAME,
        )
    }
}
