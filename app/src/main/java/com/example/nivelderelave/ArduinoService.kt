
package com.example.nivelderelave

import android.util.Log
import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.DatagramSocket
import java.net.DatagramPacket
import java.net.InetAddress
import java.net.SocketTimeoutException

class ArduinoService {

    @Volatile
    private var ipArduino = ""

    // =====================================
    // CONFIGURAR DIRECCION IP
    // =====================================

    fun configurarIP(ip: String) {
        ipArduino = ip.trim()
    }

    fun obtenerIP(): String {
        return ipArduino
    }

    // =====================================
    // VALIDAR DIRECCION IPv4
    // =====================================

    private fun ipValida(ip: String): Boolean {

        val partes = ip.split(".")

        return partes.size == 4 && partes.all { parte ->
            parte.isNotEmpty() &&
                    parte.all { it in '0'..'9' } &&
                    (parte.toIntOrNull() ?: -1) in 0..255
        }
    }

    // =====================================
    // CONSULTAR ARDUINO
    // =====================================

    private suspend fun consultarArduino(
        ip: String
    ): JSONObject? = withContext(Dispatchers.IO) {

        if (!ipValida(ip)) {
            return@withContext null
        }

        var conexion: HttpURLConnection? = null

        try {

            val url = URL("http://$ip/datos")

            conexion = url.openConnection() as HttpURLConnection

            conexion.requestMethod = "GET"
            conexion.connectTimeout = 3000
            conexion.readTimeout = 3000
            conexion.instanceFollowRedirects = false
            conexion.useCaches = false

            if (conexion.responseCode == 200) {

                val respuesta = conexion.inputStream
                    .bufferedReader()
                    .use { it.readText() }

                val datos = JSONObject(respuesta)

                if (
                    datos.optString("sensor") == "HC-SR04" &&
                    datos.has("nivel") &&
                    datos.has("distancia") &&
                    datos.has("led_rojo") &&
                    datos.has("modo")
                ) {
                    datos
                } else {
                    null
                }

            } else {
                null
            }

        } catch (e: CancellationException) {

            throw e

        } catch (e: Exception) {

            null

        } finally {

            conexion?.disconnect()
        }
    }

    // =====================================
    // VERIFICAR CONEXION
    // =====================================

    suspend fun verificarConexion(): Boolean {
        return consultarArduino(ipArduino) != null
    }

    // =====================================
    // BUSCAR ENTRE DIRECCIONES CONOCIDAS
    // =====================================

    suspend fun buscarArduino(
        direcciones: List<String>
    ): String? {

        for (ip in direcciones.distinct()) {

            currentCoroutineContext().ensureActive()

            val datos = consultarArduino(ip)

            if (datos != null) {

                configurarIP(ip)

                Log.d(
                    "ArduinoService",
                    "Arduino encontrado en $ip"
                )

                return ip
            }
        }

        return null
    }

    // =====================================
    // OBTENER MEDICIONES
    // =====================================

    suspend fun obtenerDatos(): JSONObject? {
        return consultarArduino(ipArduino)
    }

    // =====================================
    // DESCUBRIMIENTO AUTOMATICO UDP
    // =====================================

    suspend fun descubrirArduino(): String? =
        withContext(Dispatchers.IO) {

            try {

                DatagramSocket().use { socket ->

                    socket.broadcast = true
                    socket.soTimeout = 1000

                    val mensaje = "RELAVE_IOT_DISCOVER_V1"
                        .toByteArray(Charsets.UTF_8)

                    val paquete = DatagramPacket(
                        mensaje,
                        mensaje.size,
                        InetAddress.getByName("255.255.255.255"),
                        4210
                    )

                    socket.send(paquete)

                    Log.d(
                        "ArduinoService",
                        "Buscando Arduino en la red local"
                    )

                    val limite =
                        SystemClock.elapsedRealtime() + 4000L

                    while (
                        SystemClock.elapsedRealtime() < limite
                    ) {

                        currentCoroutineContext().ensureActive()

                        val buffer = ByteArray(256)

                        val respuesta = DatagramPacket(
                            buffer,
                            buffer.size
                        )

                        try {

                            socket.receive(respuesta)

                        } catch (e: SocketTimeoutException) {

                            continue
                        }

                        val texto = String(
                            respuesta.data,
                            respuesta.offset,
                            respuesta.length,
                            Charsets.UTF_8
                        ).trim()

                        if (
                            texto == "RELAVE_IOT_ARDUINO_V1"
                        ) {

                            val ipEncontrada =
                                respuesta.address.hostAddress
                                    ?: continue

                            if (
                                consultarArduino(ipEncontrada) != null
                            ) {

                                configurarIP(ipEncontrada)

                                Log.d(
                                    "ArduinoService",
                                    "Arduino encontrado: $ipEncontrada"
                                )

                                return@withContext ipEncontrada
                            }
                        }
                    }

                    Log.d(
                        "ArduinoService",
                        "No se encontro Arduino en la red"
                    )

                    null
                }

            } catch (e: CancellationException) {

                throw e

            } catch (e: Exception) {

                Log.e(
                    "ArduinoService",
                    "Error buscando Arduino",
                    e
                )

                null
            }
        }

    // =====================================
    // VALIDAR Y PREPARAR MEDICIONES
    // =====================================

    fun prepararMedicion(
        datos: JSONObject
    ): Map<String, Any>? {

        if (
            datos.isNull("nivel") ||
            datos.isNull("distancia")
        ) {
            return null
        }

        val nivel = datos.optDouble("nivel")
        val distancia = datos.optDouble("distancia")

        val ledRojo = datos.opt("led_rojo") as? Boolean
            ?: return null

        val modo = datos.optString("modo")

        // Validar mediciones

        if (
            !nivel.isFinite() ||
            !distancia.isFinite() ||
            nivel !in 0.0..100.0 ||
            distancia !in 2.0..400.0 ||
            modo !in listOf("AUTOMATICO", "MANUAL")
        ) {

            Log.w(
                "ArduinoService",
                "Medicion invalida"
            )

            return null
        }

        // Preparar datos para TransmisorService

        return mapOf(
            "nivel" to nivel,
            "distancia" to distancia,
            "ledEncendido" to ledRojo,
            "modoAutomatico" to (modo == "AUTOMATICO"),
            "critico" to (distancia <= 10.0)
        )
    }

    // =====================================
    // EJECUTAR COMANDO EN EL ARDUINO
    // =====================================

    suspend fun ejecutarComando(
        accion: String
    ): Boolean = withContext(Dispatchers.IO) {

        val ip = ipArduino

        if (!ipValida(ip)) {
            return@withContext false
        }

        val ruta = when (accion) {

            "apagar_rojo" -> "/rojo/off"

            "activar_automatico" -> "/automatico"

            else -> return@withContext false
        }

        var conexion: HttpURLConnection? = null

        try {

            currentCoroutineContext().ensureActive()

            val url = URL("http://$ip$ruta")

            conexion = url.openConnection()
                    as HttpURLConnection

            conexion.requestMethod = "GET"
            conexion.connectTimeout = 3000
            conexion.readTimeout = 3000
            conexion.instanceFollowRedirects = false
            conexion.useCaches = false

            val codigo = conexion.responseCode

            if (
                codigo !in 200..299 &&
                codigo !in listOf(302, 303)
            ) {

                return@withContext false
            }

            conexion.disconnect()

            currentCoroutineContext().ensureActive()

            // Consultar el estado real del Arduino

            val datos = consultarArduino(ip)
                ?: return@withContext false

            val confirmado = when (accion) {

                "apagar_rojo" ->
                    datos.opt("led_rojo") == false &&
                            datos.optString("modo") == "MANUAL"

                "activar_automatico" ->
                    datos.optString("modo") == "AUTOMATICO"

                else -> false
            }

            Log.d(
                "ArduinoService",
                "Comando: $accion. Confirmado: $confirmado"
            )

            confirmado

        } catch (e: CancellationException) {

            throw e

        } catch (e: Exception) {

            Log.e(
                "ArduinoService",
                "Error ejecutando comando",
                e
            )

            false

        } finally {

            conexion?.disconnect()
        }
    }
}
