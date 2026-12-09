package com.example.apimovil

import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import com.example.apimovil.data.SessionManager
import com.example.apimovil.data.notificaciones.NotificacionesForegroundService
import com.example.apimovil.data.notificaciones.NotificacionesStore
import com.example.apimovil.data.notificaciones.Notificador
import com.example.apimovil.data.notificaciones.programarSincronizacionNotificaciones

class GeoComApp : Application() {

    companion object {
        @Volatile
        var arranqueEnFrio: Boolean = true
    }

    override fun onCreate() {
        super.onCreate()
        SessionManager.init(this)
        NotificacionesStore.init(this)
        Notificador.crearCanales(this)

        if (BuildConfig.DEBUG) {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            val ignoring = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) pm.isIgnoringBatteryOptimizations(packageName) else true
            val areNotifEnabled = NotificationManagerCompat.from(this).areNotificationsEnabled()
            val permission = if (Build.VERSION.SDK_INT >= 33) {
                androidx.core.content.ContextCompat.checkSelfPermission(this, android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
            val channelImportance = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.getNotificationChannel(Notificador.CHANNEL_EVENTOS)?.importance ?: -1
            } else -1
            Log.i("GeoComNotif", "AppStart: Mfr=${Build.MANUFACTURER}, Model=${Build.MODEL}, SDK=${Build.VERSION.SDK_INT}, Rol=${SessionManager.rol}, NotifEnabled=$areNotifEnabled, PermGranted=$permission, ChannelImportance=$channelImportance, IgnoringBattery=$ignoring")
        }

        if (SessionManager.haySesion && SessionManager.recibeNotificaciones) {
            NotificacionesForegroundService.iniciar(this)
            programarSincronizacionNotificaciones(this)
        }
    }
}
