package com.bekode.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.bekode.app.agent.NotificationActionReceiver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

object RuntimeNotifier {
    private val activeTasks = ConcurrentHashMap<String, Pair<String, Int?>>()
    private val cancelHooks = ConcurrentHashMap<String, () -> Unit>()

    private val _status = MutableStateFlow("")
    val status: StateFlow<String> = _status

    private val _progress = MutableStateFlow<Int?>(null)
    val progress: StateFlow<Int?> = _progress

    @Volatile
    var onCancelRequested: (() -> Unit)? = null

    fun update(text: String, progressPercent: Int? = null, taskKey: String = "default") {
        activeTasks[taskKey] = text to progressPercent
        _status.value = text
        _progress.value = progressPercent
    }

    fun registerCancel(taskKey: String, hook: () -> Unit) {
        cancelHooks[taskKey] = hook
    }

    fun clearTask(taskKey: String) {
        activeTasks.remove(taskKey)
        cancelHooks.remove(taskKey)
        val next = activeTasks.entries.lastOrNull()
        if (next != null) {
            _status.value = next.value.first
            _progress.value = next.value.second
        } else {
            _status.value = ""
            _progress.value = null
        }
    }

    fun hasActiveTasks(): Boolean = activeTasks.isNotEmpty()

    fun requestCancel() {
        cancelHooks.values.toList().forEach { runCatching { it() } }
        onCancelRequested?.invoke()
    }
}

class AgentService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        createChannel()
        startForeground(
            NOTIFICATION_ID,
            buildNotification(RuntimeNotifier.status.value.ifBlank { getString(R.string.notif_agent_running) }, RuntimeNotifier.progress.value),
        )
        scope.launch {
            combine(RuntimeNotifier.status, RuntimeNotifier.progress) { text, prog -> text to prog }
                .collect { (text, prog) ->
                    val nm = getSystemService(NotificationManager::class.java)
                    val msg = text.ifBlank { getString(R.string.notif_agent_running) }
                    nm?.notify(NOTIFICATION_ID, buildNotification(msg, prog))
                }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            RuntimeNotifier.requestCancel()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun createChannel() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_agent),
                NotificationManager.IMPORTANCE_LOW,
            )
        )
    }

    private fun buildNotification(text: String, progressPercent: Int?): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val cancelIntent = PendingIntent.getBroadcast(
            this, 1,
            Intent(this, NotificationActionReceiver::class.java).setAction(NotificationActionReceiver.ACTION_CANCEL),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setContentIntent(openIntent)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .addAction(0, getString(R.string.action_cancel), cancelIntent)

        if (progressPercent != null) {
            builder.setProgress(100, progressPercent.coerceIn(0, 100), false)
        } else {
            builder.setProgress(100, 0, true)
        }
        return builder.build()
    }

    companion object {
        const val CHANNEL_ID = "mpifor_work"
        const val NOTIFICATION_ID = 9201
        const val ACTION_STOP = "com.bekode.app.STOP_WORK"

        fun start(context: Context, status: String, progressPercent: Int? = null, taskKey: String = "default") {
            RuntimeNotifier.update(status, progressPercent, taskKey)
            runCatching {
                ContextCompat.startForegroundService(context, Intent(context, AgentService::class.java))
            }
        }

        fun stop(context: Context, taskKey: String = "default") {
            RuntimeNotifier.clearTask(taskKey)
            if (!RuntimeNotifier.hasActiveTasks()) {
                runCatching { context.stopService(Intent(context, AgentService::class.java)) }
            }
        }
    }
}
