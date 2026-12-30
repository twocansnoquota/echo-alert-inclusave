package com.inclusave.echoalert

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

/**
 * Keeps the ambient sound listener running when the app is in the background or the screen is off.
 * Start it with [begin] from a foreground screen, after the user has granted the microphone permission.
 * Audio is analysed on the phone only and is never recorded or sent anywhere.
 */
class AmbientListenerService : Service() {

    override fun onCreate() {
        super.onCreate()
        val channel = NotificationChannel(CHANNEL_ID, "Listening for alarms", NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle("Echo Alert is listening for alarms")
            .setContentText("Sound is analysed on this phone only. Tap to open.")
            .setContentIntent(open)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        AmbientSoundListener.start(applicationContext)
        return START_STICKY
    }

    override fun onDestroy() {
        AmbientSoundListener.stop()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "echo_listener"
        private const val NOTIFICATION_ID = 41

        /** Starts listening in a foreground service. Without the microphone permission it only sets the status text. */
        fun begin(context: Context) {
            if (!AmbientSoundListener.hasMicPermission(context)) {
                AmbientSoundListener.start(context)
                return
            }
            ContextCompat.startForegroundService(context, Intent(context, AmbientListenerService::class.java))
        }

        /** Stops listening and removes the notification. */
        fun end(context: Context) {
            AmbientSoundListener.stop()
            context.stopService(Intent(context, AmbientListenerService::class.java))
        }
    }
}
