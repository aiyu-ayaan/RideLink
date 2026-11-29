package com.aiyu.ridelink.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.aiyu.ridelink.MainActivity
import com.aiyu.ridelink.core.backup.BackupRepository
import com.aiyu.ridelink.ui.OPEN_BACKUP
import com.aiyu.ridelink.ui.R
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Tells the rider when a scheduled backup stopped on a conflict, which otherwise only shows in Settings, Backup.
 * The notification opens that page and goes away once the conflict is resolved.
 */
@Singleton
class BackupNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
    private val backup: BackupRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var started = false

    fun start() {
        if (started) return
        started = true
        // Undispatched: subscribed before a WorkManager run in this fresh process can emit.
        scope.launch(start = CoroutineStart.UNDISPATCHED) { backup.unattendedConflict.collect { post() } }
        scope.launch {
            backup.status.map { it.conflict != null }.distinctUntilChanged().collect { open ->
                if (!open) context.getSystemService(NotificationManager::class.java)?.cancel(ID)
            }
        }
    }

    private fun post() {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.channel_backup), NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(
            context, ID,
            Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN, OPEN_BACKUP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val text = context.getString(R.string.notify_backup_conflict_body)
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_ridelink)
            .setContentTitle(context.getString(R.string.notify_backup_conflict_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(ID, n) }
    }

    private companion object {
        const val CHANNEL = "backup"
        const val ID = 30
    }
}
