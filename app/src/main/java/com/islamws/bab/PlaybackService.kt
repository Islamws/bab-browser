package com.islamws.bab

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.IBinder
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.core.app.NotificationCompat

/**
 * The sound a page is making, with a way to stop it from the shade.
 *
 * A WebView can keep a video playing with the app behind him and nothing on
 * screen to say so. This service exists only while a page is making sound: it
 * carries a media session with play, pause, back, forward and stop, the page's
 * own title and artwork, and the position, so the shade and the lock screen
 * show what is playing and can stop it. When the last page stops or is muted,
 * the service stops and the notification goes with it.
 */
class PlaybackService : Service() {

    companion object {
        const val ACTION_UPDATE = "com.islamws.bab.action.PLAYBACK_UPDATE"
        const val ACTION_STOP = "com.islamws.bab.action.PLAYBACK_STOP"
        const val ACTION_COMMAND = "com.islamws.bab.action.PLAYBACK_COMMAND"
        const val EXTRA_COMMAND = "command"
        const val CHANNEL = "playing"
        const val NOTIFICATION_ID = 41

        const val CMD_PLAY = "play"
        const val CMD_PAUSE = "pause"
        const val CMD_STOP = "stop"
        const val CMD_BACK = "back"
        const val CMD_FORWARD = "forward"

        /** Set by the screen: it is the only thing that can talk to a page. */
        @Volatile
        var commands: ((String) -> Unit)? = null

        fun update(
            context: Context,
            title: String,
            host: String,
            artwork: String?,
            playing: Boolean,
            position: Long,
            duration: Long
        ) {
            try {
                val intent = Intent(context, PlaybackService::class.java)
                    .setAction(ACTION_UPDATE)
                    .putExtra("title", title)
                    .putExtra("host", host)
                    .putExtra("art", artwork)
                    .putExtra("playing", playing)
                    .putExtra("position", position)
                    .putExtra("duration", duration)
                androidx.core.content.ContextCompat.startForegroundService(context, intent)
            } catch (e: Throwable) {
                CrashLog.record(context, "starting playback controls", e)
            }
        }

        fun stop(context: Context) {
            try {
                context.startService(
                    Intent(context, PlaybackService::class.java).setAction(ACTION_STOP)
                )
            } catch (e: Throwable) {
                // The service is not running; nothing to stop.
            }
        }
    }

    private var session: MediaSessionCompat? = null
    private var playing = false
    private var title = ""
    private var host = ""
    private var artwork: String? = null
    private var position = 0L
    private var duration = 0L
    private var focus: AudioFocusRequest? = null
    private var pausedByPhone = false
    private var noisy: BroadcastReceiver? = null

    override fun onCreate() {
        super.onCreate()
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager?.createNotificationChannel(
                NotificationChannel(CHANNEL, "Playing", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Sound from a page, with play, pause and stop"
                    setShowBadge(false)
                }
            )
        }
        session = MediaSessionCompat(this, "Bab").apply {
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() = send(CMD_PLAY)
                override fun onPause() = send(CMD_PAUSE)
                override fun onStop() = send(CMD_STOP)
                override fun onSkipToPrevious() = send(CMD_BACK)
                override fun onSkipToNext() = send(CMD_FORWARD)
                override fun onSeekTo(pos: Long) {
                    commands?.invoke("seek:" + pos)
                }
            })
            isActive = true
        }
        noisy = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                // Headphones out: the sound stops rather than shouting in a room.
                if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) send(CMD_PAUSE)
            }
        }
        try {
            registerReceiver(noisy, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
        } catch (e: Throwable) {
            // A missing receiver only costs the unplug case.
        }
    }

    /**
     * The sound asks for the phone's ear. A call or another app taking it pauses
     * the page; when it comes back, so does the page, but only if the pause was
     * the phone's doing and not his.
     */
    private fun takeFocus() {
        try {
            val manager = getSystemService(AudioManager::class.java) ?: return
            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                        .build()
                )
                .setOnAudioFocusChangeListener { change ->
                    when (change) {
                        AudioManager.AUDIOFOCUS_LOSS -> send(CMD_PAUSE)
                        AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                            pausedByPhone = true
                            send(CMD_PAUSE)
                        }
                        AudioManager.AUDIOFOCUS_GAIN -> if (pausedByPhone) {
                            pausedByPhone = false
                            send(CMD_PLAY)
                        }
                    }
                }
                .build()
            focus = request
            manager.requestAudioFocus(request)
        } catch (e: Throwable) {
            CrashLog.record(this, "asking for the phone's sound", e)
        }
    }

    private fun dropFocus() {
        try {
            focus?.let { getSystemService(AudioManager::class.java)?.abandonAudioFocusRequest(it) }
        } catch (e: Throwable) {
            // Nothing held.
        }
        focus = null
    }

    private fun send(command: String) {
        commands?.invoke(command)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                quit()
                return START_NOT_STICKY
            }
            ACTION_COMMAND -> {
                intent.getStringExtra(EXTRA_COMMAND)?.let { send(it) }
                return START_NOT_STICKY
            }
        }
        val nowTitle = intent?.getStringExtra("title").orEmpty()
        if (nowTitle.isNotBlank()) title = nowTitle
        intent?.getStringExtra("host")?.let { host = it }
        intent?.getStringExtra("art")?.let { artwork = it }
        playing = intent?.getBooleanExtra("playing", playing) ?: playing
        position = intent?.getLongExtra("position", position) ?: position
        duration = intent?.getLongExtra("duration", duration) ?: duration

        if (!playing) {
            // Muted or finished: the notification has no reason to exist.
            quit()
            return START_NOT_STICKY
        }
        takeFocus()
        start(notification())
        return START_NOT_STICKY
    }

    private fun start(notification: Notification) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Throwable) {
            CrashLog.record(this, "showing the playing notification", e)
        }
    }

    private fun notification(): Notification {
        val where = if (host.isNotBlank()) host else "Bab"
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(title.ifBlank { "Playing" })
            .setContentText(where)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(android.R.drawable.ic_media_rew, "Back 10 seconds", action(CMD_BACK))
            .addAction(android.R.drawable.ic_media_pause, "Pause", action(CMD_PAUSE))
            .addAction(android.R.drawable.ic_media_ff, "Forward 30 seconds", action(CMD_FORWARD))
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", action(CMD_STOP))
        if (duration > 0) {
            builder.setProgress(1000, ((position * 1000) / duration).toInt().coerceIn(0, 1000), false)
        }
        // The site's own icon, when Bab already has it.
        val where2 = Urls.host(host)
        val icon = if (where2.isNotBlank()) Favicons.cached(this, where2) else null
        if (icon != null) builder.setLargeIcon(icon)
        val notification = builder.build()
        try {
            session?.setMetadata(
                MediaMetadataCompat.Builder()
                    .putString(MediaMetadataCompat.METADATA_KEY_TITLE, title.ifBlank { "Playing" })
                    .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, where)
                    .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, duration)
                    .build()
            )
            session?.setPlaybackState(
                PlaybackStateCompat.Builder()
                    .setActions(
                        PlaybackStateCompat.ACTION_PLAY or PlaybackStateCompat.ACTION_PAUSE or
                            PlaybackStateCompat.ACTION_STOP or PlaybackStateCompat.ACTION_SEEK_TO or
                            PlaybackStateCompat.ACTION_SKIP_TO_NEXT or PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS
                    )
                    .setState(PlaybackStateCompat.STATE_PLAYING, position, 1f)
                    .build()
            )
        } catch (e: Throwable) {
            CrashLog.record(this, "updating the media session", e)
        }
        return notification
    }

    private fun action(command: String): PendingIntent = PendingIntent.getService(
        this,
        command.hashCode(),
        Intent(this, PlaybackService::class.java)
            .setAction(ACTION_COMMAND)
            .putExtra(EXTRA_COMMAND, command),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun quit() {
        dropFocus()
        try {
            session?.isActive = false
        } catch (e: Throwable) {
            // Already gone.
        }
        try {
            stopForeground(true)
        } catch (e: Throwable) {
            // Nothing showing.
        }
        stopSelf()
    }

    override fun onDestroy() {
        try {
            noisy?.let { unregisterReceiver(it) }
        } catch (e: Throwable) {
            // Never registered.
        }
        try {
            session?.release()
        } catch (e: Throwable) {
            // Already released.
        }
        session = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
