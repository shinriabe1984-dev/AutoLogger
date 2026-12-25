package com.brainscratch.audiologger.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.brainscratch.audiologger.data.LoggerPrefs
import com.brainscratch.audiologger.upload.UploaderFactory
import kotlinx.coroutines.*
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class RecordingService : Service() {

    companion object {
        const val ACTION_START = "ACTION_START"
        const val ACTION_STOP = "ACTION_STOP"
        private const val CHANNEL_ID = "autologger_channel"
        private const val NOTIF_ID = 1001

        fun start(context: Context) {
            val i = Intent(context, RecordingService::class.java).setAction(ACTION_START)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(i)
            } else {
                context.startService(i)
            }
        }

        fun stop(context: Context) {
            context.startService(Intent(context, RecordingService::class.java).setAction(ACTION_STOP))
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var recorder: MediaRecorder? = null
    private var currentFile: File? = null
    private var cycleJob: Job? = null
    private lateinit var prefs: LoggerPrefs

    override fun onCreate() {
        super.onCreate()
        prefs = LoggerPrefs(this)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopLoopAndRecording()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                startForeground(NOTIF_ID, buildNotification("録音中 (${prefs.cycleMinutes}分サイクル / 00分境界)"))
                startCycleLoop()
                return START_STICKY
            }
        }
    }

    private fun millisUntilNextBoundary(cycleMinutes: Int): Long {
        val cycleMs = cycleMinutes.coerceAtLeast(1) * 60_000L
        val now = System.currentTimeMillis()

        if (cycleMinutes == 60) {
            val cal = Calendar.getInstance().apply {
                timeInMillis = now
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                add(Calendar.HOUR_OF_DAY, 1)
            }
            return (cal.timeInMillis - now).coerceAtLeast(1_000L)
        }

        val nextEpoch = ((now / cycleMs) + 1) * cycleMs
        return (nextEpoch - now).coerceAtLeast(1_000L)
    }

    private fun startCycleLoop() {
        cycleJob?.cancel()
        cycleJob = scope.launch {
            while (isActive) {
                startNewSegment()
                val waitMs = millisUntilNextBoundary(prefs.cycleMinutes)
                delay(waitMs)
                val finished = stopCurrentSegment()
                finished?.let { file ->
                    UploaderFactory.create(prefs.uploadDestination).onSegmentCompleted(file)
                }
            }
        }
    }

    private fun startNewSegment(): File {
        stopCurrentSegment()

        val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(Date())
        val outFile = File(prefs.getOutputDir(this), "log_$stamp.m4a")
        currentFile = outFile

        val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val btDevice = findBluetoothInputDevice(audioManager)

        val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(this)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }

        mr.apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setAudioChannels(1)
            setAudioSamplingRate(16000)
            setAudioEncodingBitRate(64_000)
            setOutputFile(outFile.absolutePath)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && btDevice != null) {
                setPreferredDevice(btDevice)
            }
            prepare()
            start()
        }
        recorder = mr
        return outFile
    }

    private fun stopCurrentSegment(): File? {
        val mr = recorder ?: return null
        recorder = null
        return try {
            mr.stop()
            mr.release()
            currentFile
        } catch (_: Exception) {
            runCatching { mr.release() }
            null
        } finally {
            currentFile = null
        }
    }

    private fun stopLoopAndRecording() {
        cycleJob?.cancel()
        cycleJob = null
        scope.launch {
            val finished = stopCurrentSegment()
            finished?.let {
                UploaderFactory.create(prefs.uploadDestination).onSegmentCompleted(it)
            }
        }
    }

    private fun findBluetoothInputDevice(audioManager: AudioManager): AudioDeviceInfo? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return null
        val inputs = audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS)
        return inputs.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    it.type == AudioDeviceInfo.TYPE_BLE_HEADSET)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                CHANNEL_ID,
                "AutoLogger Recording",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
    }

    private fun buildNotification(text: String): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("AutoLogger")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .build()

    override fun onDestroy() {
        cycleJob?.cancel()
        stopCurrentSegment()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
