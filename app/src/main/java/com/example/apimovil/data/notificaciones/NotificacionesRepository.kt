package com.example.apimovil.data.notificaciones

import android.content.Context
import android.util.Log
import com.example.apimovil.BuildConfig
import com.example.apimovil.data.SessionManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex

object NotificacionesRepository {
    private val fuenteAdmin: FuenteNotificaciones = FuenteDerivada()
    private val fuenteConductor: FuenteNotificaciones = FuenteConductor()
    private val fuente: FuenteNotificaciones get() = if (SessionManager.esConductor) fuenteConductor else fuenteAdmin
    private val mutex = Mutex()

    suspend fun sincronizar(context: Context) {
        if (!SessionManager.haySesion || !SessionManager.recibeNotificaciones) return
        val usuarioId = SessionManager.usuarioId
        if (usuarioId == -1) return

        if (!mutex.tryLock()) {
            return
        }

        try {
            NotificacionesStore.init(context)
            NotificacionesStore.cargarPara(usuarioId)

            val storeActual = NotificacionesStore.notificaciones.value
            val eventos = fuente.obtenerEventos()
            val ahora = System.currentTimeMillis()
            val tieneBaseline = NotificacionesStore.tieneBaseline(usuarioId)

            if (BuildConfig.DEBUG) {
                Log.i("GeoComNotif", "sincronizar: usuarioId=$usuarioId, rol=${SessionManager.rol}, tieneBaseline=$tieneBaseline, totalEventosObtenidos=${eventos.size}")
            }

            var nuevas: List<NotificacionApp> = emptyList()

            if (!tieneBaseline) {
                // El aviso de vencimiento es urgente: si la primera sincronización ocurre
                // dentro de sus últimos cinco minutos, también debe llegar al teléfono.
                val avisosPorVencer = eventos.filter { it.tipo == "orden_por_vencer" }
                val eventosIniciales = eventos.filterNot { it.tipo == "orden_por_vencer" }
                val vistosMap = eventosIniciales.associateBy({ it.id }, { it.fechaMillis })
                NotificacionesStore.registrarVistos(vistosMap)

                val limite24h = ahora - (24 * 3600 * 1000L)
                val eventos24h = eventosIniciales.filter { it.fechaMillis >= limite24h }
                val historicas = NotificacionesStore.agregarNuevas(eventos24h, leidasDefault = true)
                val avisosUrgentes = NotificacionesStore.agregarNuevas(avisosPorVencer, leidasDefault = false)
                if (avisosUrgentes.isNotEmpty()) {
                    NotificacionesStore.registrarVistos(avisosUrgentes.associateBy({ it.id }, { it.fechaMillis }))
                    mostrarNuevas(context, avisosUrgentes)
                }
                nuevas = historicas + avisosUrgentes

                NotificacionesStore.marcarBaseline(usuarioId)
                if (BuildConfig.DEBUG) {
                    Log.i("GeoComNotif", "Baseline recién creada para usuarioId=$usuarioId. Se marcaron ${vistosMap.size} eventos como vistos iniciales.")
                }
            } else {
                val eventosNuevos = eventos.filter { NotificacionesStore.esEventoNuevo(it, ahora) }
                if (BuildConfig.DEBUG) {
                    Log.i("GeoComNotif", "Eventos nuevos detectados: ${eventosNuevos.size}")
                }
                if (eventosNuevos.isNotEmpty()) {
                    val vistosNuevos = eventosNuevos.associateBy({ it.id }, { it.fechaMillis })
                    NotificacionesStore.registrarVistos(vistosNuevos)

                    val agregadas = NotificacionesStore.agregarNuevas(eventosNuevos, leidasDefault = false)
                    nuevas = agregadas
                    mostrarNuevas(context, agregadas)
                }
            }

            if (BuildConfig.DEBUG) {
                Log.i("GeoComSync", "sincronizar completado: eventos=${eventos.size} nuevos=${nuevas.size} baselinePrevio=$tieneBaseline")
            }
        } catch (e: CancellationException) {
            // Si quien llamó ya no existe (pantalla cerrada), se corta aquí sin tragarse la cancelación
            throw e
        } catch (e: Exception) {
            Log.w("GeoComSync", "sincronizar falló", e)
        } finally {
            mutex.unlock()
        }
    }

    private fun mostrarNuevas(context: Context, nuevas: List<NotificacionApp>) {
        if (nuevas.isEmpty()) return
        val avisosUrgentes = nuevas.filter { it.tipo == "orden_por_vencer" }
        val otrasNuevas = nuevas.filterNot { it.tipo == "orden_por_vencer" }

        avisosUrgentes.forEach { nueva ->
            mostrarNotificacion(context, nueva)
        }

        if (otrasNuevas.size > 5) {
            Notificador.mostrarResumen(context, otrasNuevas.size)
            return
        }

        otrasNuevas.forEach { nueva ->
            mostrarNotificacion(context, nueva)
        }
    }

    private fun mostrarNotificacion(context: Context, nueva: NotificacionApp) {
        if (BuildConfig.DEBUG) {
            Log.i("GeoComNotif", "Intentando mostrar notificación para evento ID=${nueva.id}")
        }
        Notificador.mostrar(
            context,
            EventoNotificacion(
                id = nueva.id,
                tipo = nueva.tipo,
                titulo = nueva.titulo,
                cuerpo = nueva.cuerpo,
                fechaMillis = nueva.fechaMillis,
                destino = nueva.destino,
                ordenId = nueva.ordenId,
            ),
        )
    }
}
