package dev.keepsake.gallery.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class Indexed(val modified: Long, val text: String, val faces: Int)

/** Favorites and the on-device search index. Nothing here leaves the phone. */
class Store(context: Context) : SQLiteOpenHelper(context, "keepsake.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE favorite(id INTEGER PRIMARY KEY)")
        db.execSQL("CREATE TABLE idx(id INTEGER PRIMARY KEY, modified INTEGER, text TEXT, faces INTEGER)")
    }

    override fun onUpgrade(db: SQLiteDatabase, old: Int, new: Int) = Unit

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
