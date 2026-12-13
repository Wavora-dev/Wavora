package com.wavora.app.ui.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.wavora.app.ui.theme.LocalAppTypography
import com.wavora.domain.manager.DataStoreManager
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import wavora.composeapp.generated.resources.Res
import wavora.composeapp.generated.resources.audio_output
import wavora.composeapp.generated.resources.audio_output_default
import wavora.composeapp.generated.resources.audio_output_help

/** La lista la publica el reproductor VLC en DataStore, una línea "id<TAB>nombre" por dispositivo. */
@Composable
fun AudioOutputSetting() {
    val dataStore = koinInject<DataStoreManager>()
    val scope = rememberCoroutineScope()
    val list by remember { dataStore.getString("audio_output_devices") }.collectAsState(initial = null)
    val selected by remember { dataStore.getString("audio_output_device") }.collectAsState(initial = null)
    val default = stringResource(Res.string.audio_output_default)
    val devices =
        listOf("" to default) +
            list.orEmpty().lines().filter { '\t' in it }.map { it.substringBefore('\t') to it.substringAfter('\t') }
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(stringResource(Res.string.audio_output), style = LocalAppTypography.current.labelMedium, color = Color.White)
        Text(stringResource(Res.string.audio_output_help), style = LocalAppTypography.current.bodySmall)
        devices.forEach { (id, label) ->
            val select: () -> Unit = { scope.launch { dataStore.putString("audio_output_device", id) } }
            Row(Modifier.fillMaxWidth().clickable(onClick = select), verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected = selected.orEmpty() == id, onClick = select)
                Text(label, style = LocalAppTypography.current.bodyMedium, color = Color.White)
            }
        }
    }
}
