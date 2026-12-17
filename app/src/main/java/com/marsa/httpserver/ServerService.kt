package com.marsa.httpserver

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat

class ServerService : Service() {

    private var httpServer: MarsaHttpServer? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopServer()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val uriStr = intent?.getStringExtra(EXTRA_FOLDER_URI)
        val port = intent?.getIntExtra(EXTRA_PORT, 8080) ?: 8080
        val token = intent?.getStringExtra(EXTRA_TOKEN) ?: ServerStateHolder.state.value.token

        if (uriStr.isNullOrBlank()) {
            ServerStateHolder.update { it.copy(errorMessage = "Pilih folder terlebih dahulu.") }
            stopSelf()
            return START_NOT_STICKY
        }

        createNotificationChannel()
        val ip = NetworkUtils.getLocalIpAddress()
        startForeground(NOTIFICATION_ID, buildNotification("Aktif di http://$ip:$port"))

        try {
            httpServer?.stop()
            val server = MarsaHttpServer(this, Uri.parse(uriStr), port, token)
            server.start()
            httpServer = server

            val count = SafStorageManager(this, Uri.parse(uriStr)).countFilesRecursive()
            ServerStateHolder.update {
                it.copy(
                    isRunning = true,
                    ipAddress = ip,
                    port = port,
                    token = token,
                    fileCount = count,
                    errorMessage = null
                )
            }
        } catch (e: Exception) {
            ServerStateHolder.update {
                it.copy(isRunning = false, errorMessage = "Gagal menjalankan server: ${e.message}")
            }
            stopSelf()
        }

        return START_STICKY
    }

    private fun stopServer() {
        httpServer?.stop()
        httpServer = null
        ServerStateHolder.update { it.copy(isRunning = false) }
    }

    override fun onDestroy() {
        stopServer()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "MARSA HTTP Server",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(text: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("MARSA HTTP Server")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "marsa_http_server_channel"
        const val NOTIFICATION_ID = 1001
        const val ACTION_START = "com.marsa.httpserver.START"
        const val ACTION_STOP = "com.marsa.httpserver.STOP"
        const val EXTRA_FOLDER_URI = "folder_uri"
        const val EXTRA_PORT = "port"
        const val EXTRA_TOKEN = "token"
    }
}