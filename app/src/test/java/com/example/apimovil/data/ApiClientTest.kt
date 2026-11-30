package com.example.apimovil.data

import com.example.apimovil.data.models.Gasolinera
import com.google.gson.GsonBuilder
import com.google.gson.JsonNull
import com.google.gson.JsonObject
import com.google.gson.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ApiClientTest {

    private val gson = GsonBuilder()
        .registerTypeAdapter(Gasolinera::class.java, deserializadorGasolinera)
        .create()

    @Test
    fun deserializarGasolinera_cuandoEsPrimitiva_asignaNombre() {
        val json = JsonPrimitive("Gasolinera Central")
        val gasolinera = deserializadorGasolinera.deserialize(json, Gasolinera::class.java, null)
        assertEquals(0, gasolinera.id)
        assertEquals("Gasolinera Central", gasolinera.nombre)
        assertNull(gasolinera.direccion)
        assertEquals("", gasolinera.codigo_qr)
        assertTrue(gasolinera.activo)
    }

    @Test
    fun deserializarGasolinera_cuandoCamposSonNull_noLanzaExcepcion() {
        val obj = JsonObject().apply {
            add("id", JsonNull.INSTANCE)
            add("nombre", JsonNull.INSTANCE)
            add("direccion", JsonNull.INSTANCE)
            add("codigo_qr", JsonNull.INSTANCE)
            add("activo", JsonNull.INSTANCE)
        }
        val gasolinera = deserializadorGasolinera.deserialize(obj, Gasolinera::class.java, null)
        assertEquals(0, gasolinera.id)
        assertEquals("", gasolinera.nombre)
        assertNull(gasolinera.direccion)
        assertEquals("", gasolinera.codigo_qr)
        assertTrue(gasolinera.activo)
    }

    @Test
    fun deserializarGasolinera_cuandoJsonEsNull() {
        val gasolinera = deserializadorGasolinera.deserialize(JsonNull.INSTANCE, Gasolinera::class.java, null)
        assertEquals(0, gasolinera.id)
        assertEquals("", gasolinera.nombre)
        assertNull(gasolinera.direccion)
        assertEquals("", gasolinera.codigo_qr)
        assertTrue(gasolinera.activo)
    }

    @Test
    fun deserializarGasolinera_cuandoObjetoCompleto() {
        val jsonStr = """
            {
                "id": 10,
                "nombre": "Gasolinera San José",
                "direccion": "Calle 5 #10-20",
                "codigo_qr": "QR_SAN_JOSE_10",
                "activo": true
            }
        """.trimIndent()
        val gasolinera = gson.fromJson(jsonStr, Gasolinera::class.java)
        assertEquals(10, gasolinera.id)
        assertEquals("Gasolinera San José", gasolinera.nombre)
        assertEquals("Calle 5 #10-20", gasolinera.direccion)
        assertEquals("QR_SAN_JOSE_10", gasolinera.codigo_qr)
        assertTrue(gasolinera.activo)
        assertTrue(gasolinera.requiere_qr)
    }

    @Test
    fun deserializarGasolinera_cuandoRequiereQrEsFalseYCodigoQrEsNull() {
        val obj = JsonObject().apply {
            addProperty("id", 12)
            addProperty("nombre", "Gasolinera Foránea")
            add("direccion", JsonNull.INSTANCE)
            add("codigo_qr", JsonNull.INSTANCE)
            addProperty("activo", true)
            addProperty("requiere_qr", false)
        }
        val gasolinera = deserializadorGasolinera.deserialize(obj, Gasolinera::class.java, null)
        assertEquals(12, gasolinera.id)
        assertEquals("Gasolinera Foránea", gasolinera.nombre)
        assertEquals("", gasolinera.codigo_qr)
        assertTrue(gasolinera.activo)
        assertEquals(false, gasolinera.requiere_qr)
    }
}
