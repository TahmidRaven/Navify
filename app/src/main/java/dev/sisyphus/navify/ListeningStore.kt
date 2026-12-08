package dev.sisyphus.navify

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** IDs, source-account hashes and original listen timestamps only. Never auth/URLs. */
internal class ListeningStore(context: Context, name: String = "listening-v1.db") : SQLiteOpenHelper(context, name, null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE plays (id TEXT PRIMARY KEY, owner TEXT NOT NULL, song_id TEXT NOT NULL, started_ms INTEGER NOT NULL, submitted INTEGER NOT NULL DEFAULT 0)")
        db.execSQL("CREATE INDEX pending_plays ON plays (submitted, owner, started_ms)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
    fun add(event: ListeningEvent) {
        require(event.owner.matches(Regex("[0-9a-f]{64}")) && event.songId.isNotBlank() && event.startedAtMs > 0)
        writableDatabase.insertWithOnConflict("plays", null, ContentValues().apply {
            put("id", event.id); put("owner", event.owner); put("song_id", event.songId); put("started_ms", event.startedAtMs)
        }, SQLiteDatabase.CONFLICT_IGNORE)
    }
    fun owners(): List<String> = readableDatabase.query(true, "plays", arrayOf("owner"), "submitted = 0", null, null, null, "owner", null).use {
        buildList { while (it.moveToNext()) add(it.getString(0)) }
    }
    fun pending(owner: String, limit: Int = 20): List<ListeningEvent> = readableDatabase.query("plays", null,
        "submitted = 0 AND owner = ?", arrayOf(owner), null, null, "started_ms, id", limit.toString()).use {
        buildList { while (it.moveToNext()) add(ListeningEvent(it.getString(0), it.getString(1), it.getString(2), it.getLong(3))) }
    }
    fun acknowledge(id: String) { writableDatabase.execSQL("UPDATE plays SET submitted = 1 WHERE id = ?", arrayOf(id)) }
    fun count(submitted: Boolean): Int = readableDatabase.rawQuery("SELECT COUNT(*) FROM plays WHERE submitted = ?", arrayOf(if (submitted) "1" else "0")).use { it.moveToFirst(); it.getInt(0) }
    fun clearPending() { writableDatabase.delete("plays", "submitted = 0", null) }
}
