package com.offcalls.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * The 号码库 SQLite database (PRD §5.8.5), at `databases/offcalls-phonebook.db` (+`-wal`/`-shm`)
 * in the app's private data dir → cleared on uninstall (§6.5 privacy; 安卓开发规范 §1.6). It is the
 * app's only phonebook storage: rows, shard versions and sync metadata.
 *
 * 可再生，销毁无损: every row comes from the server and a sync reseeds it; the tier URLs live in
 * prefs, so a lost DB needs only one tap on 「立即同步」. Hence `exportSchema = false` and destructive migration — a version bump
 * just empties the 号码库 until the next sync.
 *
 * No main-thread queries: callers (screening service, search VM, settings VM, sync, AppData
 * readiness) all touch it from IO / Default dispatchers, so Room's main-thread check stays on.
 */
@Database(
    entities = [ContactEntity::class, PhoneEntity::class, ShardEntity::class, TierMetaEntity::class],
    version = 3,   // 2: tier_meta.source · 3: drop tier_meta.conflicts
    exportSchema = false,
)
abstract class PhoneDatabase : RoomDatabase() {
    abstract fun dao(): PhoneDao

    companion object {
        const val DB_NAME = "offcalls-phonebook.db"

        fun open(context: Context): PhoneDatabase =
            Room.databaseBuilder(context.applicationContext, PhoneDatabase::class.java, DB_NAME)
                // Re-derivable from the server (see KDoc) → a schema change just drops and resyncs.
                .fallbackToDestructiveMigration()
                .build()
    }
}
