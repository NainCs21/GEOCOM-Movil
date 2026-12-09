package com.example.apimovil.data.notificaciones

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import com.example.apimovil.BuildConfig
import com.example.apimovil.MainActivity
import com.example.apimovil.R
import com.example.apimovil.data.SessionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class NotificacionesForegroundService : Service() {

    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var pollingJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        try {
            Notificador.crearCanales(applicationContext)
            val notification = construirNotificacion()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            Log.w("GeoComService", "Error en onCreate al llamar startForeground", e)
            stopSelf()
        }
    }

    private fun construirNotificacion(): Notification {
        val notificationIntent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            notificationIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(this, Notificador.CHANNEL_SERVICIO)
            .setContentTitle("GESTCOM")
            .setContentText("Monitoreando solicitudes y órdenes en segundo plano")
            .setSmallIcon(R.drawable.ic_bell)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pendingIntent)
            .build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        SessionManager.init(applicationContext)

        if (BuildConfig.DEBUG) {
            Log.i("GeoComService", "onStartCommand: haySesion=${SessionManager.haySesion}, recibeNotificaciones=${SessionManager.recibeNotificaciones}")
        }

        if (!SessionManager.haySesion || !SessionManager.recibeNotificaciones) {
            if (BuildConfig.DEBUG) Log.w("GeoComService", "onStartCommand: sin sesión o sin permisos para consultar, deteniendo servicio.")
            detenerServicioLocal()
            return START_NOT_STICKY
        }

        iniciarPolling()

        return START_STICKY
    }

    private fun iniciarPolling() {
        if (pollingJob?.isActive == true) return

        if (BuildConfig.DEBUG) Log.i("GeoComService", "Iniciando bucle de polling (cada 30s)...")

        pollingJob = serviceScope.launch {
            while (isActive) {
                if (!SessionManager.haySesion || !SessionManager.recibeNotificaciones) {
                    if (BuildConfig.DEBUG) Log.w("GeoComService", "Polling detenido: sesión inválida o sin permisos.")
                    detenerServicioLocal()
                    break
                }
                try {
                    if (BuildConfig.DEBUG) Log.i("GeoComService", "Polling ejecutando sincronización...")
                    NotificacionesRepository.sincronizar(applicationContext)
                } catch (e: Exception) {
                    Log.e("GeoComService", "Error durante sincronización en segundo plano", e)
                }
                delay(30_000L)
            }
        }
    }

    private fun detenerServicioLocal() {
        if (BuildConfig.DEBUG) Log.i("GeoComService", "detenerServicioLocal llamado")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    override fun onDestroy() {
        if (BuildConfig.DEBUG) Log.i("GeoComService", "onDestroy del servicio")
        super.onDestroy()
        serviceScope.cancel()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (BuildConfig.DEBUG) Log.w("GeoComService", "onTaskRemoved: app deslizada/cerrada por el usuario")
        try {
            val intent = Intent(applicationContext, NotificacionesForegroundService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ContextCompat.startForegroundService(applicationContext, intent)
            } else {
                applicationContext.startService(intent)
            }
        } catch (e: Exception) {
            Log.w("GeoComService", "Error al reiniciar servicio en onTaskRemoved, encolando OneTimeWork", e)
            val workRequest = OneTimeWorkRequestBuilder<SincronizarNotificacionesWorker>()
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .build()
            WorkManager.getInstance(applicationContext).enqueue(workRequest)
        }
        super.onTaskRemoved(rootIntent)
    }

    companion object {
        private const val NOTIFICATION_ID = 9991

        fun iniciar(context: Context) {
            val intent = Intent(context, NotificacionesForegroundService::class.java)
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    ContextCompat.startForegroundService(context, intent)
                } else {
                    context.startService(intent)
                }
                if (BuildConfig.DEBUG) Log.i("GeoComService", "NotificacionesForegroundService.iniciar ejecutado con éxito")
            } catch (e: Exception) {
                Log.w("GeoComService", "Fallo al iniciar servicio foreground (posible ForegroundServiceStartNotAllowedException), encolando OneTimeWork", e)
                val workRequest = OneTimeWorkRequestBuilder<SincronizarNotificacionesWorker>()
                    .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                    .build()
                WorkManager.getInstance(context).enqueue(workRequest)
            }
        }

        fun detener(context: Context) {
            if (BuildConfig.DEBUG) Log.i("GeoComService", "NotificacionesForegroundService.detener ejecutado")
            val intent = Intent(context, NotificacionesForegroundService::class.java)
            context.stopService(intent)
        }
    }
}
