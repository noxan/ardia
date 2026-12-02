package com.ardia.browser

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.IBinder
import android.os.SystemClock
import android.util.Log

object BackgroundProbe {
    @Volatile var keepsPagesRunning = false
    @Volatile var startsServiceOnLeave = false
    const val TAG = "ARDIAPROBE"

    fun startService(context: Context, why: String) {
        val started = runCatching { context.startForegroundService(Intent(context, BackgroundProbeService::class.java).putExtra("why", why)) }
        Log.i(TAG, "startForegroundService why=$why ok=${started.isSuccess} error=${started.exceptionOrNull()}")
    }
}

class BackgroundProbeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            "com.ardia.probe.SET" -> {
                BackgroundProbe.keepsPagesRunning = intent.getBooleanExtra("keep", BackgroundProbe.keepsPagesRunning)
                BackgroundProbe.startsServiceOnLeave = intent.getBooleanExtra("serviceOnLeave", BackgroundProbe.startsServiceOnLeave)
            }
            "com.ardia.probe.START" -> BackgroundProbe.startService(context, "broadcast")
            "com.ardia.probe.STOP" -> context.stopService(Intent(context, BackgroundProbeService::class.java))
        }
        Log.i(BackgroundProbe.TAG, "receiver ${intent.action} keep=${BackgroundProbe.keepsPagesRunning} serviceOnLeave=${BackgroundProbe.startsServiceOnLeave}")
    }
}

class BackgroundProbeService : Service() {
    private var session: MediaSession? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("probe-media", "Probe media", NotificationManager.IMPORTANCE_LOW))
        val media = session ?: MediaSession(this, "ardia-probe").also { session = it }
        media.setMetadata(MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, "Probe page").putString(MediaMetadata.METADATA_KEY_ARTIST, "localhost").build())
        media.setPlaybackState(PlaybackState.Builder().setState(PlaybackState.STATE_PLAYING, 0, 1f, SystemClock.elapsedRealtime()).setActions(PlaybackState.ACTION_PLAY_PAUSE).build())
        media.isActive = true
        val notification = Notification.Builder(this, "probe-media")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("Probe page")
            .setStyle(Notification.MediaStyle().setMediaSession(media.sessionToken))
            .build()
        val result = runCatching { startForeground(4242, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK) }
        Log.i(BackgroundProbe.TAG, "startForeground why=${intent?.getStringExtra("why")} ok=${result.isSuccess} error=${result.exceptionOrNull()} notificationsEnabled=${manager.areNotificationsEnabled()}")
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        session?.release()
        session = null
        Log.i(BackgroundProbe.TAG, "service destroyed")
        super.onDestroy()
    }
}
