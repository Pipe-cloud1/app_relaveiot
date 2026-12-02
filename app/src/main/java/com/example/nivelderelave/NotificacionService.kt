
package com.example.nivelderelave

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

class NotificacionService(context: Context) {

    private val context = context.applicationContext

    companion object {
        const val CANAL_ID = "alertas_criticas"
        const val CANAL_NOMBRE = "Alertas de nivel crítico"
        const val NOTIFICACION_ID = 1001
    }

    init {
        crearCanal()
    }

    // =====================================
    // CREAR CANAL DE NOTIFICACIONES
    // =====================================

    private fun crearCanal() {

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {

            val canal = NotificationChannel(
                CANAL_ID,
                CANAL_NOMBRE,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {

                description =
                    "Alertas de nivel crítico del depósito"

                enableVibration(true)
                enableLights(true)
                lightColor = android.graphics.Color.RED
            }

            val manager = context.getSystemService(
                Context.NOTIFICATION_SERVICE
            ) as NotificationManager

            manager.createNotificationChannel(canal)
        }
    }

    // =====================================
    // VERIFICAR PERMISO
    // =====================================

    fun tienePermiso(): Boolean {

        if (Build.VERSION.SDK_INT >= 33) {

            if (
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                return false
            }
        }

        return NotificationManagerCompat
            .from(context)
            .areNotificationsEnabled()
    }

    // =====================================
    // MOSTRAR ALERTA CRITICA
    // =====================================

    fun mostrarAlertaCritica(
        nivel: Int,
        distancia: Double
    ): Boolean {

        // Validar medicion

        if (
            nivel !in 0..100 ||
            !distancia.isFinite() ||
            distancia !in 2.0..10.0
        ) {
            return false
        }

        if (!tienePermiso()) {
            return false
        }

        // Abrir aplicacion al tocar la notificacion

        val intent = Intent(
            context,
            MainActivity::class.java
        ).apply {

            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or
                    PendingIntent.FLAG_IMMUTABLE
        )

        val mensaje = """
            El depósito principal alcanzó un nivel crítico.

            Nivel: $nivel%
            Distancia: ${"%.1f".format(distancia)} cm
        """.trimIndent()

        // Construir notificacion

        val notificacion = NotificationCompat.Builder(
            context,
            CANAL_ID
        )
            .setSmallIcon(
                android.R.drawable.ic_dialog_alert
            )
            .setContentTitle("Alerta de nivel crítico")
            .setContentText("Nivel del relave: $nivel%")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText(mensaje)
            )
            .setPriority(
                NotificationCompat.PRIORITY_HIGH
            )
            .setCategory(
                NotificationCompat.CATEGORY_ALARM
            )
            .setVisibility(
                NotificationCompat.VISIBILITY_PRIVATE
            )
            .setDefaults(
                NotificationCompat.DEFAULT_ALL
            )
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        // Mostrar notificacion

        return try {

            NotificationManagerCompat
                .from(context)
                .notify(
                    NOTIFICACION_ID,
                    notificacion
                )

            true

        } catch (e: SecurityException) {

            false
        }
    }

    // =====================================
    // ELIMINAR NOTIFICACION
    // =====================================

    fun cancelarAlerta() {

        NotificationManagerCompat
            .from(context)
            .cancel(NOTIFICACION_ID)
    }
}
