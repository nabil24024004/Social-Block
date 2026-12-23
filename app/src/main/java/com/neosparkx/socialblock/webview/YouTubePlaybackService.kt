package com.neosparkx.socialblock.webview

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.core.app.NotificationCompat
import androidx.media.app.NotificationCompat.MediaStyle
import com.neosparkx.socialblock.MainActivity
import com.neosparkx.socialblock.R
import com.neosparkx.socialblock.SocialBlockApplication
import com.neosparkx.socialblock.i18n.trCtx
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Foreground MediaPlayback service enabling background YouTube audio playback inside SocialBlock
 * with lock-screen media controls and MediaSession integration.
 */
class YouTubePlaybackService : Service() {

    private var mediaSession: MediaSessionCompat? = null

    override fun onCreate() {
        super.onCreate()
        mediaSession = MediaSessionCompat(this, "SocialBlockYT").apply {
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() {
                    _isPlaying.value = true
                    mediaControlCallback?.invoke(ControlCommand.PLAY)
                    updateNotification()
                }

                override fun onPause() {
                    _isPlaying.value = false
                    mediaControlCallback?.invoke(ControlCommand.PAUSE)
                    updateNotification()
                }

                override fun onStop() {
                    mediaControlCallback?.invoke(ControlCommand.STOP)
                    stopPlaybackService()
                }
            })
            isActive = true
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) {
            _isActive.value = false
            stopSelf()
            return START_NOT_STICKY
        }
        when (intent.action) {
            ACTION_STOP -> {
                mediaControlCallback?.invoke(ControlCommand.STOP)
                stopPlaybackService()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE -> {
                val next = !_isPlaying.value
                _isPlaying.value = next
                mediaControlCallback?.invoke(if (next) ControlCommand.PLAY else ControlCommand.PAUSE)
                updateNotification()
                return START_NOT_STICKY
            }
            else -> {
                val title = intent.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() } ?: "YouTube Audio"
                val channel = intent.getStringExtra(EXTRA_CHANNEL)?.takeIf { it.isNotBlank() } ?: "SocialBlock"
                _currentTitle.value = title
                _currentChannel.value = channel
                _isPlaying.value = intent.getBooleanExtra(EXTRA_PLAYING, true)
                _isActive.value = true

                val notif = buildNotification()
                val started = runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        startForeground(
                            NOTIFICATION_ID,
                            notif,
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                        )
                    } else {
                        startForeground(NOTIFICATION_ID, notif)
                    }
                    true
                }.getOrDefault(false)
                if (!started) {
                    _isActive.value = false
                    stopSelf()
                    return START_NOT_STICKY
                }
                updateMediaSessionState()
                return START_NOT_STICKY
            }
        }
    }

    private fun updateMediaSessionState() {
        val state = if (_isPlaying.value) PlaybackStateCompat.STATE_PLAYING else PlaybackStateCompat.STATE_PAUSED
        mediaSession?.setPlaybackState(
            PlaybackStateCompat.Builder()
                .setActions(
                    PlaybackStateCompat.ACTION_PLAY or
                        PlaybackStateCompat.ACTION_PAUSE or
                        PlaybackStateCompat.ACTION_PLAY_PAUSE or
                        PlaybackStateCompat.ACTION_STOP
                )
                .setState(state, PlaybackStateCompat.PLAYBACK_POSITION_UNKNOWN, 1f)
                .build()
        )
        mediaSession?.setMetadata(
            MediaMetadataCompat.Builder()
                .putString(MediaMetadataCompat.METADATA_KEY_TITLE, _currentTitle.value)
                .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, _currentChannel.value)
                .build()
        )
    }

    private fun updateNotification() {
        updateMediaSessionState()
        val nm = getSystemService(android.app.NotificationManager::class.java)
        nm?.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val toggleIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, YouTubePlaybackService::class.java).setAction(ACTION_TOGGLE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, YouTubePlaybackService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val playPauseLabel = trCtx(this, if (_isPlaying.value) "Pause" else "Play")
        val style = MediaStyle()
            .setMediaSession(mediaSession?.sessionToken)
            .setShowActionsInCompactView(0, 1)

        return NotificationCompat.Builder(this, SocialBlockApplication.CHANNEL_YT_PLAYBACK)
            .setSmallIcon(R.drawable.ic_notification_shield)
            .setContentTitle(_currentTitle.value)
            .setContentText(_currentChannel.value)
            .setContentIntent(openIntent)
            .setOngoing(_isPlaying.value)
            .setStyle(style)
            .addAction(0, playPauseLabel, toggleIntent)
            .addAction(0, trCtx(this, "Close"), stopIntent)
            .build()
    }

    private fun stopPlaybackService() {
        _isActive.value = false
        _isPlaying.value = false
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    override fun onDestroy() {
        _isActive.value = false
        _isPlaying.value = false
        runCatching { mediaSession?.release() }
        mediaSession = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    enum class ControlCommand { PLAY, PAUSE, STOP }

    companion object {
        const val ACTION_START = "com.neosparkx.socialblock.YT_START"
        const val ACTION_TOGGLE = "com.neosparkx.socialblock.YT_TOGGLE"
        const val ACTION_STOP = "com.neosparkx.socialblock.YT_STOP"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_CHANNEL = "extra_channel"
        const val EXTRA_PLAYING = "extra_playing"
        private const val NOTIFICATION_ID = 4202

        @Volatile
        var mediaControlCallback: ((ControlCommand) -> Unit)? = null

        private val _isActive = MutableStateFlow(false)
        val isActive: StateFlow<Boolean> = _isActive.asStateFlow()

        private val _isPlaying = MutableStateFlow(false)
        val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

        private val _currentTitle = MutableStateFlow("YouTube Audio")
        val currentTitle: StateFlow<String> = _currentTitle.asStateFlow()

        private val _currentChannel = MutableStateFlow("SocialBlock")
        val currentChannel: StateFlow<String> = _currentChannel.asStateFlow()

        fun startOrUpdate(context: Context, title: String, channel: String = "YouTube", playing: Boolean = true) {
            val intent = Intent(context, YouTubePlaybackService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_CHANNEL, channel)
                putExtra(EXTRA_PLAYING, playing)
            }
            runCatching { context.startForegroundService(intent) }
        }

        fun stop(context: Context) {
            runCatching {
                context.startService(Intent(context, YouTubePlaybackService::class.java).setAction(ACTION_STOP))
            }
        }
    }
}
