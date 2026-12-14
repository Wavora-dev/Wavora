package com.wavora.app.ui.component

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
    val items by AnnouncementCenter.items.collectAsState()
    val dataStore = koinInject<DataStoreManager>()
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

/** Punto rojo sobre la campana cuando hay avisos sin leer. */
@Composable
fun AnnouncementDot(modifier: Modifier = Modifier) {
    val items by AnnouncementCenter.items.collectAsState()
    val dataStore = koinInject<DataStoreManager>()
    val read by remember { dataStore.getString(AnnouncementCenter.readKey()) }.collectAsState(initial = null)
    val seen = read.orEmpty().split(',').toSet()
    if (items.any { it.id !in seen }) {
        Box(modifier.padding(6.dp).size(9.dp).background(Color.Red, CircleShape))
    }
}
