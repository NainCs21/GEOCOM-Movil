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
                val vistosMap = eventos.associateBy({ it.id }, { it.fechaMillis })
                NotificacionesStore.registrarVistos(vistosMap)

                val limite24h = ahora - (24 * 3600 * 1000L)
                val eventos24h = eventos.filter { it.fechaMillis >= limite24h }
                nuevas = NotificacionesStore.agregarNuevas(eventos24h, leidasDefault = true)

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
                    if (agregadas.isNotEmpty()) {
                        if (agregadas.size > 5) {
                            Notificador.mostrarResumen(context, agregadas.size)
                        } else {
                            for (nueva in agregadas) {
                                if (BuildConfig.DEBUG) {
                                    Log.i("GeoComNotif", "Intentando mostrar notificación para evento ID=${nueva.id}")
                                }
                                val evento = EventoNotificacion(
                                    id = nueva.id,
                                    tipo = nueva.tipo,
                                    titulo = nueva.titulo,
                                    cuerpo = nueva.cuerpo,
                                    fechaMillis = nueva.fechaMillis,
                                    destino = nueva.destino,
                                    ordenId = nueva.ordenId,
                                )
                                Notificador.mostrar(context, evento)
                            }
                        }
                    }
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
}
