package com.suji.app

import android.app.Application
import com.suji.app.data.backup.BackupManager
import com.suji.app.data.db.LedgerWriteGuard
import com.suji.app.data.db.SuJiDatabase
import com.suji.app.data.prefs.PreferencesStore
import com.suji.app.data.repository.SuJiRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class SuJiApp : Application() {

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var database: SuJiDatabase
        private set
    lateinit var preferences: PreferencesStore
        private set
    lateinit var repository: SuJiRepository
        private set
    lateinit var backupManager: BackupManager
        private set

    override fun onCreate() {
        super.onCreate()
        database = SuJiDatabase.getInstance(this)
        preferences = PreferencesStore(this)
        val writes = LedgerWriteGuard()
        repository = SuJiRepository(this, database.suJiDao(), preferences, writes)
        backupManager = BackupManager(this, database.suJiDao(), preferences, writes)

        appScope.launch {
            repository.ensureDefaultCategories()
        }
    }
}
