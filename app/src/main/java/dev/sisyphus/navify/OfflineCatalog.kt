package dev.sisyphus.navify

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** Playlist membership only; song metadata lives in Media3's durable SQLite DownloadIndex. */
internal class OfflineCatalog(context: Context, name: String = "offline-collections.db") : SQLiteOpenHelper(context, name, null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE collections (id TEXT PRIMARY KEY, title TEXT NOT NULL, tracks TEXT NOT NULL)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
    fun save(collection: OfflineCollection) {
        writableDatabase.insertWithOnConflict("collections", null, ContentValues().apply {
            put("id", collection.key); put("title", collection.title); put("tracks", encodeTrackKeys(collection.trackKeys))
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }
    fun all(): List<OfflineCollection> = readableDatabase.query("collections", null, null, null, null, null, "title COLLATE NOCASE").use { cursor ->
        buildList { while (cursor.moveToNext()) add(OfflineCollection(cursor.getString(0), cursor.getString(1), decodeTrackKeys(cursor.getString(2)))) }
    }
    fun remove(key: String) { writableDatabase.delete("collections", "id = ?", arrayOf(key)) }
}
