package com.example.apimovil.ui.common

import com.google.gson.JsonParseException
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.net.ConnectException

class MensajeDeErrorTest {

    private fun crearHttpException(codigo: Int, jsonCuerpo: String, retryAfter: String? = null): HttpException {
        val responseBody = jsonCuerpo.toResponseBody("application/json".toMediaType())
        val okHttpResponse = okhttp3.Response.Builder()
            .code(codigo)
            .message("HTTP $codigo")
            .protocol(Protocol.HTTP_1_1)
            .request(Request.Builder().url("https://geocom-production.up.railway.app/api/test").build())
            .apply { if (retryAfter != null) header("Retry-After", retryAfter) }
            .build()
        val retrofitResponse = Response.error<Any>(responseBody, okHttpResponse)
        return HttpException(retrofitResponse)
    }

    @Test
    fun error_404_con_mensaje_en_espanol() {
        val e = crearHttpException(404, "{\"mensaje\":\"Orden no encontrada.\"}")
        val interp = interpretarError(e)
        assertEquals(404, interp.codigo)
        assertEquals("Orden no encontrada.", interp.mensaje)
    }

    @Test
    fun error_403_con_mensaje_en_ingles_usa_fallback() {
        val e = crearHttpException(403, "{\"message\":\"This action is unauthorized.\"}")
        val interp = interpretarError(e)
        assertEquals(403, interp.codigo)
        assertEquals("No tienes permiso para hacer esto.", interp.mensaje)
    }

    @Test
    fun error_422_con_errores_por_campo() {
        val json = """
            {
                "message": "The given data was invalid.",
                "errors": {
                    "correo": ["The correo has already been taken."],
                    "placa": ["The placa field is required."]
                }
            }
        """.trimIndent()
        val e = crearHttpException(422, json)
        val interp = interpretarError(e)
        assertEquals(422, interp.codigo)
        assertEquals("Ya existe una cuenta con ese correo.", interp.camposError["correo"])
        assertEquals("El campo placa no es válido.", interp.camposError["placa"])
    }

    @Test
    fun error_422_mensaje_en_espanol_se_conserva() {
        val json = """
            {
                "message": "The given data was invalid.",
                "errors": {
                    "monto": ["El monto no puede ser negativo."]
                }
            }
        """.trimIndent()
        val e = crearHttpException(422, json)
        val interp = interpretarError(e)
        assertEquals(422, interp.codigo)
        assertEquals("El monto no puede ser negativo.", interp.camposError["monto"])
    }

    @Test
    fun error_422_mensaje_en_ingles_cae_a_generico_con_nombre_legible() {
        val json = """
            {
                "message": "The given data was invalid.",
                "errors": {
                    "detalles.0.monto": ["The selected monto is invalid."],
                    "vehiculo_id": ["The selected vehiculo id is invalid."]
                }
            }
        """.trimIndent()
        val e = crearHttpException(422, json)
        val interp = interpretarError(e)
        assertEquals(422, interp.codigo)
        assertEquals("El campo monto no es válido.", interp.camposError["detalles.0.monto"])
        assertEquals("El campo vehiculo id no es válido.", interp.camposError["vehiculo_id"])
    }

    @Test
    fun error_500_con_html_no_muestra_detalle() {
        val html = "<html><body><h1>Fatal Error in Laravel</h1></body></html>"
        val responseBody = html.toResponseBody("text/html".toMediaType())
        val okHttpResponse = okhttp3.Response.Builder()
            .code(500)
            .message("Internal Server Error")
            .protocol(Protocol.HTTP_1_1)
            .request(Request.Builder().url("https://geocom-production.up.railway.app/api/test").build())
            .build()
        val retrofitResponse = Response.error<Any>(responseBody, okHttpResponse)
        val e = HttpException(retrofitResponse)

        val interp = interpretarError(e)
        assertEquals(500, interp.codigo)
        assertEquals("El servidor tuvo un problema. Intenta de nuevo en unos minutos.", interp.mensaje)
    }

    @Test
    fun error_conexion_sin_internet() {
        val e = ConnectException("Failed to connect")
        val interp = interpretarError(e)
        assertEquals("No hay conexión a internet. Revísala e intenta de nuevo.", interp.mensaje)
    }

    @Test
    fun error_json_invalido() {
        val e = JsonParseException("Syntax error")
        val interp = interpretarError(e)
        assertEquals("El servidor respondió algo inesperado. Intenta de nuevo.", interp.mensaje)
    }

    @Test
    fun error_desconocido_no_filtra_clase() {
        val e = RuntimeException("NullPointer in internal class com.example.Foo")
        val interp = interpretarError(e)
        assertEquals("Ocurrió un error inesperado. Intenta de nuevo.", interp.mensaje)
    }

    @Test
    fun error_401_con_mensaje_del_servidor_se_conserva() {
        // verificar-contrasena con una contraseña equivocada no es un problema de correo
        val e = crearHttpException(401, "{\"mensaje\":\"Contraseña incorrecta.\"}")
        val interp = interpretarError(e)
        assertEquals(401, interp.codigo)
        assertEquals("Contraseña incorrecta.", interp.mensaje)
    }

    @Test
    fun error_401_sin_cuerpo_usa_el_texto_del_login() {
        val e = crearHttpException(401, "")
        val interp = interpretarError(e)
        assertEquals(401, interp.codigo)
        assertEquals("Correo o contraseña incorrectos.", interp.mensaje)
    }

    @Test
    fun error_429_del_escaneo_respeta_el_mensaje_del_servidor() {
        // El bloqueo por códigos QR incorrectos no trae Retry-After y puede durar varios minutos
        val e = crearHttpException(429, "{\"mensaje\":\"Demasiados códigos incorrectos. Intenta de nuevo en 12 minuto(s).\"}")
        val interp = interpretarError(e)
        assertEquals(429, interp.codigo)
        assertEquals("Demasiados códigos incorrectos. Intenta de nuevo en 12 minuto(s).", interp.mensaje)
        assertNull(interp.reintentarEnSeg)
    }

    @Test
    fun error_429_con_retry_after_cuenta_los_segundos() {
        val e = crearHttpException(429, "{\"message\":\"Too Many Attempts.\"}", retryAfter = "45")
        val interp = interpretarError(e)
        assertEquals(429, interp.codigo)
        assertEquals("Demasiados intentos. Intenta de nuevo en 45 s", interp.mensaje)
        assertEquals(45, interp.reintentarEnSeg)
    }

    @Test
    fun error_422_sin_campos_usa_el_mensaje_del_servidor() {
        val e = crearHttpException(422, "{\"message\":\"Debe quedar al menos un administrador activo.\",\"errors\":{}}")
        val interp = interpretarError(e)
        assertEquals(422, interp.codigo)
        assertEquals("Debe quedar al menos un administrador activo.", interp.mensaje)
        assertEquals(0, interp.camposError.size)
    }

    @Test
    fun error_422_contrasena_admin_queda_en_su_campo() {
        val json = """
            {
                "message": "La contraseña del administrador es incorrecta.",
                "errors": {
                    "contrasena_admin": ["La contraseña del administrador es incorrecta."]
                }
            }
        """.trimIndent()
        val interp = interpretarError(crearHttpException(422, json))
        assertEquals(422, interp.codigo)
        assertEquals("La contraseña del administrador es incorrecta.", interp.camposError["contrasena_admin"])
    }
}
