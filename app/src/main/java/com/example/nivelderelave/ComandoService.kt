
package com.example.nivelderelave

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.Source
import java.util.UUID
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

data class ComandoArduino(
    val id: String,
    val accion: String,
    val solicitadoPor: String,
    val fechaSolicitud: Long
)

class ComandoService {

    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()

    private val referencia = db.collection("comandos")
        .document("principal")

    companion object {
        const val APAGAR_ROJO = "apagar_rojo"
        const val ACTIVAR_AUTOMATICO = "activar_automatico"
        const val CADUCIDAD_MS = 60000L
    }

    // =====================================
    // SOLICITAR COMANDO
    // =====================================

    suspend fun solicitarComando(
        accion: String
    ): Boolean = suspendCancellableCoroutine { continuation ->

        val uid = auth.currentUser?.uid

        if (
            uid == null ||
            accion !in listOf(
                APAGAR_ROJO,
                ACTIVAR_AUTOMATICO
            )
        ) {
            continuation.resume(false)
            return@suspendCancellableCoroutine
        }

        val comandoId = UUID.randomUUID().toString()

        db.runTransaction { transaction ->

            val documento = transaction.get(referencia)

            if (!documento.exists()) {
                return@runTransaction false
            }

            val pendiente =
                documento.getBoolean("pendiente") ?: false

            if (pendiente) {
                return@runTransaction false
            }

            val datos = hashMapOf(
                "accion" to accion,
                "pendiente" to true,
                "solicitadoPor" to uid,
                "fechaSolicitud" to
                        FieldValue.serverTimestamp(),
                "estado" to "pendiente",
                "comandoId" to comandoId
            )

            transaction.set(referencia, datos)

            true

        }.addOnSuccessListener { resultado ->

            Log.d(
                "ComandoService",
                if (resultado)
                    "Comando solicitado correctamente"
                else
                    "Existe un comando pendiente o no disponible"
            )

            if (continuation.isActive) {
                continuation.resume(resultado)
            }

        }.addOnFailureListener { error ->

            Log.e(
                "ComandoService",
                "Error al solicitar comando",
                error
            )

            if (continuation.isActive) {
                continuation.resume(false)
            }
        }
    }

    // =====================================
    // CONSULTAR COMANDO PENDIENTE
    // =====================================

    suspend fun obtenerComandoPendiente():
            ComandoArduino? =
        suspendCancellableCoroutine { continuation ->

            if (auth.currentUser == null) {
                continuation.resume(null)
                return@suspendCancellableCoroutine
            }

            referencia.get(Source.SERVER)

                .addOnSuccessListener { documento ->

                    val pendiente =
                        documento.getBoolean("pendiente")
                            ?: false

                    val id =
                        documento.getString("comandoId")
                            .orEmpty()

                    val accion =
                        documento.getString("accion")
                            .orEmpty()

                    val solicitadoPor =
                        documento.getString("solicitadoPor")
                            .orEmpty()

                    val fecha =
                        documento.getTimestamp("fechaSolicitud")
                            ?.toDate()?.time ?: 0L

                    val estado =
                        documento.getString("estado")
                            .orEmpty()

                    val comando = if (
                        pendiente &&
                        estado == "pendiente" &&
                        id.isNotBlank() &&
                        solicitadoPor.isNotBlank() &&
                        fecha > 0L &&
                        accion in listOf(
                            APAGAR_ROJO,
                            ACTIVAR_AUTOMATICO
                        )
                    ) {

                        ComandoArduino(
                            id = id,
                            accion = accion,
                            solicitadoPor = solicitadoPor,
                            fechaSolicitud = fecha
                        )

                    } else {

                        null
                    }

                    if (continuation.isActive) {
                        continuation.resume(comando)
                    }
                }

                .addOnFailureListener { error ->

                    Log.e(
                        "ComandoService",
                        "Error al consultar comandos",
                        error
                    )

                    if (continuation.isActive) {
                        continuation.resume(null)
                    }
                }
        }

    // =====================================
    // VERIFICAR CADUCIDAD DEL COMANDO
    // =====================================

    fun comandoExpirado(
        comando: ComandoArduino
    ): Boolean {

        val antiguedad =
            System.currentTimeMillis() -
                    comando.fechaSolicitud

        return antiguedad >= CADUCIDAD_MS ||
                antiguedad < 0L
    }
}
