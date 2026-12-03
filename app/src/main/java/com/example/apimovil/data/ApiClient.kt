package com.example.apimovil.data

import android.util.Log
import com.example.apimovil.BuildConfig
import com.example.apimovil.data.models.Gasolinera
import com.google.gson.GsonBuilder
import com.google.gson.JsonDeserializer
import com.google.gson.JsonPrimitive
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.net.URI
import java.util.concurrent.TimeUnit

// URL base del servicio API en la nube
const val BASE_URL = "https://geocom-production.up.railway.app/api/"

// Interceptor para agregar el token de autorizacion en las peticiones
private class AuthInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val requestBuilder = original.newBuilder().addHeader("Accept", "application/json")
        val path = original.url.encodedPath

        val baseHost = try {
            URI(BASE_URL).host
        } catch (_: Exception) {
            "geocom-production.up.railway.app"
        }

        val reqUrl = original.url
        val esHttpsGeoCom = reqUrl.isHttps && reqUrl.host.equals(baseHost, ignoreCase = true)

        if (!path.endsWith("/login") && esHttpsGeoCom) {
            val token = SessionManager.token
            if (!token.isNullOrBlank()) {
                requestBuilder.addHeader("Authorization", "Bearer $token")
            }
        }
        return chain.proceed(requestBuilder.build())
    }
}

// Interceptor para detectar respuestas 401 fuera de login/logout y cerrar sesion localmente
private class SessionExpiredInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val response = chain.proceed(original)
        if (response.code == 401 && SessionManager.haySesion) {
            val path = original.url.encodedPath
            if (!path.endsWith("/login") && !path.endsWith("/logout") && !path.endsWith("/verificar-contrasena")) {
                if (BuildConfig.DEBUG) {
                    Log.w("GeoComSync", "401 en ${original.url.encodedPath}: se cierra la sesión local")
                }
                SessionManager.guardarMensajeSalida("Tu sesión expiró. Inicia sesión de nuevo.")
                SessionManager.cerrarSesion()
                runBlocking {
                    SesionEventos.notificarSesionExpirada("Tu sesión expiró. Inicia sesión de nuevo.")
                }
            }
        }
        return response
    }
}

// Adapter especial para deserializar gasolineras en formato texto u objeto JSON
internal val deserializadorGasolinera = JsonDeserializer { json, _, _ ->
    when {
        json == null || json.isJsonNull -> {
            Gasolinera(id = 0, nombre = "", direccion = null, codigo_qr = "", activo = true)
        }
        json.isJsonPrimitive -> {
            Gasolinera(id = 0, nombre = json.asString, direccion = null, codigo_qr = "", activo = true)
        }
        json.isJsonObject -> {
            val obj = json.asJsonObject

            fun getPrimitive(key: String): JsonPrimitive? {
                val el = obj.get(key)
                return if (el != null && !el.isJsonNull && el.isJsonPrimitive) el.asJsonPrimitive else null
            }

            val id = getPrimitive("id")?.let {
                try { it.asInt } catch (_: Exception) { 0 }
            } ?: 0

            val nombre = getPrimitive("nombre")?.asString ?: ""
            val direccion = getPrimitive("direccion")?.asString
            val codigoQr = getPrimitive("codigo_qr")?.asString ?: ""
            val activo = getPrimitive("activo")?.let {
                try { it.asBoolean } catch (_: Exception) { true }
            } ?: true
            val requiereQr = getPrimitive("requiere_qr")?.let {
                try { it.asBoolean } catch (_: Exception) { true }
            } ?: true

            Gasolinera(
                id = id,
                nombre = nombre,
                direccion = direccion,
                codigo_qr = codigoQr,
                activo = activo,
                requiere_qr = requiereQr
            )
        }
        else -> {
            Gasolinera(id = 0, nombre = "", direccion = null, codigo_qr = "", activo = true)
        }
    }
}

// Configura y provee la instancia unica de Retrofit
object ApiClient {
    private val logging = HttpLoggingInterceptor().apply {
        level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BASIC else HttpLoggingInterceptor.Level.NONE
        redactHeader("Authorization")
        redactHeader("Cookie")
        redactHeader("Set-Cookie")
    }

    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(30, TimeUnit.SECONDS)
        .addInterceptor(AuthInterceptor())
        .addInterceptor(SessionExpiredInterceptor())
        .addInterceptor(logging)
        .build()

    private val gson = GsonBuilder()
        .registerTypeAdapter(Gasolinera::class.java, deserializadorGasolinera)
        .create()

    val api: ApiService = Retrofit.Builder()
        .baseUrl(BASE_URL)
        .client(client)
        .addConverterFactory(GsonConverterFactory.create(gson))
        .build()
        .create(ApiService::class.java)

    val clientReportes: OkHttpClient = client.newBuilder()
        .readTimeout(60, TimeUnit.SECONDS)
        .callTimeout(90, TimeUnit.SECONDS)
        .build()

    val apiReportes: ApiService = Retrofit.Builder()
        .baseUrl(BASE_URL)
        .client(clientReportes)
        .addConverterFactory(GsonConverterFactory.create(gson))
        .build()
        .create(ApiService::class.java)
}
