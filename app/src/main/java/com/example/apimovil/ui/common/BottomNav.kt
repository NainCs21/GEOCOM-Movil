package com.example.apimovil.ui.common

import android.os.Bundle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavOptions
import com.example.apimovil.R
import com.example.apimovil.data.notificaciones.NotificacionesStore
import com.google.android.material.bottomnavigation.BottomNavigationView
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/**
 * Conecta la barra inferior de Administrador/Supervisor con el NavController,
 * marcando como seleccionado el destino en el que ya estamos (para que no
 * se recargue la misma pantalla al tocar su propio ícono) y navegando con
 * popUpTo al destino raíz de esa pestaña para no apilar pantallas repetidas.
 */
fun BottomNavigationView.configurarNavegacionAdmin(nav: NavController, destinoActual: Int) {
    isSaveEnabled = false
    menu.findItem(destinoActualAItemAdmin(destinoActual))?.isChecked = true

    val irA: (Int) -> Unit = { itemId ->
        val destino = when (itemId) {
            R.id.nav_inicio -> R.id.homeAdminFragment
            R.id.nav_solicitudes -> R.id.solicitudesPendientesFragment
            R.id.nav_ordenes -> R.id.ordenesAdminFragment
            R.id.nav_reportes -> R.id.reportesFragment
            R.id.nav_mas -> R.id.masFragment
            else -> null
        }
        if (destino != null && destino != destinoActual) {
            // launchSingleTop: al volver a Inicio se reutiliza el que ya está en la pila.
            // Sin esto quedaban dos Inicio y Atrás mostraba otra vez la misma pantalla.
            val opciones = NavOptions.Builder()
                .setPopUpTo(R.id.homeAdminFragment, false)
                .setLaunchSingleTop(true)
                .build()
            nav.navegarSeguro(destino, null, opciones)
        }
    }
    setOnItemSelectedListener { item ->
        irA(item.itemId)
        true
    }
    // En pantallas internas (por ejemplo el detalle de un reporte) la pestaña ya aparece marcada:
    // tocarla otra vez también debe llevar a su pantalla principal
    setOnItemReselectedListener { item -> irA(item.itemId) }
}

private fun destinoActualAItemAdmin(destino: Int): Int = when (destino) {
    R.id.homeAdminFragment -> R.id.nav_inicio
    R.id.solicitudesPendientesFragment -> R.id.nav_solicitudes
    R.id.ordenesAdminFragment -> R.id.nav_ordenes
    R.id.reportesFragment, R.id.reporteDetalleFragment -> R.id.nav_reportes
    else -> R.id.nav_mas
}

/** Igual que la de arriba, para la barra de Supervisor (destinos distintos). */
fun BottomNavigationView.configurarNavegacionSupervisor(nav: NavController, destinoActual: Int) {
    isSaveEnabled = false
    menu.findItem(destinoActualAItemSupervisor(destinoActual))?.isChecked = true

    val irA: (Int) -> Unit = { itemId ->
        val destino = when (itemId) {
            R.id.nav_inicio -> R.id.homeAdminFragment
            R.id.nav_ordenes -> R.id.ordenesAdminFragment
            R.id.nav_avisos -> R.id.notificacionesFragment
            R.id.nav_reportes -> R.id.reportesFragment
            R.id.nav_perfil -> R.id.perfilAdminFragment
            else -> null
        }
        if (destino != null && destino != destinoActual) {
            // launchSingleTop: al volver a Inicio se reutiliza el que ya está en la pila.
            // Sin esto quedaban dos Inicio y Atrás mostraba otra vez la misma pantalla.
            val opciones = NavOptions.Builder()
                .setPopUpTo(R.id.homeAdminFragment, false)
                .setLaunchSingleTop(true)
                .build()
            nav.navegarSeguro(destino, null, opciones)
        }
    }
    setOnItemSelectedListener { item ->
        irA(item.itemId)
        true
    }
    // En pantallas internas (por ejemplo el detalle de un reporte) la pestaña ya aparece marcada:
    // tocarla otra vez también debe llevar a su pantalla principal
    setOnItemReselectedListener { item -> irA(item.itemId) }
}

// Solicitudes y Catálogos se abren desde el inicio del supervisor: se marca Inicio, no Perfil
private fun destinoActualAItemSupervisor(destino: Int): Int = when (destino) {
    R.id.ordenesAdminFragment -> R.id.nav_ordenes
    R.id.notificacionesFragment -> R.id.nav_avisos
    R.id.reportesFragment, R.id.reporteDetalleFragment -> R.id.nav_reportes
    R.id.perfilAdminFragment, R.id.masFragment -> R.id.nav_perfil
    else -> R.id.nav_inicio
}

fun BottomNavigationView.configurarNavegacionConductor(
    nav: NavController,
    destinoActual: Int
) {
    isSaveEnabled = false
    menu.findItem(destinoActualAItemConductor(destinoActual))?.isChecked = true

    setOnItemSelectedListener { item ->
        when (item.itemId) {
            R.id.nav_conductor_inicio -> {
                if (destinoActual != R.id.homeConductorFragment) {
                    val opciones = NavOptions.Builder().setPopUpTo(R.id.homeConductorFragment, false).setLaunchSingleTop(true).build()
                    nav.navigate(R.id.homeConductorFragment, null, opciones)
                }
                true
            }
            R.id.nav_conductor_historial -> {
                if (destinoActual != R.id.historialFragment) {
                    val opciones = NavOptions.Builder().setPopUpTo(R.id.homeConductorFragment, false).setLaunchSingleTop(true).build()
                    nav.navigate(R.id.historialFragment, null, opciones)
                }
                true
            }
            R.id.nav_conductor_perfil -> {
                if (destinoActual != R.id.perfilConductorFragment) {
                    val opciones = NavOptions.Builder().setPopUpTo(R.id.homeConductorFragment, false).setLaunchSingleTop(true).build()
                    nav.navigate(R.id.perfilConductorFragment, null, opciones)
                }
                true
            }
            else -> false
        }
    }
}

private fun destinoActualAItemConductor(destino: Int): Int = when (destino) {
    R.id.homeConductorFragment -> R.id.nav_conductor_inicio
    R.id.historialFragment -> R.id.nav_conductor_historial
    R.id.perfilConductorFragment -> R.id.nav_conductor_perfil
    else -> R.id.nav_conductor_inicio
}

fun BottomNavigationView.vincularBadgeAvisos(owner: LifecycleOwner, itemId: Int) {
    owner.lifecycleScope.launch {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            NotificacionesStore.noLeidas.collect { count ->
                try {
                    if (menu.findItem(itemId) != null) {
                        val badge = getOrCreateBadge(itemId)
                        badge.isVisible = count > 0
                        badge.number = count
                    }
                } catch (_: Exception) {}
            }
        }
    }
}

fun BottomNavigationView.vincularBadgeSolicitudes(owner: LifecycleOwner, itemId: Int, countFlow: Flow<Int>) {
    owner.lifecycleScope.launch {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            countFlow.collect { count ->
                try {
                    if (menu.findItem(itemId) != null) {
                        val badge = getOrCreateBadge(itemId)
                        badge.isVisible = count > 0
                        badge.number = count
                    }
                } catch (_: Exception) {}
            }
        }
    }
}

fun NavController.navegarSeguro(destinoId: Int, args: Bundle? = null, opciones: NavOptions? = null) {
    try {
        navigate(destinoId, args, opciones)
    } catch (_: IllegalArgumentException) {}
}
