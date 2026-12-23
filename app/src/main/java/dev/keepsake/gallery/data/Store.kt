package dev.keepsake.gallery.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class Indexed(val modified: Long, val text: String, val faces: Int)

/** Favorites and the on-device search index. Nothing here leaves the phone. */
class Store(context: Context) : SQLiteOpenHelper(context, "keepsake.db", null, 3) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE favorite(id INTEGER PRIMARY KEY)")
        db.execSQL("CREATE TABLE idx(id INTEGER PRIMARY KEY, modified INTEGER, text TEXT, faces INTEGER)")
        db.execSQL("CREATE TABLE bin(id INTEGER PRIMARY KEY, at INTEGER)")
        db.execSQL("CREATE TABLE pinned(name TEXT PRIMARY KEY)")
    }

    override fun onUpgrade(db: SQLiteDatabase, old: Int, new: Int) {
        if (old < 2) db.execSQL("CREATE TABLE IF NOT EXISTS bin(id INTEGER PRIMARY KEY, at INTEGER)")
        if (old < 3) db.execSQL("CREATE TABLE IF NOT EXISTS pinned(name TEXT PRIMARY KEY)")
    }

    /** Album names the user pinned to the top of Albums. */
    fun pinned(): Set<String> = readableDatabase.rawQuery("SELECT name FROM pinned", null).use { c ->
        buildSet { while (c.moveToNext()) add(c.getString(0)) }
    }

    fun setPinned(name: String, on: Boolean) {
        if (on) writableDatabase.insertWithOnConflict("pinned", null, ContentValues().apply { put("name", name) }, SQLiteDatabase.CONFLICT_IGNORE)
        else writableDatabase.delete("pinned", "name=?", arrayOf(name))
    }

    /** Photos hidden in our own bin, with when each was binned. The files stay where they are. */
    fun binned(): Map<Long, Long> = readableDatabase.rawQuery("SELECT id, at FROM bin", null).use { c ->
        buildMap { while (c.moveToNext()) put(c.getLong(0), c.getLong(1)) }
    }

    fun bin(ids: Collection<Long>, at: Long) = writableDatabase.run {
        beginTransaction()
        try {
            ids.forEach { insertWithOnConflict("bin", null, ContentValues().apply { put("id", it); put("at", at) }, SQLiteDatabase.CONFLICT_REPLACE) }
            setTransactionSuccessful()
        } finally { endTransaction() }
    }

    fun unbin(ids: Collection<Long>) = writableDatabase.run {
        beginTransaction()
        try {
            ids.forEach { delete("bin", "id=?", arrayOf(it.toString())) }
            setTransactionSuccessful()
        } finally { endTransaction() }
    }

    fun favorites(): Set<Long> = readableDatabase.rawQuery("SELECT id FROM favorite", null).use { c ->
        buildSet { while (c.moveToNext()) add(c.getLong(0)) }
    }

    fun setFavorite(id: Long, on: Boolean) {
        if (on) writableDatabase.insertWithOnConflict("favorite", null, ContentValues().apply { put("id", id) }, SQLiteDatabase.CONFLICT_IGNORE)
        else writableDatabase.delete("favorite", "id=?", arrayOf(id.toString()))
    }

    fun index(): Map<Long, Indexed> = readableDatabase.rawQuery("SELECT id, modified, text, faces FROM idx", null).use { c ->
        buildMap { while (c.moveToNext()) put(c.getLong(0), Indexed(c.getLong(1), c.getString(2) ?: "", c.getInt(3))) }
    }

    fun putIndex(id: Long, item: Indexed) {
        writableDatabase.insertWithOnConflict("idx", null, ContentValues().apply {
            put("id", id); put("modified", item.modified); put("text", item.text); put("faces", item.faces)
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }
}
