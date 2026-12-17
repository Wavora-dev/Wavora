package com.wavora.app.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.wavora.app.expect.isAutostartEnabled
import com.wavora.app.expect.isAutostartSupported
import com.wavora.app.expect.setAutostart
import com.wavora.app.ui.theme.LocalAppTypography
import org.jetbrains.compose.resources.stringResource
import wavora.composeapp.generated.resources.Res
import wavora.composeapp.generated.resources.autostart
import wavora.composeapp.generated.resources.autostart_help

@Composable
fun AutostartSetting() {
    if (!isAutostartSupported()) return
    var enabled by remember { mutableStateOf(isAutostartEnabled()) }
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(Res.string.autostart), style = LocalAppTypography.current.labelMedium, color = Color.White)
            Text(stringResource(Res.string.autostart_help), style = LocalAppTypography.current.bodySmall)
        }
        Switch(checked = enabled, onCheckedChange = {
            setAutostart(it)
            enabled = isAutostartEnabled()
        })
    }
}
