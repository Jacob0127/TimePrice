package com.timeprice.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.timeprice.app.domain.model.HistoryRecord

class HistoryDatabase(context: Context) : SQLiteOpenHelper(context, "timeprice.db", null, 2) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE recognition_history (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                product_name TEXT NOT NULL,
                price REAL NOT NULL,
                work_minutes INTEGER NOT NULL,
                source_app TEXT NOT NULL,
                recognized_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            // v0.1.0 could not know the real source. Mark those rows honestly
            // instead of presenting the old placeholder as a real app label.
            val values = ContentValues().apply { put("source_app", "来源未记录（旧版）") }
            // Every v1 row came from a build that could only write a generic
            // placeholder, so none can be promoted to a real source label.
            db.update("recognition_history", values, null, null)
        }
    }

    @Synchronized
    fun insert(record: HistoryRecord): Long {
        val values = ContentValues().apply {
            put("product_name", record.productName.take(100))
            put("price", record.price)
            put("work_minutes", record.workMinutes)
            put("source_app", record.sourceApp.take(60))
            put("recognized_at", record.recognizedAt)
        }
        return writableDatabase.insertOrThrow("recognition_history", null, values)
    }

    @Synchronized
    fun all(): List<HistoryRecord> {
        val records = mutableListOf<HistoryRecord>()
        readableDatabase.query(
            "recognition_history",
            arrayOf("id", "product_name", "price", "work_minutes", "source_app", "recognized_at"),
            null, null, null, null, "recognized_at DESC, id DESC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                records += HistoryRecord(
                    id = cursor.getLong(0),
                    productName = cursor.getString(1),
                    price = cursor.getDouble(2),
                    workMinutes = cursor.getLong(3),
                    sourceApp = cursor.getString(4),
                    recognizedAt = cursor.getLong(5)
                )
            }
        }
        return records
    }

    @Synchronized
    fun delete(id: Long): Int = writableDatabase.delete("recognition_history", "id = ?", arrayOf(id.toString()))

    @Synchronized
    fun updateProductName(id: Long, productName: String): Int {
        val values = ContentValues().apply { put("product_name", productName.take(100)) }
        return writableDatabase.update("recognition_history", values, "id = ?", arrayOf(id.toString()))
    }

    @Synchronized
    fun clear(): Int = writableDatabase.delete("recognition_history", null, null)
}
