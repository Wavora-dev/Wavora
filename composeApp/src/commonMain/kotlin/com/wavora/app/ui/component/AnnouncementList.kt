package com.wavora.app.ui.component

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.wavora.domain.repository.CommonRepository
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.datetime.LocalDateTime
import com.wavora.app.announcements.forLanguage
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.remember
import com.wavora.domain.manager.DataStoreManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.wavora.app.Platform
import com.wavora.app.announcements.AnnouncementCenter
import com.wavora.app.expect.openUrl
import com.wavora.app.getPlatform
import com.wavora.app.ui.theme.LocalAppTypography
import org.koin.compose.koinInject

/** Avisos de Wavora, arriba en la pantalla de la campana. Verlos los marca como leídos. */
@Composable
fun AnnouncementList() {
    val all by AnnouncementCenter.items.collectAsState()
    val dataStore = koinInject<DataStoreManager>()
    val clearedIds by remember { dataStore.getString(AnnouncementCenter.clearedKey()) }.collectAsState(initial = "")
    val items = all.filter { it.id !in clearedIds.orEmpty().split(',') }
    LaunchedEffect(Unit) {
        AnnouncementCenter.refresh(if (getPlatform() == Platform.Desktop) "windows" else "android")
    }
    LaunchedEffect(items) { AnnouncementCenter.markRead(dataStore) }
    val language by remember { dataStore.language }.collectAsState(initial = "en")
    if (items.isEmpty()) return
    Column(Modifier.fillMaxWidth().heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
        items.forEach { item ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .clickable(enabled = item.url.isNotEmpty()) { openUrl(item.url) }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Text(item.title.forLanguage(language), style = LocalAppTypography.current.labelMedium, color = Color.White)
                Text(item.message.forLanguage(language), style = LocalAppTypography.current.bodySmall)
            }
        }
    }
}

/**
 * Círculo rojo con la cantidad de novedades sin leer: avisos de Wavora + nuevos lanzamientos de
 * artistas seguidos. Desaparece al abrir la pantalla de la campana.
 */
@Composable
fun NotificationBadge(modifier: Modifier = Modifier) {
    val dataStore = koinInject<DataStoreManager>()
    val commonRepository = koinInject<CommonRepository>()
    val all by AnnouncementCenter.items.collectAsState()
    val clearedIds by remember { dataStore.getString(AnnouncementCenter.clearedKey()) }.collectAsState(initial = "")
    val items = all.filter { it.id !in clearedIds.orEmpty().split(',') }
    val read by remember { dataStore.getString(AnnouncementCenter.readKey()) }.collectAsState(initial = null)
    val lastSeen by remember { dataStore.getString(NOTIFICATIONS_SEEN_KEY) }.collectAsState(initial = null)
    var refreshTick by remember { mutableStateOf(0) }
    val artistTimes by produceState(emptyList<LocalDateTime>(), refreshTick) {
        commonRepository.getAllNotifications().collect { value = it.orEmpty().map { n -> n.time } }
    }

    // Revisa los avisos al abrir la app y cada 15 minutos mientras esté abierta.
    LaunchedEffect(Unit) {
        while (true) {
            AnnouncementCenter.refresh(if (getPlatform() == Platform.Desktop) "windows" else "android")
            refreshTick++
            delay(15 * 60 * 1000L)
        }
    }
    // Primera vez con esta función: lo anterior cuenta como visto, no como novedad.
    LaunchedEffect(artistTimes, lastSeen) {
        if (lastSeen == null && artistTimes.isNotEmpty()) {
            dataStore.putString(NOTIFICATIONS_SEEN_KEY, artistTimes.max().toString())
        }
    }

    val seen = read.orEmpty().split(',').toSet()
    val seenTime = lastSeen?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }
    val count = items.count { it.id !in seen } + (seenTime?.let { t -> artistTimes.count { it > t } } ?: 0)
    if (count > 0) {
        Box(
            modifier.padding(4.dp).defaultMinSize(minWidth = 16.dp, minHeight = 16.dp).background(Color.Red, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (count > 99) "99+" else count.toString(),
                color = Color.White,
                fontSize = 10.sp,
                modifier = Modifier.padding(horizontal = 3.dp),
            )
        }
    }
}

const val NOTIFICATIONS_SEEN_KEY = "notifications_last_seen"
