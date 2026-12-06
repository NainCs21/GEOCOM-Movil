package com.example.apimovil.ui.admin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.apimovil.data.ApiClient
import com.example.apimovil.data.cargarTodasLasPaginas
import com.example.apimovil.data.models.*
import com.example.apimovil.ui.common.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File

class AdminViewModel : ViewModel() {

    // Solicitudes pendientes de aprobacion
    private val _solicitudesPendientes = MutableStateFlow(UiState<List<Solicitud>>())
    val solicitudesPendientes = _solicitudesPendientes.asStateFlow()

    private var jobSolicitudesPendientes: Job? = null

    // Carga las solicitudes pendientes del servidor
    fun cargarSolicitudesPendientes() {
        jobSolicitudesPendientes?.cancel()
        jobSolicitudesPendientes = viewModelScope.launch {
            _solicitudesPendientes.value = UiState(loading = true, data = _solicitudesPendientes.value.data)
            try {
                // La API devuelve TODAS las solicitudes (de 15 en 15, las más nuevas primero): con solo la primera página, una pendiente más vieja que las 15 últimas no aparecía nunca.
                val todas = cargarTodasLasPaginas { pagina -> ApiClient.api.listarSolicitudes(page = pagina) }
                _solicitudesPendientes.value = UiState(data = todas.filter { it.estado == "pendiente" })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _solicitudesPendientes.value = UiState(error = mensajeDeError(e))
            }
        }
    }

    private val _rechazoSolicitud = MutableStateFlow(UiState<Boolean>())
    val rechazoSolicitud = _rechazoSolicitud.asStateFlow()

    // Se llama después de mostrar el resultado para que el aviso no se repita al volver a la pantalla
    fun limpiarRechazo() {
        _rechazoSolicitud.value = UiState()
    }

    // Rechaza una solicitud de combustible
    fun rechazarSolicitud(id: Int) {
        if (_rechazoSolicitud.value.loading) return
        _rechazoSolicitud.value = UiState(loading = true)
        viewModelScope.launch {
            try {
                ApiClient.api.rechazarSolicitud(id)
                _rechazoSolicitud.value = UiState(data = true)
                cargarSolicitudesPendientes()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _rechazoSolicitud.value = UiState(error = mensajeDeError(e))
            }
        }
    }

    // Asignacion de monto y creacion de la orden
    private val _asignacion = MutableStateFlow(UiState<Boolean>())
    val asignacion = _asignacion.asStateFlow()

    // Asigna el monto a una solicitud y genera la orden
    fun asignarOrden(
        solicitudId: Int,
        gasolineraId: Int,
        horasVigencia: Int,
        detalles: List<DetalleLineaRequest>
    ) {
        if (_asignacion.value.loading) return
        _asignacion.value = UiState(loading = true)
        viewModelScope.launch {
            try {
                ApiClient.api.crearOrden(
                    AsignarOrdenRequest(solicitudId, gasolineraId, horasVigencia, detalles)
                )
                _asignacion.value = UiState(data = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _asignacion.value = UiState(error = mensajeDeError(e))
            }
        }
    }

    // Corrige una orden pendiente (PUT ordenes/{id}). Comparte estado con asignarOrden.
    fun editarOrden(ordenId: Int, body: EditarOrdenRequest) {
        if (_asignacion.value.loading) return
        _asignacion.value = UiState(loading = true)
        viewModelScope.launch {
            try {
                ApiClient.api.editarOrden(ordenId, body)
                _asignacion.value = UiState(data = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _asignacion.value = UiState(error = mensajeDeError(e))
            }
        }
    }

    // Verificación de contraseña de administrador
    private val _verificacion = MutableStateFlow(UiState<Boolean>())
    val verificacion = _verificacion.asStateFlow()

    fun verificarContrasena(contrasena: String, alExito: () -> Unit) {
        if (_verificacion.value.loading) return
        _verificacion.value = UiState(loading = true)
        viewModelScope.launch {
            try {
                val respuesta = ApiClient.api.verificarContrasena(VerificarContrasenaRequest(contrasena))
                if (respuesta.permitido) {
                    _verificacion.value = UiState(data = true)
                    alExito()
                } else {
                    _verificacion.value = UiState(error = respuesta.mensaje ?: "Contraseña incorrecta.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val interp = interpretarError(e)
                _verificacion.value = UiState(error = interp.mensaje, camposError = interp.camposError)
            }
        }
    }

    fun limpiarVerificacion() {
        _verificacion.value = UiState()
    }

    // Consulta general de ordenes
    private val _ordenes = MutableStateFlow(UiState<List<Orden>>())
    val ordenes = _ordenes.asStateFlow()

    private var jobOrdenes: Job? = null

    // Carga las ordenes con filtro opcional por estado, conductor, gasolinera o rango de fechas
    fun cargarOrdenes(
        estado: String? = null,
        conductorId: Int? = null,
        gasolineraId: Int? = null,
        desde: String? = null,
        hasta: String? = null
    ) {
        jobOrdenes?.cancel()
        jobOrdenes = viewModelScope.launch {
            _ordenes.value = UiState(loading = true, data = _ordenes.value.data)
            try {
                // La API pagina de 15 en 15: se recorren las páginas y la lista se va
                // pintando con lo que ya llegó mientras se cargan las demás
                val lista = cargarTodasLasPaginas<Orden>(
                    alRecibirPagina = { parcial -> _ordenes.value = UiState(loading = true, data = parcial) }
                ) { pagina ->
                    ApiClient.api.listarOrdenes(estado = estado, conductorId = conductorId, gasolineraId = gasolineraId, desde = desde, hasta = hasta, page = pagina)
                }
                _ordenes.value = UiState(data = lista)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ordenes.value = UiState(error = mensajeDeError(e))
            }
        }
    }

    private val _conteosOrdenes = MutableStateFlow(UiState<Triple<Int, Int, Int>>())
    val conteosOrdenes = _conteosOrdenes.asStateFlow()

    private var jobConteosOrdenes: Job? = null

    fun cargarConteosOrdenes() {
        jobConteosOrdenes?.cancel()
        jobConteosOrdenes = viewModelScope.launch {
            _conteosOrdenes.value = UiState(loading = true, data = _conteosOrdenes.value.data)
            try {
                val resAbiertas = ApiClient.api.listarOrdenes(estado = "abierta,abierta_tarde")
                val resCompletadas = ApiClient.api.listarOrdenes(estado = "completada,completada_tarde")
                val resVencidas = ApiClient.api.listarOrdenes(estado = "vencida")

                val totalAbiertas = resAbiertas.total ?: resAbiertas.data.size
                val totalCompletadas = resCompletadas.total ?: resCompletadas.data.size
                val totalVencidas = resVencidas.total ?: resVencidas.data.size

                _conteosOrdenes.value = UiState(data = Triple(totalAbiertas, totalCompletadas, totalVencidas))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _conteosOrdenes.value = UiState(error = mensajeDeError(e))
            }
        }
    }

    // Rehabilita una orden vencida
    private val _rehabilitacion = MutableStateFlow(UiState<Boolean>())
    val rehabilitacion = _rehabilitacion.asStateFlow()

    fun rehabilitarOrden(ordenId: Int, horas: Int, onSuccess: () -> Unit) {
        if (_rehabilitacion.value.loading) return
        _rehabilitacion.value = UiState(loading = true)
        viewModelScope.launch {
            try {
                ApiClient.api.rehabilitarOrden(ordenId, RehabilitarOrdenRequest(horas))
                _rehabilitacion.value = UiState(data = true)
                onSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _rehabilitacion.value = UiState(error = mensajeDeError(e))
            }
        }
    }

    fun limpiarRehabilitacion() {
        _rehabilitacion.value = UiState()
    }

    // Estimacion de combustible
    private val _estimacionVehiculo = MutableStateFlow(UiState<EstimacionCombustible>())
    val estimacionVehiculo = _estimacionVehiculo.asStateFlow()

    private var jobEstimarVehiculo: Job? = null
    private var jobEstimarMgp: Job? = null

    fun estimarVehiculo(monto: Double, vehiculoId: Int) {
        if (monto <= 0) {
            jobEstimarVehiculo?.cancel()
            _estimacionVehiculo.value = UiState()
            return
        }
        jobEstimarVehiculo?.cancel()
        jobEstimarVehiculo = viewModelScope.launch {
            _estimacionVehiculo.value = UiState(loading = true)
            try {
                delay(400)
                val res = ApiClient.api.estimarCombustible(EstimacionRequest(monto = monto, vehiculo_id = vehiculoId))
                _estimacionVehiculo.value = UiState(data = res)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _estimacionVehiculo.value = UiState(error = mensajeDeError(e))
            }
        }
    }

    private val _estimacionMgp = MutableStateFlow(UiState<EstimacionCombustible>())
    val estimacionMgp = _estimacionMgp.asStateFlow()

    fun estimarMgp(monto: Double) {
        if (monto <= 0) {
            jobEstimarMgp?.cancel()
            _estimacionMgp.value = UiState()
            return
        }
        jobEstimarMgp?.cancel()
        jobEstimarMgp = viewModelScope.launch {
            _estimacionMgp.value = UiState(loading = true)
            try {
                delay(400)
                val res = ApiClient.api.estimarCombustible(EstimacionRequest(monto = monto, tipo_combustible = "gasolina"))
                _estimacionMgp.value = UiState(data = res)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _estimacionMgp.value = UiState(error = mensajeDeError(e))
            }
        }
    }

    // Catalogos de conductores, vehiculos, gasolineras y usuarios
    private val _conductores = MutableStateFlow(UiState<List<Conductor>>())
    val conductores = _conductores.asStateFlow()

    private var jobConductores: Job? = null
    private var jobUsuarios: Job? = null
    private var jobVehiculos: Job? = null
    private var jobGasolineras: Job? = null

    fun cargarConductores() {
        jobConductores?.cancel()
        jobConductores = viewModelScope.launch {
            _conductores.value = UiState(loading = true, data = _conductores.value.data)
            try {
                val lista = cargarTodasLasPaginas { pagina -> ApiClient.api.listarConductores(page = pagina) }
                _conductores.value = UiState(data = lista)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _conductores.value = UiState(error = mensajeDeError(e))
            }
        }
    }

    private val _usuarios = MutableStateFlow(UiState<List<UsuarioSistema>>())
    val usuarios = _usuarios.asStateFlow()

    fun cargarUsuarios() {
        jobUsuarios?.cancel()
        jobUsuarios = viewModelScope.launch {
            _usuarios.value = UiState(loading = true, data = _usuarios.value.data)
            try {
                val listaTotal = mutableListOf<UsuarioSistema>()
                for (rol in listOf("admin", "contabilidad")) {
                    listaTotal += cargarTodasLasPaginas { pagina -> ApiClient.api.listarUsuarios(rol = rol, page = pagina) }
                }
                val ordenados = listaTotal.sortedBy { it.nombre.lowercase() }
                _usuarios.value = UiState(data = ordenados)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _usuarios.value = UiState(error = mensajeDeError(e))
            }
        }
    }

    private val _vehiculos = MutableStateFlow(UiState<List<Vehiculo>>())
    val vehiculos = _vehiculos.asStateFlow()

    fun cargarVehiculos() {
        jobVehiculos?.cancel()
        jobVehiculos = viewModelScope.launch {
            _vehiculos.value = UiState(loading = true, data = _vehiculos.value.data)
            try {
                // estado=todos pide también los desactivados (para poder reactivarlos)
                val lista = cargarTodasLasPaginas { pagina -> ApiClient.api.listarVehiculos(estado = "todos", page = pagina) }
                _vehiculos.value = UiState(data = lista)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _vehiculos.value = UiState(error = mensajeDeError(e))
            }
        }
    }

    private val _gasolineras = MutableStateFlow(UiState<List<Gasolinera>>())
    val gasolineras = _gasolineras.asStateFlow()

    fun cargarGasolineras() {
        jobGasolineras?.cancel()
        jobGasolineras = viewModelScope.launch {
            _gasolineras.value = UiState(loading = true, data = _gasolineras.value.data)
            try {
                val lista = cargarTodasLasPaginas { pagina -> ApiClient.api.listarGasolineras(page = pagina) }
                _gasolineras.value = UiState(data = lista)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _gasolineras.value = UiState(error = mensajeDeError(e))
            }
        }
    }

    // Reportes de consumo
    var reportePorConductor: Boolean = true
    var periodoSeleccionadoEtiqueta: String = "Este mes"
    var desdePeriodo: String? = obtenerInicioMesString()
    var hastaPeriodo: String? = obtenerFechaActualString()

    var conductorFiltroId: Int? = null
    var conductorFiltroNombre: String? = null
    var gasolineraFiltroId: Int? = null
    var gasolineraFiltroNombre: String? = null

    private val _reporteConductor = MutableStateFlow(UiState<List<ReporteConductor>>())
    val reporteConductor = _reporteConductor.asStateFlow()

    private val _reporteGasolinera = MutableStateFlow(UiState<List<ReporteGasolinera>>())
    val reporteGasolinera = _reporteGasolinera.asStateFlow()

    private val _reporteResumen = MutableStateFlow(UiState<ReporteResumenResp>())
    val reporteResumen = _reporteResumen.asStateFlow()

    private val _detalleConductor = MutableStateFlow(UiState<ReporteConductorDetalleResp>())
    val detalleConductor = _detalleConductor.asStateFlow()

    private val _detalleGasolinera = MutableStateFlow(UiState<ReporteGasolineraDetalleResp>())
    val detalleGasolinera = _detalleGasolinera.asStateFlow()

    private val _conductoresSinFiltro = MutableStateFlow<List<ReporteConductor>>(emptyList())
    val conductoresSinFiltro = _conductoresSinFiltro.asStateFlow()

    private val _gasolinerasSinFiltro = MutableStateFlow<List<ReporteGasolinera>>(emptyList())
    val gasolinerasSinFiltro = _gasolinerasSinFiltro.asStateFlow()

    private fun resolverFechas(desde: String?, hasta: String?): Pair<String?, String?> {
        desdePeriodo = desde
        hastaPeriodo = hasta
        return Pair(desde, hasta)
    }

    private var jobListasSinFiltro: Job? = null
    private var jobReporteConductor: Job? = null
    private var jobReporteGasolinera: Job? = null
    private var jobReporteResumen: Job? = null
    private var jobDetalleConductor: Job? = null
    private var jobDetalleGasolinera: Job? = null

    fun cargarListasSinFiltro(desde: String? = desdePeriodo, hasta: String? = hastaPeriodo) {
        val (d, h) = resolverFechas(desde, hasta)
        jobListasSinFiltro?.cancel()
        jobListasSinFiltro = viewModelScope.launch {
            try {
                _conductoresSinFiltro.value = ApiClient.api.reportePorConductor(d, h, null)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {}
            try {
                _gasolinerasSinFiltro.value = ApiClient.api.reportePorGasolinera(d, h, null)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {}
        }
    }

    fun cargarReportePorConductor(desde: String? = desdePeriodo, hasta: String? = hastaPeriodo) {
        val (d, h) = resolverFechas(desde, hasta)
        jobReporteConductor?.cancel()
        jobReporteConductor = viewModelScope.launch {
            _reporteConductor.value = UiState(loading = true, data = _reporteConductor.value.data)
            try {
                val lista = ApiClient.api.reportePorConductor(d, h, conductorFiltroId)
                _reporteConductor.value = UiState(data = lista)
                if (conductorFiltroId == null) {
                    _conductoresSinFiltro.value = lista
                } else if (_conductoresSinFiltro.value.isEmpty()) {
                    _conductoresSinFiltro.value = ApiClient.api.reportePorConductor(d, h, null)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _reporteConductor.value = UiState(error = mensajeDeError(e))
            }
        }
    }

    fun cargarReportePorGasolinera(desde: String? = desdePeriodo, hasta: String? = hastaPeriodo) {
        val (d, h) = resolverFechas(desde, hasta)
        jobReporteGasolinera?.cancel()
        jobReporteGasolinera = viewModelScope.launch {
            _reporteGasolinera.value = UiState(loading = true, data = _reporteGasolinera.value.data)
            try {
                val lista = ApiClient.api.reportePorGasolinera(d, h, gasolineraFiltroId)
                _reporteGasolinera.value = UiState(data = lista)
                if (gasolineraFiltroId == null) {
                    _gasolinerasSinFiltro.value = lista
                } else if (_gasolinerasSinFiltro.value.isEmpty()) {
                    _gasolinerasSinFiltro.value = ApiClient.api.reportePorGasolinera(d, h, null)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _reporteGasolinera.value = UiState(error = mensajeDeError(e))
            }
        }
    }

    fun cargarReporteResumen(desde: String? = desdePeriodo, hasta: String? = hastaPeriodo, porConductor: Boolean) {
        val (d, h) = resolverFechas(desde, hasta)
        jobReporteResumen?.cancel()
        jobReporteResumen = viewModelScope.launch {
            _reporteResumen.value = UiState(loading = true, data = _reporteResumen.value.data)
            try {
                _reporteResumen.value = UiState(
                    data = ApiClient.api.reporteResumen(
                        desde = d,
                        hasta = h,
                        conductorId = if (porConductor) conductorFiltroId else null,
                        gasolineraId = if (!porConductor) gasolineraFiltroId else null
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _reporteResumen.value = UiState(error = mensajeDeError(e))
            }
        }
    }

    fun cargarDetalleConductor(id: Int, desde: String? = desdePeriodo, hasta: String? = hastaPeriodo) {
        val (d, h) = resolverFechas(desde, hasta)
        jobDetalleConductor?.cancel()
        jobDetalleConductor = viewModelScope.launch {
            _detalleConductor.value = UiState(loading = true, data = _detalleConductor.value.data)
            try {
                _detalleConductor.value = UiState(data = ApiClient.api.reporteDetalleConductor(id, d, h))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _detalleConductor.value = UiState(error = mensajeDeError(e))
            }
        }
    }

    fun cargarDetalleGasolinera(id: Int, desde: String? = desdePeriodo, hasta: String? = hastaPeriodo) {
        val (d, h) = resolverFechas(desde, hasta)
        jobDetalleGasolinera?.cancel()
        jobDetalleGasolinera = viewModelScope.launch {
            _detalleGasolinera.value = UiState(loading = true, data = _detalleGasolinera.value.data)
            try {
                _detalleGasolinera.value = UiState(data = ApiClient.api.reporteDetalleGasolinera(id, d, h))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _detalleGasolinera.value = UiState(error = mensajeDeError(e))
            }
        }
    }

    private val _precios = MutableStateFlow(UiState<List<PrecioCombustible>>())
    val precios = _precios.asStateFlow()

    fun cargarPrecios() {
        viewModelScope.launch {
            _precios.value = UiState(loading = true)
            try {
                val lista = ApiClient.api.preciosCombustible("san_pedro_sula")
                _precios.value = UiState(data = lista)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _precios.value = UiState(error = mensajeDeError(e))
            }
        }
    }

    private val _historialPrecios = MutableStateFlow(UiState<HistorialPrecios>())
    val historialPrecios = _historialPrecios.asStateFlow()

    fun cargarHistorialPrecios() {
        viewModelScope.launch {
            _historialPrecios.value = UiState(loading = true)
            try {
                val hp = ApiClient.api.historialPrecios(12)
                _historialPrecios.value = UiState(data = hp)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _historialPrecios.value = UiState(error = mensajeDeError(e))
            }
        }
    }

    // Gestion de catalogos (crear, editar, eliminar, reactivar)
    var ultimoTipoAccion: String = "exito" // "exito" o "reactivado"
    var avisoFotoVehiculo: String? = null
    private val _accionCatalogo = MutableStateFlow(UiState<Boolean>())
    val accionCatalogo = _accionCatalogo.asStateFlow()

    fun limpiarAccionCatalogo() {
        _accionCatalogo.value = UiState()
    }

    private suspend fun procesarFotoVehiculo(id: Int, fotoOriginal: File?, quitarFoto: Boolean) {
        var fotoComprimida: File? = null
        try {
            if (fotoOriginal != null && fotoOriginal.exists()) {
                fotoComprimida = withContext(Dispatchers.IO) {
                    comprimirFoto(fotoOriginal, fotoOriginal.parentFile)
                }
                val requestFile = fotoComprimida.asRequestBody("image/jpeg".toMediaType())
                val body = MultipartBody.Part.createFormData("foto", "vehiculo.jpg", requestFile)
                ApiClient.api.subirFotoVehiculo(id, body)
            } else if (quitarFoto) {
                ApiClient.api.quitarFotoVehiculo(id)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            avisoFotoVehiculo = mensajeDeError(e)
        } finally {
            try {
                fotoOriginal?.delete()
            } catch (_: Exception) {}
            try {
                fotoComprimida?.delete()
            } catch (_: Exception) {}
        }
    }

    fun crearConductor(datos: Map<String, Any?>) {
        if (_accionCatalogo.value.loading) return
        _accionCatalogo.value = UiState(loading = true)
        ultimoTipoAccion = "exito"
        viewModelScope.launch {
            try {
                ApiClient.api.crearConductor(datos)
                _accionCatalogo.value = UiState(data = true)
                cargarConductores()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val interp = interpretarError(e)
                _accionCatalogo.value = UiState(error = interp.mensaje, camposError = interp.camposError)
            }
        }
    }

    fun crearUsuario(datos: Map<String, Any?>) {
        if (_accionCatalogo.value.loading) return
        _accionCatalogo.value = UiState(loading = true)
        ultimoTipoAccion = "exito"
        viewModelScope.launch {
            try {
                ApiClient.api.crearUsuario(datos)
                _accionCatalogo.value = UiState(data = true)
                cargarUsuarios()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val interp = interpretarError(e)
                _accionCatalogo.value = UiState(error = interp.mensaje, camposError = interp.camposError)
            }
        }
    }

    // La API exige la contraseña del administrador que hace el cambio (contrasena_admin)
    fun cambiarContrasenaUsuario(id: Int, contrasena: String, contrasenaAdmin: String) {
        if (_accionCatalogo.value.loading) return
        _accionCatalogo.value = UiState(loading = true)
        ultimoTipoAccion = "contrasena"
        viewModelScope.launch {
            try {
                ApiClient.api.cambiarContrasenaUsuario(id, mapOf("contrasena" to contrasena, "contrasena_admin" to contrasenaAdmin))
                _accionCatalogo.value = UiState(data = true)
                cargarUsuarios()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val interp = interpretarError(e)
                _accionCatalogo.value = UiState(error = interp.mensaje, camposError = interp.camposError)
            }
        }
    }

    // Activa o desactiva la cuenta de un administrador o supervisor (PUT usuarios/{id}/estado)
    fun cambiarEstadoUsuario(id: Int, activo: Boolean, contrasenaAdmin: String) {
        if (_accionCatalogo.value.loading) return
        _accionCatalogo.value = UiState(loading = true)
        ultimoTipoAccion = if (activo) "usuario_reactivado" else "usuario_desactivado"
        viewModelScope.launch {
            try {
                ApiClient.api.cambiarEstadoUsuario(id, mapOf("activo" to activo, "contrasena_admin" to contrasenaAdmin))
                _accionCatalogo.value = UiState(data = true)
                cargarUsuarios()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val interp = interpretarError(e)
                _accionCatalogo.value = UiState(error = interp.mensaje, camposError = interp.camposError)
            }
        }
    }

    fun crearVehiculo(datos: Map<String, Any?>, fotoOriginal: File? = null) {
        if (_accionCatalogo.value.loading) return
        _accionCatalogo.value = UiState(loading = true)
        ultimoTipoAccion = "exito"
        avisoFotoVehiculo = null
        viewModelScope.launch {
            try {
                val veh = ApiClient.api.crearVehiculo(datos)
                if (fotoOriginal != null && fotoOriginal.exists()) {
                    procesarFotoVehiculo(veh.id, fotoOriginal, false)
                }
                _accionCatalogo.value = UiState(data = true)
                cargarVehiculos()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val interp = interpretarError(e)
                _accionCatalogo.value = UiState(error = interp.mensaje, camposError = interp.camposError)
            }
        }
    }

    fun crearGasolinera(datos: Map<String, Any?>) {
        if (_accionCatalogo.value.loading) return
        _accionCatalogo.value = UiState(loading = true)
        ultimoTipoAccion = "exito"
        viewModelScope.launch {
            try {
                ApiClient.api.crearGasolinera(datos)
                _accionCatalogo.value = UiState(data = true)
                cargarGasolineras()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val interp = interpretarError(e)
                _accionCatalogo.value = UiState(error = interp.mensaje, camposError = interp.camposError)
            }
        }
    }

    fun desactivarConductor(id: Int) {
        if (_accionCatalogo.value.loading) return
        _accionCatalogo.value = UiState(loading = true)
        ultimoTipoAccion = "exito"
        viewModelScope.launch {
            try {
                ApiClient.api.desactivarConductor(id)
                _accionCatalogo.value = UiState(data = true)
                cargarConductores()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val interp = interpretarError(e)
                _accionCatalogo.value = UiState(error = interp.mensaje, camposError = interp.camposError)
            }
        }
    }

    fun desactivarVehiculo(id: Int) {
        if (_accionCatalogo.value.loading) return
        _accionCatalogo.value = UiState(loading = true)
        ultimoTipoAccion = "exito"
        viewModelScope.launch {
            try {
                ApiClient.api.desactivarVehiculo(id)
                _accionCatalogo.value = UiState(data = true)
                cargarVehiculos()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val interp = interpretarError(e)
                _accionCatalogo.value = UiState(error = interp.mensaje, camposError = interp.camposError)
            }
        }
    }

    fun desactivarGasolinera(id: Int) {
        if (_accionCatalogo.value.loading) return
        _accionCatalogo.value = UiState(loading = true)
        ultimoTipoAccion = "exito"
        viewModelScope.launch {
            try {
                ApiClient.api.desactivarGasolinera(id)
                _accionCatalogo.value = UiState(data = true)
                cargarGasolineras()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val interp = interpretarError(e)
                _accionCatalogo.value = UiState(error = interp.mensaje, camposError = interp.camposError)
            }
        }
    }

    fun editarConductor(id: Int, datos: Map<String, Any?>) {
        if (_accionCatalogo.value.loading) return
        _accionCatalogo.value = UiState(loading = true)
        ultimoTipoAccion = "exito"
        viewModelScope.launch {
            try {
                ApiClient.api.editarConductor(id, datos)
                _accionCatalogo.value = UiState(data = true)
                cargarConductores()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val interp = interpretarError(e)
                _accionCatalogo.value = UiState(error = interp.mensaje, camposError = interp.camposError)
            }
        }
    }

    fun editarVehiculo(id: Int, datos: Map<String, Any?>, fotoOriginal: File? = null, quitarFoto: Boolean = false) {
        if (_accionCatalogo.value.loading) return
        _accionCatalogo.value = UiState(loading = true)
        ultimoTipoAccion = "exito"
        avisoFotoVehiculo = null
        viewModelScope.launch {
            try {
                val veh = ApiClient.api.editarVehiculo(id, datos)
                if ((fotoOriginal != null && fotoOriginal.exists()) || quitarFoto) {
                    procesarFotoVehiculo(veh.id, fotoOriginal, quitarFoto)
                }
                _accionCatalogo.value = UiState(data = true)
                cargarVehiculos()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val interp = interpretarError(e)
                _accionCatalogo.value = UiState(error = interp.mensaje, camposError = interp.camposError)
            }
        }
    }

    fun editarGasolinera(id: Int, datos: Map<String, Any?>) {
        if (_accionCatalogo.value.loading) return
        _accionCatalogo.value = UiState(loading = true)
        ultimoTipoAccion = "exito"
        viewModelScope.launch {
            try {
                ApiClient.api.editarGasolinera(id, datos)
                _accionCatalogo.value = UiState(data = true)
                cargarGasolineras()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val interp = interpretarError(e)
                _accionCatalogo.value = UiState(error = interp.mensaje, camposError = interp.camposError)
            }
        }
    }

    fun reactivarConductor(id: Int) {
        if (_accionCatalogo.value.loading) return
        _accionCatalogo.value = UiState(loading = true)
        ultimoTipoAccion = "reactivado"
        viewModelScope.launch {
            try {
                ApiClient.api.editarConductor(id, mapOf("activo" to true))
                _accionCatalogo.value = UiState(data = true)
                cargarConductores()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val interp = interpretarError(e)
                _accionCatalogo.value = UiState(error = interp.mensaje, camposError = interp.camposError)
            }
        }
    }

    fun reactivarVehiculo(id: Int) {
        if (_accionCatalogo.value.loading) return
        _accionCatalogo.value = UiState(loading = true)
        ultimoTipoAccion = "reactivado"
        viewModelScope.launch {
            try {
                ApiClient.api.editarVehiculo(id, mapOf("activo" to true))
                _accionCatalogo.value = UiState(data = true)
                cargarVehiculos()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val interp = interpretarError(e)
                _accionCatalogo.value = UiState(error = interp.mensaje, camposError = interp.camposError)
            }
        }
    }

    fun reactivarGasolinera(id: Int) {
        if (_accionCatalogo.value.loading) return
        _accionCatalogo.value = UiState(loading = true)
        ultimoTipoAccion = "reactivado"
        viewModelScope.launch {
            try {
                ApiClient.api.editarGasolinera(id, mapOf("activo" to true))
                _accionCatalogo.value = UiState(data = true)
                cargarGasolineras()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val interp = interpretarError(e)
                _accionCatalogo.value = UiState(error = interp.mensaje, camposError = interp.camposError)
            }
        }
    }
}
