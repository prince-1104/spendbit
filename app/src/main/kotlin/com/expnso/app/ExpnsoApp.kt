package com.expnso.app

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.room.Room
import com.expnso.app.capture.Notifier
import com.expnso.app.capture.Tracker
import com.expnso.app.data.ExpnsoDb
import com.expnso.app.data.Repository
import com.expnso.app.data.Settings
import com.expnso.app.popup.PopupLauncher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Holds the app's few long-lived objects. */
class ExpnsoApp : Application() {
    val settings by lazy { Settings(this) }
    val repository by lazy { Repository(Room.databaseBuilder(this, ExpnsoDb::class.java, "expnso.db").build(), settings) }
    val tracker by lazy { Tracker(repository, Notifier(this), popup) }
    val popup by lazy { PopupLauncher(this) }

    /** For work that must finish even when no screen is open. */
    val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, e -> Log.e("SpendBit", "Background work failed", e) },
    )

    override fun onCreate() {
        super.onCreate()
        scope.launch { repository.seed() }
    }
}

val Context.app: ExpnsoApp get() = applicationContext as ExpnsoApp
