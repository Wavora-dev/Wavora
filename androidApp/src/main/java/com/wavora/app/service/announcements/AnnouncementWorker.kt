package com.wavora.app.service.announcements

import com.wavora.app.R
import com.wavora.app.announcements.forLanguage
import kotlinx.coroutines.flow.first
import com.wavora.domain.manager.DataStoreManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.wavora.app.announcements.AnnouncementCenter
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.util.concurrent.TimeUnit

class AnnouncementWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params),
    KoinComponent {
    private val dataStore: DataStoreManager by inject()

    override suspend fun doWork(): Result {
        val context = applicationContext
        val isTv = context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
        AnnouncementCenter.refresh(if (isTv) "tv" else "android")
        val manager = NotificationManagerCompat.from(context)
        // Sin permiso no se anotan como enviados: saldrán cuando el usuario lo active.
        if (isTv || !manager.areNotificationsEnabled()) return Result.success()
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Wavora", NotificationManager.IMPORTANCE_DEFAULT),
        )
        val language = dataStore.language.first()
        AnnouncementCenter.claimNew(dataStore).forEach { item ->
            val title = item.title.forLanguage(language)
            val message = item.message.forLanguage(language)
            val intent =
                if (item.url.isNotEmpty()) {
                    Intent(Intent.ACTION_VIEW, Uri.parse(item.url))
                } else {
                    context.packageManager.getLaunchIntentForPackage(context.packageName)
                }
            val pending =
                intent?.let {
                    PendingIntent.getActivity(
                        context,
                        item.id.hashCode(),
                        it,
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    )
                }
            val notification =
                NotificationCompat
                    .Builder(context, CHANNEL)
                    .setSmallIcon(R.drawable.ic_notification_w) // ícono blanco de la barra de estado
                    .setContentTitle(title)
                    .setContentText(message)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(message))
                    .setContentIntent(pending)
                    .setAutoCancel(true)
                    .build()
            try {
                manager.notify(item.id.hashCode(), notification)
            } catch (_: SecurityException) {
                // El permiso se revocó justo ahora.
            }
        }
        return Result.success()
    }

    companion object {
        private const val CHANNEL = "wavora_news"

        /** Una revisión al abrir la app y otra cada 3 horas, aunque esté cerrada. */
        fun schedule(context: Context) {
            val network = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
            val work = WorkManager.getInstance(context)
            work.enqueueUniqueWork(
                "announcements_now",
                ExistingWorkPolicy.KEEP,
                OneTimeWorkRequestBuilder<AnnouncementWorker>().setConstraints(network).build(),
            )
            work.enqueueUniquePeriodicWork(
                "announcements",
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<AnnouncementWorker>(3, TimeUnit.HOURS).setConstraints(network).build(),
            )
        }
    }
}
