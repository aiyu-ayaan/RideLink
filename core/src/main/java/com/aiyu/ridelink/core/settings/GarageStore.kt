package com.aiyu.ridelink.core.settings

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.aiyu.ridelink.core.backup.Row
import com.aiyu.ridelink.core.backup.columns
import com.aiyu.ridelink.core.backup.insertRow
import com.aiyu.ridelink.core.backup.rows
import com.aiyu.ridelink.core.protocol.ClusterModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** A paired scooter. [model] null = Auto. */
data class Bike(val address: String, val name: String?, val model: ClusterModel?)

/**
 * Every scooter the rider has paired (framework SQLite; lists stay out of DataStore).
 * The active one is still `Settings.deviceAddress`, so the service and boot paths only ever see one bike.
 */
@Singleton
class GarageStore @Inject constructor(@ApplicationContext context: Context, settings: SettingsRepository) {
    private val db = Helper(context)
    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _bikes = MutableStateFlow<List<Bike>>(emptyList())
    /** In pairing order. */
    val bikes: StateFlow<List<Bike>> = _bikes.asStateFlow()

    init {
        io.launch {
            // Installs from before multi-bike have one scooter in DataStore only; adopt it.
            val s = settings.current()
            s.deviceAddress?.let { add(Bike(it, s.deviceName, s.model)) } ?: reload()
        }
    }

    /** Adds or updates the bike with this address. */
    suspend fun add(bike: Bike) = withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put("address", bike.address); put("name", bike.name); put("model", bike.model?.name)
        }
        val w = db.writableDatabase
        // Update in place: replacing the row would reset `added` (list order) and drop `display_code`.
        if (w.update(T_BIKES, values, "address = ?", arrayOf(bike.address)) == 0) w.insert(T_BIKES, null, values)
        reload()
    }

    /** The rider's own name for a scooter, kept in the same column as its Bluetooth name. */
    suspend fun rename(address: String, name: String) = withContext(Dispatchers.IO) {
        db.writableDatabase.update(T_BIKES, ContentValues().apply { put("name", name) }, "address = ?", arrayOf(address))
        reload()
    }

    suspend fun setModel(address: String, model: ClusterModel?) = withContext(Dispatchers.IO) {
        db.writableDatabase.update(T_BIKES, ContentValues().apply { put("model", model?.name) }, "address = ?", arrayOf(address))
        reload()
    }

    /** `5A 11` [9] as the display reports it, kept per scooter to build the model-code table (issue #38). */
    suspend fun setDisplayCode(address: String, code: Int) = withContext(Dispatchers.IO) {
        db.writableDatabase.update(T_BIKES, ContentValues().apply { put("display_code", code) }, "address = ?", arrayOf(address))
    }

    suspend fun remove(address: String) = withContext(Dispatchers.IO) {
        db.writableDatabase.delete(T_BIKES, "address = ?", arrayOf(address))
        reload()
    }

    /** Re-pair: the saved scooter at [from] becomes [to], keeping its model and place in the list. */
    suspend fun readdress(from: String, to: Bike) = withContext(Dispatchers.IO) {
        val w = db.writableDatabase
        w.beginTransaction()
        try {
            if (from != to.address) w.delete(T_BIKES, "address = ?", arrayOf(to.address))
            w.update(T_BIKES, ContentValues().apply { put("address", to.address); put("name", to.name) }, "address = ?", arrayOf(from))
            w.setTransactionSuccessful()
        } finally {
            w.endTransaction()
        }
        reload()
    }

    /** garage.db rows for the cloud backup. */
    suspend fun backupRows(): List<Row> = withContext(Dispatchers.IO) { db.readableDatabase.rows(T_BIKES) }

    /** Swaps the saved scooters for [rows] (restore / merge from the cloud). */
    suspend fun replaceAll(rows: List<Row>) = withContext(Dispatchers.IO) {
        val w = db.writableDatabase
        w.beginTransaction()
        try {
            w.delete(T_BIKES, null, null)
            val cols = w.columns(T_BIKES)
            rows.forEach { w.insertRow(T_BIKES, it, cols) }
            w.setTransactionSuccessful()
        } finally {
            w.endTransaction()
        }
        reload()
    }

    private fun reload() {
        _bikes.value = db.readableDatabase.query(T_BIKES, null, null, null, null, null, "added ASC").use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        Bike(
                            address = c.getString(c.getColumnIndexOrThrow("address")),
                            name = c.getString(c.getColumnIndexOrThrow("name")),
                            model = ClusterModel.byName(c.getString(c.getColumnIndexOrThrow("model"))),
                        ),
                    )
                }
            }
        }
    }

    private class Helper(context: Context) : SQLiteOpenHelper(context, "garage.db", null, 2) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                """CREATE TABLE $T_BIKES (address TEXT PRIMARY KEY, name TEXT, model TEXT,
                added INTEGER NOT NULL DEFAULT (strftime('%s','now')), display_code INTEGER)""",
            )
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            if (oldVersion < 2) db.execSQL("ALTER TABLE $T_BIKES ADD COLUMN display_code INTEGER")
        }
    }

    private companion object {
        const val T_BIKES = "bikes"
    }
}
