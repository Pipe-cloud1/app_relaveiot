
package com.example.nivelderelave

import android.content.Context
import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.Transaction
import com.google.firebase.firestore.DocumentSnapshot
import java.util.UUID
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

class TransmisorService(context: Context) {

    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()

    private val referencia = db.collection("conexiones")
        .document("principal")

    private val deposito = db.collection("depositos")
        .document("principal")

    private val comandos = db.collection("comandos")
        .document("principal")

    private val historial = deposito.collection("historial")

    private val preferences = context.getSharedPreferences(
        "relave_transmisor",
        Context.MODE_PRIVATE
    )

    // =====================================
    // IDENTIFICADOR DEL DISPOSITIVO
    // =====================================

    private val dispositivoId: String =
        preferences.getString("dispositivo_id", null)
            ?: UUID.randomUUID().toString().also {
                preferences.edit()
                    .putString("dispositivo_id", it)
                    .apply()
            }

    fun obtenerId(): String {
        return dispositivoId
    }

    // =====================================
    // IDENTIFICADOR DEL TRANSMISOR
    // =====================================

    fun obtenerTransmisorId(): String? {

        val uid = auth.currentUser?.uid ?: return null

        return "$uid:$dispositivoId"
    }

    // =====================================
    // GUARDAR MEDICION E HISTORIAL
    // =====================================

    private fun guardarMedicion(
        transaction: Transaction,
        anterior: DocumentSnapshot,
        medicion: Map<String, Any>,
        transmisorId: String,
        uid: String
    ) {

        val datosMedicion = medicion.toMutableMap()

        datosMedicion["transmisorId"] = transmisorId
        datosMedicion["transmisorUid"] = uid

        datosMedicion["ultimaLectura"] =
            FieldValue.serverTimestamp()

        val criticoAnterior =
            anterior.getBoolean("critico")

        val criticoActual =
            medicion["critico"] == true

        // Guardar medicion actual

        transaction.set(deposito, datosMedicion)

        // Registrar solamente una nueva entrada
        // a estado critico

        if (criticoAnterior == false && criticoActual) {

            val registro = historial.document()

            val datosHistorial = hashMapOf(
                "nivel" to medicion.getValue("nivel"),
                "distancia" to medicion.getValue("distancia"),
                "critico" to true,
                "ultimaLectura" to FieldValue.serverTimestamp(),
                "transmisorId" to transmisorId,
                "transmisorUid" to uid
            )

            transaction.set(registro, datosHistorial)
        }
    }

    // =====================================
    // SOLICITAR O RENOVAR TRANSMISION
    // =====================================

    suspend fun solicitarTransmision(
        ipArduino: String,
        medicion: Map<String, Any>? = null
    ): Boolean = suspendCancellableCoroutine { continuation ->

        val uid = auth.currentUser?.uid

        if (uid == null || ipArduino.isBlank()) {
            continuation.resume(false)
            return@suspendCancellableCoroutine
        }

        val transmisorId = "$uid:$dispositivoId"

        db.runTransaction { transaction ->

            val documento = transaction.get(referencia)

            if (!documento.exists()) {
                return@runTransaction false
            }

            val transmisorActual =
                documento.getString("transmisorId").orEmpty()

            val usuarioActual =
                documento.getString("transmisorUid").orEmpty()

            val activo =
                documento.getBoolean("activo") ?: false

            val ultimaActividad =
                documento.getTimestamp("ultimaActividad")
                    ?.toDate()?.time ?: 0L

            val tiempoActual = System.currentTimeMillis()

            val expirado =
                tiempoActual - ultimaActividad >= 30000L

            val mismoTransmisor =
                transmisorActual == transmisorId &&
                        usuarioActual == uid

            val puedeTransmitir =
                !activo || mismoTransmisor || expirado

            if (!puedeTransmitir) {
                return@runTransaction false
            }

            // Leer medicion anterior antes de escribir

            val anterior = if (medicion != null) {
                transaction.get(deposito)
            } else {
                null
            }

            val datosConexion = hashMapOf(
                "transmisorId" to transmisorId,
                "transmisorUid" to uid,
                "activo" to true,
                "ipArduino" to ipArduino,
                "ultimaActividad" to
                        FieldValue.serverTimestamp()
            )

            transaction.set(referencia, datosConexion)

            // Guardar medicion e historial

            if (medicion != null && anterior != null) {

                guardarMedicion(
                    transaction,
                    anterior,
                    medicion,
                    transmisorId,
                    uid
                )
            }

            true

        }.addOnSuccessListener { resultado ->

            Log.d(
                "TransmisorService",
                if (resultado)
                    "Transmision autorizada"
                else
                    "Existe otro transmisor activo"
            )

            if (continuation.isActive) {
                continuation.resume(resultado)
            }

        }.addOnFailureListener { error ->

            Log.e(
                "TransmisorService",
                "Error durante la transaccion",
                error
            )

            if (continuation.isActive) {
                continuation.resume(false)
            }
        }
    }

    // =====================================
    // CONFIRMAR RESULTADO DEL COMANDO
    // =====================================

    suspend fun confirmarComando(
        ipArduino: String,
        comandoId: String,
        estado: String,
        medicion: Map<String, Any>? = null
    ): Boolean = suspendCancellableCoroutine { continuation ->

        val uid = auth.currentUser?.uid

        if (
            uid == null ||
            ipArduino.isBlank() ||
            comandoId.isBlank() ||
            estado !in listOf(
                "ejecutado",
                "error",
                "expirado"
            )
        ) {
            continuation.resume(false)
            return@suspendCancellableCoroutine
        }

        val transmisorId = "$uid:$dispositivoId"

        db.runTransaction { transaction ->

            // Leer documentos antes de escribir

            val conexion = transaction.get(referencia)
            val comando = transaction.get(comandos)

            if (!conexion.exists() || !comando.exists()) {
                return@runTransaction false
            }

            val transmisorActual =
                conexion.getString("transmisorId").orEmpty()

            val usuarioActual =
                conexion.getString("transmisorUid").orEmpty()

            val activo =
                conexion.getBoolean("activo") ?: false

            val ultimaActividad =
                conexion.getTimestamp("ultimaActividad")
                    ?.toDate()?.time ?: 0L

            val antiguedad =
                System.currentTimeMillis() - ultimaActividad

            val sigueAutorizado =
                activo &&
                        transmisorActual == transmisorId &&
                        usuarioActual == uid &&
                        antiguedad in 0L..29999L

            if (!sigueAutorizado) {
                return@runTransaction false
            }

            // Verificar comando pendiente

            val comandoActual =
                comando.getString("comandoId").orEmpty()

            val pendiente =
                comando.getBoolean("pendiente") ?: false

            val estadoActual =
                comando.getString("estado").orEmpty()

            if (
                !pendiente ||
                comandoActual != comandoId ||
                estadoActual != "pendiente"
            ) {
                return@runTransaction false
            }

            // Leer medicion anterior

            val anterior = if (medicion != null) {
                transaction.get(deposito)
            } else {
                null
            }

            // Renovar puesto de transmisor

            val datosConexion = hashMapOf(
                "transmisorId" to transmisorId,
                "transmisorUid" to uid,
                "activo" to true,
                "ipArduino" to ipArduino,
                "ultimaActividad" to
                        FieldValue.serverTimestamp()
            )

            transaction.set(referencia, datosConexion)

            // Confirmar resultado

            transaction.update(
                comandos,
                mapOf(
                    "pendiente" to false,
                    "estado" to estado
                )
            )

            // Actualizar medicion e historial

            if (medicion != null && anterior != null) {

                guardarMedicion(
                    transaction,
                    anterior,
                    medicion,
                    transmisorId,
                    uid
                )
            }

            true

        }.addOnSuccessListener { resultado ->

            Log.d(
                "TransmisorService",
                if (resultado)
                    "Comando confirmado: $estado"
                else
                    "No se pudo confirmar el comando"
            )

            if (continuation.isActive) {
                continuation.resume(resultado)
            }

        }.addOnFailureListener { error ->

            Log.e(
                "TransmisorService",
                "Error al confirmar comando",
                error
            )

            if (continuation.isActive) {
                continuation.resume(false)
            }
        }
    }
}
