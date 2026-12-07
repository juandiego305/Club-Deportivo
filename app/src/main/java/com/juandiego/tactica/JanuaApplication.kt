package com.juandiego.tactica

import android.app.Application
import com.juandiego.tactica.notifications.ReminderNotifier
import com.juandiego.tactica.notifications.ReminderWorker
import dagger.hilt.android.HiltAndroidApp

/** Punto de entrada de Hilt (inyección de dependencias) y de los recordatorios diarios. */
@HiltAndroidApp
class JanuaApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        ReminderNotifier.createChannel(this)
        ReminderWorker.schedule(this)
    }
}
