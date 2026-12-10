package uy.cargauy.mobile.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [TripEntity::class, TripEventEntity::class],
    version = 2,
    exportSchema = false
)
abstract class CargaDatabase : RoomDatabase() {

    abstract fun tripDao(): TripDao

    abstract fun tripEventDao(): TripEventDao

    companion object {
        private const val NAME = "carga-uy.db"

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE trip_events ADD COLUMN photoLocalPath TEXT")
                db.execSQL("ALTER TABLE trip_events ADD COLUMN photoPendingUpload INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun build(context: Context): CargaDatabase =
            Room.databaseBuilder(context.applicationContext, CargaDatabase::class.java, NAME)
                .addMigrations(MIGRATION_1_2)
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
    }
}
