package com.example.apimovil.ui.conductor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.apimovil.data.ApiClient
import com.example.apimovil.data.cargarTodasLasPaginas
import com.example.apimovil.data.models.*
import com.example.apimovil.ui.common.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File

class ConductorViewModel : ViewModel() {

    private val _ordenes = MutableStateFlow(UiState<List<Orden>>())
    val ordenes = _ordenes.asStateFlow()

    private val _solicitudes = MutableStateFlow(UiState<List<Solicitud>>())
    val solicitudes = _solicitudes.asStateFlow()

    private val _solicitud = MutableStateFlow(UiState<Boolean>())
    val solicitud = _solicitud.asStateFlow()

    private val _ordenEscaneada = MutableStateFlow(UiState<Orden>())
    val ordenEscaneada = _ordenEscaneada.asStateFlow()

    private val _evidencia = MutableStateFlow(UiState<Orden>())
    val evidencia = _evidencia.asStateFlow()

    private val _vehiculos = MutableStateFlow(UiState<List<Vehiculo>>())
    val vehiculos = _vehiculos.asStateFlow()

    private var jobVehiculos: Job? = null
    private var jobOrdenes: Job? = null
    private var jobSolicitudes: Job? = null

    fun cargarVehiculos() {
        jobVehiculos?.cancel()
        jobVehiculos = viewModelScope.launch {
            _vehiculos.value = UiState(loading = true)
            try {
                // La API pagina los vehículos de 30 en 30
                val lista = cargarTodasLasPaginas { pagina -> ApiClient.api.listarVehiculos(page = pagina) }
                _vehiculos.value = UiState(data = lista)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _vehiculos.value = UiState(error = mensajeDeError(e))
            }
        }
    }

    fun cargarMisOrdenes() {
        jobOrdenes?.cancel()
        jobOrdenes = viewModelScope.launch {
            _ordenes.value = UiState(loading = true, data = _ordenes.value.data)
            try {
                // La API pagina las órdenes de 15 en 15; sin recorrer páginas el historial se cortaba
                val lista = cargarTodasLasPaginas { pagina -> ApiClient.api.listarOrdenes(page = pagina) }
                _ordenes.value = UiState(data = lista)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ordenes.value = UiState(data = _ordenes.value.data, error = mensajeDeError(e))
            }
        }
    }

    fun crearSolicitud(
        tipoDestino: String,
        vehiculoId: Int?,
        descripcionMgp: String?,
        descripcionActividad: String
    ) {
        if (_solicitud.value.loading) return

        viewModelScope.launch {
            _solicitud.value = UiState(loading = true)
            try {
                ApiClient.api.crearSolicitud(
                    SolicitudRequest(
                        tipo_destino = tipoDestino,
                        vehiculo_id = vehiculoId,
                        descripcion_mgp = descripcionMgp,
                        descripcion_actividad = descripcionActividad
                    )
                )
                _solicitud.value = UiState(data = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val interp = interpretarError(e)
                _solicitud.value = UiState(error = interp.mensaje, camposError = interp.camposError)
            }
        }
    }

    fun cargarMisSolicitudes() {
        jobSolicitudes?.cancel()
        jobSolicitudes = viewModelScope.launch {
            _solicitudes.value = UiState(loading = true, data = _solicitudes.value.data)
            try {
                val lista = cargarTodasLasPaginas { pagina -> ApiClient.api.listarSolicitudes(page = pagina) }
                _solicitudes.value = UiState(data = lista)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _solicitudes.value = UiState(data = _solicitudes.value.data, error = mensajeDeError(e))
            }
        }
    }

    fun abrirOrden(id: Int) {
        if (_ordenEscaneada.value.loading) return
        if (!Validadores.idValido(id)) return

        viewModelScope.launch {
            _ordenEscaneada.value = UiState(loading = true)
            try {
                val orden = ApiClient.api.abrirOrden(id)
                _ordenEscaneada.value = UiState(data = orden)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Se guarda el código: un 404 aquí significa que la orden venció (RF-16/RF-17)
                val interp = interpretarError(e)
                _ordenEscaneada.value = UiState(error = interp.mensaje, codigo = interp.codigo)
            }
        }
    }

    // Valida el codigo QR de la gasolinera
    fun escanear(codigoQr: String) {
        if (_ordenEscaneada.value.loading) return

        val valQr = Validadores.codigoQrEscaneado(codigoQr)
        if (!valQr.esOk) {
            _ordenEscaneada.value = UiState(error = valQr.mensajeError())
            return
        }

        val qrLimpio = valQr.valorOrNull()!!

        viewModelScope.launch {
            _ordenEscaneada.value = UiState(loading = true)
            try {
                val orden = ApiClient.api.escanearOrden(EscanearRequest(qrLimpio))
                _ordenEscaneada.value = UiState(data = orden)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Se guarda el código: un 404 aquí significa que la orden venció (RF-16/RF-17)
                val interp = interpretarError(e)
                _ordenEscaneada.value = UiState(error = interp.mensaje, codigo = interp.codigo)
            }
        }
    }

    fun limpiarEscaneo() {
        _ordenEscaneada.value = UiState()
    }

    fun cargarOrdenPorId(id: Int) {
        if (_ordenEscaneada.value.loading) return
        if (!Validadores.idValido(id)) return
        _ordenEscaneada.value = UiState(loading = true)
        viewModelScope.launch {
            try {
                val orden = ApiClient.api.verOrden(id)
                _ordenEscaneada.value = UiState(data = orden)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Se guarda el código: un 404 aquí significa que la orden venció (RF-16/RF-17)
                val interp = interpretarError(e)
                _ordenEscaneada.value = UiState(error = interp.mensaje, codigo = interp.codigo)
            }
        }
    }

    fun subirEvidencia(detalleId: Int, archivoFoto: File, ordenIdParaRefrescar: Int? = null) {
        subirEvidencia(detalleId, "bomba", null, archivoFoto, ordenIdParaRefrescar)
    }

    // Envia la foto de evidencia al servidor
    fun subirEvidencia(
        detalleId: Int,
        tipo: String,
        justificacion: String?,
        archivoFoto: File,
        ordenIdParaRefrescar: Int? = null,
        kilometraje: Int? = null,
    ) {
        if (_evidencia.value.loading) return

        viewModelScope.launch {
            var archivoComprimidoTemporal: File? = null
            var exito = false
            var errorRecuperable = false

            try {
                _evidencia.value = UiState(loading = true)

                val (fotoComp, errorComp) = withContext(Dispatchers.IO) {
                    try {
                        val tempDir = File(archivoFoto.parentFile ?: File(archivoFoto.path).parentFile, ".")
                        Pair(comprimirFoto(archivoFoto, tempDir), null)
                    } catch (e: Exception) {
                        Pair(null, e.message ?: "No se pudo procesar la foto. Vuelve a tomarla.")
                    }
                }

                if (fotoComp == null) {
                    _evidencia.value = UiState(error = errorComp ?: "No se pudo procesar la foto. Vuelve a tomarla.")
                    try { archivoFoto.delete() } catch (_: Exception) {}
                    return@launch
                }
                archivoComprimidoTemporal = fotoComp

                val cuerpoTipo = tipo.toRequestBody("text/plain".toMediaTypeOrNull())
                val cuerpoJustificacion = justificacion?.takeIf { it.isNotBlank() }?.toRequestBody("text/plain".toMediaTypeOrNull())
                val cuerpoKilometraje = kilometraje?.toString()?.toRequestBody("text/plain".toMediaTypeOrNull())
                val cuerpoFoto = fotoComp.asRequestBody("image/jpeg".toMediaTypeOrNull())
                val parteFoto = MultipartBody.Part.createFormData("foto", "evidencia.jpg", cuerpoFoto)

                val orden = ApiClient.api.subirEvidencia(detalleId, cuerpoTipo, cuerpoJustificacion, cuerpoKilometraje, parteFoto)
                _evidencia.value = UiState(data = orden)
                exito = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val interp = interpretarError(e)
                if (interp.codigo == 422 && interp.mensaje.contains("ya fue subido", ignoreCase = true)) {
                    if (ordenIdParaRefrescar != null) {
                        try {
                            val ordenRefrescada = ApiClient.api.verOrden(ordenIdParaRefrescar)
                            _evidencia.value = UiState(data = ordenRefrescada)
                            exito = true
                            return@launch
                        } catch (_: Exception) {}
                    }
                }
                val code = interp.codigo
                errorRecuperable = code !in listOf(413, 415, 422) && !interp.mensaje.contains("demasiado pesada", ignoreCase = true) && !interp.mensaje.contains("JPEG válido", ignoreCase = true) && !interp.mensaje.contains("muy pequeña", ignoreCase = true)
                _evidencia.value = UiState(error = interp.mensaje)
            } finally {
                try { archivoComprimidoTemporal?.delete() } catch (_: Exception) {}
                if (exito || !errorRecuperable) {
                    try { archivoFoto.delete() } catch (_: Exception) {}
                }
            }
        }
    }

    fun limpiarEvidencia() {
        _evidencia.value = UiState()
    }
}
