package com.wavora.app.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.wavora.app.expect.ui.rememberImageSaver
import com.wavora.app.expect.ui.toByteArray
import com.wavora.app.ui.theme.LocalAppTypography
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import wavora.composeapp.generated.resources.Res
import wavora.composeapp.generated.resources.close
import wavora.composeapp.generated.resources.save
import wavora.composeapp.generated.resources.saved

private const val MAX_LINES = 6

/** Elegir versos y guardarlos como una tarjeta en imagen. */
@Composable
fun LyricsShareDialog(
    lines: List<String>,
    songInfo: String,
    onDismiss: () -> Unit,
) {
    var selected by remember(lines) { mutableStateOf(emptySet<Int>()) }
    var savedOk by remember { mutableStateOf(false) }
    val layer = rememberGraphicsLayer()
    val scope = rememberCoroutineScope()
    val saveImage = rememberImageSaver { savedOk = it }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier =
                Modifier
                    .widthIn(max = 380.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF1C1B22))
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
        ) {
            // Lo que se dibuja dentro de este bloque es lo que se guarda.
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .drawWithContent {
                            layer.record { this@drawWithContent.drawContent() }
                            drawLayer(layer)
                        }.background(Brush.linearGradient(listOf(Color(0xFF4A2A8A), Color(0xFF0D3B55))))
                        .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                selected.sorted().forEach { index ->
                    Text(lines[index], style = LocalAppTypography.current.headlineMedium, color = Color.White)
                }
                Spacer(Modifier.height(8.dp))
                Text(songInfo, style = LocalAppTypography.current.bodyMedium, color = Color.White.copy(alpha = 0.8f))
                Text("Wavora", style = LocalAppTypography.current.bodySmall, color = Color.White.copy(alpha = 0.6f))
            }
            Spacer(Modifier.height(12.dp))
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 220.dp)) {
                itemsIndexed(lines) { index, line ->
                    val isSelected = index in selected
                    Text(
                        text = if (isSelected) "✓ $line" else line,
                        style = LocalAppTypography.current.bodyMedium,
                        color = if (isSelected) Color.White else Color.Gray,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    savedOk = false
                                    selected =
                                        when {
                                            isSelected -> selected - index
                                            selected.size < MAX_LINES -> selected + index
                                            else -> selected
                                        }
                                }.padding(vertical = 6.dp),
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text(stringResource(Res.string.close)) }
                TextButton(
                    enabled = selected.isNotEmpty(),
                    onClick = {
                        scope.launch {
                            layer.toImageBitmap().toByteArray()?.let { bytes ->
                                saveImage("Wavora-letra-${bytes.contentHashCode().toUInt()}.jpg", bytes)
                            }
                        }
                    },
                ) {
                    Text(stringResource(if (savedOk) Res.string.saved else Res.string.save))
                }
            }
        }
    }
}
