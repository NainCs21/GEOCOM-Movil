package com.example.apimovil

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavOptions
import androidx.navigation.fragment.NavHostFragment
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.apimovil.data.ApiClient
import com.example.apimovil.data.SessionManager
import com.example.apimovil.data.SesionEventos
import com.example.apimovil.data.notificaciones.NotificacionesForegroundService
import com.example.apimovil.data.notificaciones.NotificacionesRepository
import com.example.apimovil.data.notificaciones.NotificacionesStore
import com.example.apimovil.data.notificaciones.Notificador
import com.example.apimovil.data.notificaciones.SincronizarNotificacionesWorker
import com.example.apimovil.data.notificaciones.cancelarSincronizacionNotificaciones
import com.example.apimovil.data.notificaciones.programarSincronizacionNotificaciones
import com.example.apimovil.databinding.ActivityMainBinding
import com.example.apimovil.ui.common.Validadores
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private var yaPidioPermisoEnEsteArranque = false

    private val lanzadorPermisoNotificaciones = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { concedido ->
        if (concedido) {
            if (SessionManager.recibeNotificaciones) {
                NotificacionesForegroundService.iniciar(this)
                programarSincronizacionNotificaciones(this)
            }
        } else {
            comprobarPermisosYCanales()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
        super.onCreate(savedInstanceState)
        SessionManager.init(this)

        limpiarCacheViejo(cacheDir)

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val navHost = supportFragmentManager.findFragmentById(R.id.navHostFragment) as NavHostFragment
        val navController: NavController = navHost.navController

        val esArranqueEnFrio = GeoComApp.arranqueEnFrio
        GeoComApp.arranqueEnFrio = false

        if (SessionManager.haySesion) {
            if (esArranqueEnFrio) {
                val destino = if (SessionManager.esConductor) R.id.homeConductorFragment else R.id.homeAdminFragment
                val graph = navController.navInflater.inflate(R.navigation.nav_graph)
                graph.setStartDestination(destino)
                navController.graph = graph
            }

            // Cold start call to /yo
            lifecycleScope.launch {
                try {
                    val usuario = ApiClient.api.yo()
                    val rolAnterior = SessionManager.rol
                    SessionManager.actualizarUsuario(usuario.nombre, usuario.correo, usuario.rol, usuario.telefono, usuario.cargo)
                    if (usuario.rol != rolAnterior) {
                        if (SessionManager.recibeNotificaciones) {
                            NotificacionesForegroundService.iniciar(this@MainActivity)
                            programarSincronizacionNotificaciones(this@MainActivity)
                        } else {
                            NotificacionesForegroundService.detener(this@MainActivity)
                            cancelarSincronizacionNotificaciones(this@MainActivity)
                        }
                        if (esArranqueEnFrio) {
                            val nuevoDestino = if (SessionManager.esConductor) R.id.homeConductorFragment else R.id.homeAdminFragment
                            val graph = navController.navInflater.inflate(R.navigation.nav_graph)
                            graph.setStartDestination(nuevoDestino)
                            navController.graph = graph
                        }
                    }
                } catch (_: IOException) {
                    // Offline mode, maintain session
                } catch (_: Exception) {
                    // Other errors (401 handled by interceptor)
                }
            }

            if (SessionManager.recibeNotificaciones) {
                NotificacionesForegroundService.iniciar(this)
                programarSincronizacionNotificaciones(this)
                lifecycleScope.launch {
                    NotificacionesRepository.sincronizar(this@MainActivity)
                }
            }
        }

        verificarYPedirPermisoNotificaciones()
        verificarBateriaOptimizada()
        handleNotificationIntent(intent, navController)

        // Observar eventos globales de sesion y chequeo periodico de notificaciones
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    while (true) {
                        if (SessionManager.haySesion && SessionManager.recibeNotificaciones) {
                            NotificacionesRepository.sincronizar(this@MainActivity)
                        }
                        delay(10_000L) // Chequeo de notificaciones cada 10 segundos en primer plano
                    }
                }
                launch {
                    SesionEventos.sesionExpirada.collect { mensaje ->
                        SessionManager.guardarMensajeSalida(mensaje)
                        NotificacionesForegroundService.detener(this@MainActivity)
                        cancelarSincronizacionNotificaciones(this@MainActivity)
                        val currentDest = navController.currentDestination?.id
                        if (currentDest != null && currentDest != R.id.loginFragment) {
                            val navOptions = NavOptions.Builder()
                                .setPopUpTo(R.id.nav_graph, true)
                                .build()
                            navController.navigate(R.id.loginFragment, null, navOptions)
                        }
                        SesionEventos.reiniciarGuardia()
                    }
                }
            }
        }
    }

    private fun limpiarCacheViejo(cacheDir: File) {
        try {
            val carpetas = listOf("evidencias", "facturas", "reportes", "vehiculos")
            val ahora = System.currentTimeMillis()
            val limite24h = 24 * 60 * 60 * 1000L
            for (nombreCarpet in carpetas) {
                val dir = File(cacheDir, nombreCarpet)
                if (dir.exists() && dir.isDirectory) {
                    dir.listFiles()?.forEach { file ->
                        if (ahora - file.lastModified() > limite24h) {
                            file.delete()
                        }
                    }
                }
            }
        } catch (_: Exception) {}
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val navHost = supportFragmentManager.findFragmentById(R.id.navHostFragment) as NavHostFragment
        handleNotificationIntent(intent, navHost.navController)
    }

    private fun handleNotificationIntent(intent: Intent, navController: NavController) {
        val notifIdRaw = intent.getStringExtra("notif_id")
        val notifId = if (!notifIdRaw.isNullOrBlank() && notifIdRaw.length <= 100) notifIdRaw else null
        val destino = intent.getStringExtra("notif_destino")
        val ordenId = intent.getIntExtra("notif_orden_id", -1)

        if (!notifId.isNullOrBlank()) {
            NotificacionesStore.marcarLeida(notifId)
        }

        if (!destino.isNullOrBlank()) {
            binding.root.post {
                executeNavigation(navController, destino, ordenId)
            }
            intent.removeExtra("notif_id")
            intent.removeExtra("notif_destino")
            intent.removeExtra("notif_orden_id")
        }
    }

    private fun executeNavigation(navController: NavController, destino: String, ordenId: Int) {
        if (!SessionManager.haySesion || !SessionManager.recibeNotificaciones) return
        try {
            when (destino) {
                "orden" -> {
                    if (Validadores.idValido(ordenId)) {
                        val bundle = Bundle().apply { putInt("ordenId", ordenId) }
                        val destId = if (SessionManager.esConductor) R.id.ordenDetalleFragment else R.id.ordenDetalleAdminFragment
                        navController.navigate(destId, bundle)
                    }
                }
                "solicitudes" -> {
                    if (!SessionManager.esConductor) {
                        navController.navigate(R.id.solicitudesPendientesFragment)
                    }
                }
                "notificaciones" -> {
                    if (!SessionManager.esConductor) {
                        navController.navigate(R.id.notificacionesFragment)
                    }
                }
            }
        } catch (_: Exception) {}
    }

    private fun irAlLoginSiNoHaySesion() {
        if (SessionManager.haySesion) return
        try {
            val navHost = supportFragmentManager.findFragmentById(R.id.navHostFragment) as? NavHostFragment ?: return
            val navController = navHost.navController
            val actual = navController.currentDestination?.id ?: return
            if (actual != R.id.loginFragment) {
                NotificacionesForegroundService.detener(this)
                cancelarSincronizacionNotificaciones(this)
                val navOptions = NavOptions.Builder()
                    .setPopUpTo(R.id.nav_graph, true)
                    .build()
                navController.navigate(R.id.loginFragment, null, navOptions)
            }
        } catch (_: Exception) {}
    }

    override fun onResume() {
        super.onResume()
        irAlLoginSiNoHaySesion()
        if (SessionManager.haySesion) {
            if (SessionManager.recibeNotificaciones) {
                NotificacionesForegroundService.iniciar(this)
                programarSincronizacionNotificaciones(this)
                lifecycleScope.launch {
                    NotificacionesRepository.sincronizar(this@MainActivity)
                }
            }
            verificarYPedirPermisoNotificaciones()
        }
    }

    override fun onStop() {
        super.onStop()
        if (SessionManager.haySesion && SessionManager.recibeNotificaciones) {
            try {
                val request = OneTimeWorkRequestBuilder<SincronizarNotificacionesWorker>().build()
                WorkManager.getInstance(this).enqueue(request)
                if (BuildConfig.DEBUG) Log.i("GeoComSync", "OneTimeWork de sincronización en segundo plano encolado en onStop")
            } catch (e: Exception) {
                Log.w("GeoComSync", "Error al encolar OneTimeWork en onStop", e)
            }
        }
    }

    fun solicitarPermisoNotificaciones() {
        yaPidioPermisoEnEsteArranque = false
        verificarYPedirPermisoNotificaciones()
    }

    private fun verificarYPedirPermisoNotificaciones() {
        if (!SessionManager.haySesion) return
        if (yaPidioPermisoEnEsteArranque) return

        val areNotifEnabled = NotificationManagerCompat.from(this).areNotificationsEnabled()
        val channelIsNone = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            val channel = nm.getNotificationChannel(Notificador.CHANNEL_EVENTOS)
            channel != null && channel.importance == NotificationManager.IMPORTANCE_NONE
        } else false

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED

            if (!granted) {
                yaPidioPermisoEnEsteArranque = true
                val rationale = ActivityCompat.shouldShowRequestPermissionRationale(this, Manifest.permission.POST_NOTIFICATIONS)
                if (rationale) {
                    MaterialAlertDialogBuilder(this)
                        .setTitle(getString(R.string.notif_permiso_titulo))
                        .setMessage(getString(R.string.notif_permiso_mensaje))
                        .setPositiveButton(getString(R.string.notif_permiso_continuar)) { _, _ ->
                            lanzadorPermisoNotificaciones.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        .setNegativeButton(getString(R.string.notif_permiso_ahora_no), null)
                        .show()
                } else {
                    lanzadorPermisoNotificaciones.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            } else if (!areNotifEnabled || channelIsNone) {
                yaPidioPermisoEnEsteArranque = true
                mostrarDialogoAjustesNotificaciones(channelIsNone)
            }
        } else {
            if (!areNotifEnabled || channelIsNone) {
                yaPidioPermisoEnEsteArranque = true
                mostrarDialogoAjustesNotificaciones(channelIsNone)
            }
        }
    }

    private fun comprobarPermisosYCanales() {
        val areNotifEnabled = NotificationManagerCompat.from(this).areNotificationsEnabled()
        val channelIsNone = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            val channel = nm.getNotificationChannel(Notificador.CHANNEL_EVENTOS)
            channel != null && channel.importance == NotificationManager.IMPORTANCE_NONE
        } else false

        val granted = if (Build.VERSION.SDK_INT >= 33) {
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else true

        if (!granted || !areNotifEnabled || channelIsNone) {
            mostrarDialogoAjustesNotificaciones(channelIsNone)
        } else {
            if (SessionManager.recibeNotificaciones) {
                NotificacionesForegroundService.iniciar(this)
                programarSincronizacionNotificaciones(this)
            }
        }
    }

    @SuppressLint("InlinedApi")
    private fun mostrarDialogoAjustesNotificaciones(canalBloqueado: Boolean) {
        val builder = MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.notif_bloqueado_titulo))
            .setMessage(getString(R.string.notif_bloqueado_mensaje))
            .setPositiveButton(getString(R.string.notif_abrir_ajustes)) { _, _ ->
                try {
                    val intent = if (canalBloqueado && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
                            putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                            putExtra(Settings.EXTRA_CHANNEL_ID, Notificador.CHANNEL_EVENTOS)
                        }
                    } else {
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                            putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                        }
                    }
                    startActivity(intent)
                } catch (_: Exception) {
                    try {
                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = "package:$packageName".toUri()
                        }
                        startActivity(intent)
                    } catch (_: Exception) {}
                }
            }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setNeutralButton(getString(R.string.notif_quitar_restriccion)) { _, _ ->
                try {
                    val intent = Intent("android.settings.AUTO_REVOKE_PERMISSIONS_SETTINGS").apply {
                        data = "package:$packageName".toUri()
                    }
                    startActivity(intent)
                } catch (_: Exception) {
                    try {
                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = "package:$packageName".toUri()
                        }
                        startActivity(intent)
                    } catch (_: Exception) {}
                }
            }
        }

        builder.setNegativeButton(getString(R.string.notif_permiso_ahora_no), null)
            .show()
    }

    private fun verificarBateriaOptimizada() {
        if (!SessionManager.haySesion || !SessionManager.recibeNotificaciones) return
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        if (!pm.isIgnoringBatteryOptimizations(packageName)) {
            val prefs = getSharedPreferences("geocom_prefs", MODE_PRIVATE)
            val ultimoPrompt = prefs.getLong("ultimo_prompt_bateria", 0L)
            val ahora = System.currentTimeMillis()
            val sieteDias = 7L * 24 * 3600 * 1000L

            if (ahora - ultimoPrompt > sieteDias) {
                prefs.edit { putLong("ultimo_prompt_bateria", ahora) }
                MaterialAlertDialogBuilder(this)
                    .setTitle(getString(R.string.optimizacion_bateria_titulo))
                    .setMessage(getString(R.string.optimizacion_bateria_mensaje))
                    .setPositiveButton(getString(R.string.permitir)) { _, _ ->
                        try {
                            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                data = "package:$packageName".toUri()
                            }
                            startActivity(intent)
                        } catch (_: Exception) {
                            try {
                                val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                startActivity(intent)
                            } catch (_: Exception) {}
                        }
                    }
                    .setNegativeButton(getString(R.string.ahora_no), null)
                    .show()
            }
        }
    }
}
