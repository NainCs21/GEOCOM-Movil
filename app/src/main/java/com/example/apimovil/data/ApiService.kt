package com.example.apimovil.data

import com.example.apimovil.data.models.*
import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.http.*

// Interfaz con los metodos de la API backend
interface ApiService {

    // Autenticacion
    @POST("login")
    suspend fun login(@Body body: LoginRequest): LoginResponse

    @POST("logout")
    suspend fun logout()

    @GET("yo")
    suspend fun yo(): UsuarioInfo

    @PUT("perfil")
    suspend fun actualizarPerfil(@Body body: Map<String, @JvmSuppressWildcards Any?>): UsuarioInfo

    @PUT("perfil/contrasena")
    suspend fun cambiarMiContrasena(@Body body: Map<String, @JvmSuppressWildcards Any?>): MensajeResponse

    @POST("verificar-contrasena")
    suspend fun verificarContrasena(@Body body: VerificarContrasenaRequest): VerificarContrasenaResponse

    // Solicitudes
    @POST("solicitudes")
    suspend fun crearSolicitud(@Body body: SolicitudRequest): Solicitud

    @GET("solicitudes")
    suspend fun listarSolicitudes(@Query("page") page: Int? = null): PaginaRespuesta<Solicitud>

    @POST("solicitudes/{id}/rechazar")
    suspend fun rechazarSolicitud(@Path("id") id: Int): Solicitud

    // Ordenes
    @GET("ordenes")
    suspend fun listarOrdenes(
        @Query("estado") estado: String? = null,
        @Query("conductor_id") conductorId: Int? = null,
        @Query("gasolinera_id") gasolineraId: Int? = null,
        @Query("desde") desde: String? = null,
        @Query("hasta") hasta: String? = null,
        @Query("page") page: Int? = null,
    ): PaginaRespuesta<Orden>

    @GET("ordenes/{id}")
    suspend fun verOrden(@Path("id") id: Int): Orden

    @POST("ordenes")
    suspend fun crearOrden(@Body body: AsignarOrdenRequest): Orden

    @PUT("ordenes/{id}")
    suspend fun editarOrden(@Path("id") id: Int, @Body body: EditarOrdenRequest): Orden

    @POST("ordenes/escanear")
    suspend fun escanearOrden(@Body body: EscanearRequest): Orden

    @POST("ordenes/{id}/abrir")
    suspend fun abrirOrden(@Path("id") id: Int): Orden

    @POST("ordenes/{id}/rehabilitar")
    suspend fun rehabilitarOrden(@Path("id") id: Int, @Body body: RehabilitarOrdenRequest): Orden

    @Multipart
    @POST("detalle-ordenes/{id}/evidencia")
    suspend fun subirEvidencia(
        @Path("id") detalleId: Int,
        @Part("tipo") tipo: RequestBody?,
        @Part("justificacion") justificacion: RequestBody?,
        @Part("kilometraje") kilometraje: RequestBody?,
        @Part foto: MultipartBody.Part,
    ): Orden

    // Catalogos
    @GET("usuarios")
    suspend fun listarUsuarios(
        @Query("rol") rol: String? = null,
        @Query("page") page: Int? = null,
    ): PaginaRespuesta<UsuarioSistema>

    @POST("usuarios")
    suspend fun crearUsuario(
        @Body body: Map<String, @JvmSuppressWildcards Any?>,
    ): UsuarioSistema

    @PUT("usuarios/{id}/contrasena")
    suspend fun cambiarContrasenaUsuario(
        @Path("id") id: Int,
        @Body body: Map<String, @JvmSuppressWildcards Any?>,
    ): MensajeResponse

    @PUT("usuarios/{id}/estado")
    suspend fun cambiarEstadoUsuario(
        @Path("id") id: Int,
        @Body body: Map<String, @JvmSuppressWildcards Any?>,
    ): EstadoUsuarioResp

    @GET("conductores")
    suspend fun listarConductores(@Query("page") page: Int? = null): PaginaRespuesta<Conductor>

    @GET("conductores/{id}")
    suspend fun verConductor(@Path("id") id: Int): Conductor

    @GET("vehiculos")
    suspend fun listarVehiculos(
        // "todos" o "inactivos": solo lo respetan admin y supervisor; el conductor siempre recibe los activos
        @Query("estado") estado: String? = null,
        @Query("page") page: Int? = null,
    ): PaginaRespuesta<Vehiculo>

    @GET("vehiculos/{id}")
    suspend fun verVehiculo(@Path("id") id: Int): Vehiculo

    @GET("vehiculos/{id}/rendimientos")
    suspend fun historialRendimientosVehiculo(
        @Path("id") id: Int,
        @Query("limite") limite: Int = 100,
    ): HistorialRendimientoVehiculoResp

    @GET("gasolineras")
    suspend fun listarGasolineras(@Query("page") page: Int? = null): PaginaRespuesta<Gasolinera>

    @GET("gasolineras/{id}")
    suspend fun verGasolinera(@Path("id") id: Int): Gasolinera

    @POST("conductores")
    suspend fun crearConductor(@Body body: Map<String, @JvmSuppressWildcards Any?>): Conductor

    @PUT("conductores/{id}")
    suspend fun editarConductor(
        @Path("id") id: Int,
        @Body body: Map<String, @JvmSuppressWildcards Any?>,
    ): Conductor

    @DELETE("conductores/{id}")
    suspend fun desactivarConductor(@Path("id") id: Int)

    @POST("vehiculos")
    suspend fun crearVehiculo(@Body body: Map<String, @JvmSuppressWildcards Any?>): Vehiculo

    @PUT("vehiculos/{id}")
    suspend fun editarVehiculo(
        @Path("id") id: Int,
        @Body body: Map<String, @JvmSuppressWildcards Any?>,
    ): Vehiculo

    @DELETE("vehiculos/{id}")
    suspend fun desactivarVehiculo(@Path("id") id: Int)

    @Multipart
    @POST("vehiculos/{id}/foto")
    suspend fun subirFotoVehiculo(
        @Path("id") id: Int,
        @Part foto: MultipartBody.Part,
    ): Vehiculo

    @DELETE("vehiculos/{id}/foto")
    suspend fun quitarFotoVehiculo(
        @Path("id") id: Int,
    ): Vehiculo

    @POST("gasolineras")
    suspend fun crearGasolinera(@Body body: Map<String, @JvmSuppressWildcards Any?>): Gasolinera

    @PUT("gasolineras/{id}")
    suspend fun editarGasolinera(
        @Path("id") id: Int,
        @Body body: Map<String, @JvmSuppressWildcards Any?>,
    ): Gasolinera

    @DELETE("gasolineras/{id}")
    suspend fun desactivarGasolinera(@Path("id") id: Int)

    // Reportes
    @GET("reportes/por-conductor")
    suspend fun reportePorConductor(
        @Query("desde") desde: String? = null,
        @Query("hasta") hasta: String? = null,
        @Query("conductor_id") conductorId: Int? = null,
    ): List<ReporteConductor>

    @GET("reportes/por-gasolinera")
    suspend fun reportePorGasolinera(
        @Query("desde") desde: String? = null,
        @Query("hasta") hasta: String? = null,
        @Query("gasolinera_id") gasolineraId: Int? = null,
    ): List<ReporteGasolinera>

    @GET("reportes/resumen")
    suspend fun reporteResumen(
        @Query("desde") desde: String?, @Query("hasta") hasta: String?,
        @Query("conductor_id") conductorId: Int? = null, @Query("gasolinera_id") gasolineraId: Int? = null
    ): ReporteResumenResp

    @GET("reportes/conductor/{id}")
    suspend fun reporteDetalleConductor(
        @Path("id") id: Int, @Query("desde") desde: String?, @Query("hasta") hasta: String?
    ): ReporteConductorDetalleResp

    @GET("reportes/gasolinera/{id}")
    suspend fun reporteDetalleGasolinera(
        @Path("id") id: Int, @Query("desde") desde: String?, @Query("hasta") hasta: String?
    ): ReporteGasolineraDetalleResp

    @Streaming
    @GET("reportes/exportar")
    suspend fun exportarReporte(
        @Query("tipo") tipo: String,
        @Query("id") id: Int? = null,
        @Query("desde") desde: String? = null,
        @Query("hasta") hasta: String? = null,
        @Query("conductor_id") conductorId: Int? = null,
        @Query("gasolinera_id") gasolineraId: Int? = null,
    ): okhttp3.ResponseBody

    @GET("combustibles")
    suspend fun preciosCombustible(@Query("ciudad") ciudad: String? = "san_pedro_sula"): List<PrecioCombustible>

    @GET("combustibles/historial")
    suspend fun historialPrecios(@Query("semanas") semanas: Int = 12): HistorialPrecios

    @POST("ordenes/estimar")
    suspend fun estimarCombustible(@Body body: EstimacionRequest): EstimacionCombustible
}
