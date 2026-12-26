/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Banco Neural SQLite — 10/10)
 * ============================================================================
 */
package com.seuprojeto.copilot

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class NeuralMemoryDatabase(context: Context) :
    SQLiteOpenHelper(context.applicationContext, "copilot_hc_memory.db", null, 1) {

    init {
        // WAL: leituras não bloqueiam escritas (e vice-versa) em varreduras concorrentes.
        setWriteAheadLoggingEnabled(true)
    }

    @Volatile private var insertsDesdePoda = 0

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS memories (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "category TEXT, " +
                "content TEXT, " +
                "created_at INTEGER)"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS procedural_skills (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "trigger_phrase TEXT, " +
                "app_package TEXT, " +
                "action_sequence TEXT, " +
                "created_at INTEGER)"
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS memories")
        db.execSQL("DROP TABLE IF EXISTS procedural_skills")
        onCreate(db)
    }

    @Synchronized
    fun storeMemory(category: String, content: String) {
        if (content.isBlank()) return
        val db = writableDatabase
        val values = ContentValues().apply {
            put("category", category.trim().take(48))
            put("content", content.trim().take(1000))
            put("created_at", System.currentTimeMillis())
        }
        db.insert("memories", null, values)
        // Poda a cada 25 inserções em vez de varrer a tabela a cada storeMemory (menos I/O flash).
        if (++insertsDesdePoda >= 25) {
            insertsDesdePoda = 0
            db.execSQL("DELETE FROM memories WHERE id NOT IN (SELECT id FROM memories ORDER BY id DESC LIMIT 500)")
        }
    }

    @Synchronized
    fun storeProceduralSkill(triggerPhrase: String, appPackage: String, actionSequence: String) {
        if (triggerPhrase.isBlank() || actionSequence.isBlank()) return
        val db = writableDatabase
        val values = ContentValues().apply {
            put("trigger_phrase", triggerPhrase.trim().take(200))
            put("app_package", appPackage.trim().take(120))
            put("action_sequence", actionSequence.trim().take(1000))
            put("created_at", System.currentTimeMillis())
        }
        db.insert("procedural_skills", null, values)
        db.execSQL("DELETE FROM procedural_skills WHERE id NOT IN (SELECT id FROM procedural_skills ORDER BY id DESC LIMIT 200)")
    }

    @Synchronized
    fun getProceduralSkills(limit: Int = 10): List<String> {
        val safeLimit = limit.coerceIn(1, 100)
        val list = ArrayList<String>(safeLimit)
        val cursor = readableDatabase.rawQuery(
            "SELECT trigger_phrase, app_package, action_sequence " +
                "FROM procedural_skills ORDER BY id DESC LIMIT ?",
            arrayOf(safeLimit.toString())
        )
        cursor.use {
            while (it.moveToNext()) {
                list.add("[${it.getString(1)}] ${it.getString(0)} -> ${it.getString(2)}")
            }
        }
        return list
    }

    @Synchronized
    fun getRecentMemories(limit: Int = 25): List<String> {
        val safeLimit = limit.coerceIn(1, 200)
        val list = ArrayList<String>(safeLimit)
        val cursor = readableDatabase.rawQuery(
            "SELECT category, content FROM memories ORDER BY id DESC LIMIT ?",
            arrayOf(safeLimit.toString())
        )
        cursor.use {
            while (it.moveToNext()) {
                list.add("[${it.getString(0)}] ${it.getString(1)}")
            }
        }
        return list
    }
}
