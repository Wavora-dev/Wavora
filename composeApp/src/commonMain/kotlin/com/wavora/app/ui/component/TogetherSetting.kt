package com.wavora.app.ui.component

import com.wavora.domain.manager.DataStoreManager
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import com.wavora.domain.mediaservice.handler.MediaPlayerHandler
import com.wavora.domain.repository.SongRepository
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wavora.app.Platform
import com.wavora.app.expect.shareUrl
import com.wavora.app.getPlatform
import com.wavora.app.together.TogetherInvite
import com.wavora.app.together.TogetherSession
import com.wavora.app.together.TogetherState
import com.wavora.app.together.TogetherUser
import com.wavora.app.ui.theme.LocalAppTypography
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import wavora.composeapp.generated.resources.Res
import wavora.composeapp.generated.resources.together
import wavora.composeapp.generated.resources.together_name
import wavora.composeapp.generated.resources.together_create
import wavora.composeapp.generated.resources.together_code
import wavora.composeapp.generated.resources.together_join
import wavora.composeapp.generated.resources.together_room
import wavora.composeapp.generated.resources.together_host
import wavora.composeapp.generated.resources.together_guest
import wavora.composeapp.generated.resources.together_accept
import wavora.composeapp.generated.resources.together_reject
import wavora.composeapp.generated.resources.together_leave
import wavora.composeapp.generated.resources.together_connecting
import wavora.composeapp.generated.resources.together_notice
import wavora.composeapp.generated.resources.together_copy
import wavora.composeapp.generated.resources.together_copy_link
import wavora.composeapp.generated.resources.together_share
import wavora.composeapp.generated.resources.together_invite
import wavora.composeapp.generated.resources.together_reconnecting
import wavora.composeapp.generated.resources.together_make_host
import wavora.composeapp.generated.resources.together_kick
import wavora.composeapp.generated.resources.together_request_host
import wavora.composeapp.generated.resources.together_close_room
import wavora.composeapp.generated.resources.together_close_confirm
import wavora.composeapp.generated.resources.together_you
import wavora.composeapp.generated.resources.together_host_label
import wavora.composeapp.generated.resources.together_members
import wavora.composeapp.generated.resources.together_share_invite
import wavora.composeapp.generated.resources.together_you_host_line
import wavora.composeapp.generated.resources.together_listening_with
import wavora.composeapp.generated.resources.cancel
import wavora.composeapp.generated.resources.together_notice_pick
import wavora.composeapp.generated.resources.together_notice_dissolved
import wavora.composeapp.generated.resources.together_notice_kicked
import wavora.composeapp.generated.resources.together_notice_request_sent
import wavora.composeapp.generated.resources.together_notice_request_denied
import wavora.composeapp.generated.resources.together_host_request_banner

private val avatarColors =
    listOf(Color(0xFF7C4DFF), Color(0xFF00B8D4), Color(0xFFFF6D00), Color(0xFFE91E63), Color(0xFF43A047), Color(0xFF5C6BC0))

@Composable
fun TogetherSetting() {
    val player = koinInject<MediaPlayerHandler>()
    val songs = koinInject<SongRepository>()
    val state by TogetherSession.state.collectAsState()
    // El nombre se guarda: se escribe una vez y se puede cambiar cuando se quiera.
    val dataStore = koinInject<DataStoreManager>()
    val nameScope = rememberCoroutineScope()
    val savedName by remember { dataStore.getString("together_name") }.collectAsState(initial = null)
    var name by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(savedName) { if (name.isEmpty() && !savedName.isNullOrEmpty()) name = savedName.orEmpty() }
    var code by rememberSaveable { mutableStateOf(TogetherInvite.pendingCode.value) }
    val small = LocalAppTypography.current.bodySmall

    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(Res.string.together), style = LocalAppTypography.current.titleMedium, color = Color.White)
        if (state.message.isNotEmpty()) Text(state.message, style = small, color = Color(0xFFFFB4AB))
        if (state.reconnecting) Text(stringResource(Res.string.together_reconnecting), style = small)
        when {
            state.connecting -> {
                Text(stringResource(Res.string.together_connecting), style = small)
                TextButton(onClick = TogetherSession::leave) { Text(stringResource(Res.string.together_leave)) }
            }
            state.roomCode.isEmpty() -> {
                Text(stringResource(Res.string.together_notice), style = small)
                OutlinedTextField(
                    name,
                    {
                        name = it.take(24)
                        nameScope.launch { dataStore.putString("together_name", name.trim()) }
                    },
                    label = { Text(stringResource(Res.string.together_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    enabled = name.isNotBlank(),
                    onClick = { TogetherSession.create(name.trim(), player, songs) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(Res.string.together_create)) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        code,
                        { code = TogetherInvite.codeFrom(it) },
                        label = { Text(stringResource(Res.string.together_code)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(
                        enabled = name.isNotBlank() && code.length >= 4,
                        onClick = { TogetherSession.join(code, name.trim(), player, songs) },
                    ) { Text(stringResource(Res.string.together_join)) }
                }
            }
            else -> TogetherRoom(state)
        }
    }
}

@Composable
private fun TogetherRoom(state: TogetherState) {
    val clipboard = LocalClipboardManager.current
    val link = TogetherInvite.link(state.roomCode)
    val invite = stringResource(Res.string.together_invite, state.roomCode) + "\n" + link
    val shareTitle = stringResource(Res.string.together_share_invite)
    val small = LocalAppTypography.current.bodySmall
    val hostName = state.users.firstOrNull { it.id == state.hostId }?.name.orEmpty()
    var confirmClose by remember { mutableStateOf(false) }

    // Tarjeta con el código
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFF2B2838)).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(Res.string.together_code), style = small)
        Text(
            state.roomCode,
            color = Color.White,
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 6.sp,
        )
        Text(
            if (state.isHost) {
                stringResource(Res.string.together_you_host_line)
            } else {
                stringResource(Res.string.together_listening_with, hostName)
            },
            style = small,
        )
        // En columna y a lo ancho: lado a lado se achicaban y el texto se cortaba en varias líneas.
        Button(onClick = { shareUrl(shareTitle, invite) }, modifier = Modifier.fillMaxWidth()) {
            Text(
                stringResource(
                    if (getPlatform() == Platform.Desktop) Res.string.together_copy_link else Res.string.together_share_invite,
                ),
                maxLines = 1,
            )
        }
        OutlinedButton(onClick = { clipboard.setText(AnnotatedString(state.roomCode)) }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(Res.string.together_copy), maxLines = 1)
        }
    }

    // Miembros
    Text(stringResource(Res.string.together_members, state.users.size), style = LocalAppTypography.current.labelMedium, color = Color.White)
    state.users.sortedByDescending { it.id == state.hostId }.forEach { user ->
        MemberRow(user, isHost = user.id == state.hostId, isMe = user.id == state.myId, canManage = state.isHost && user.id != state.myId)
    }

    // Solicitudes para entrar
    state.requests.forEach { user ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(user.name, modifier = Modifier.weight(1f), color = Color.White)
            TextButton(onClick = { TogetherSession.approve(user.id) }) { Text(stringResource(Res.string.together_accept)) }
            TextButton(onClick = { TogetherSession.reject(user.id) }) { Text(stringResource(Res.string.together_reject)) }
        }
    }

    if (!state.isHost) {
        OutlinedButton(onClick = TogetherSession::requestHost, modifier = Modifier.fillMaxWidth()) {
            Text("👑 " + stringResource(Res.string.together_request_host))
        }
    }
    OutlinedButton(onClick = TogetherSession::leave, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(Res.string.together_leave))
    }
    if (state.isHost) {
        TextButton(onClick = { confirmClose = true }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(Res.string.together_close_room), color = Color(0xFFFF8A80))
        }
    }
    if (confirmClose) {
        AlertDialog(
            onDismissRequest = { confirmClose = false },
            title = { Text(stringResource(Res.string.together_close_room)) },
            text = { Text(stringResource(Res.string.together_close_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmClose = false
                    TogetherSession.closeRoom()
                }) { Text(stringResource(Res.string.together_close_room), color = Color(0xFFFF8A80)) }
            },
            dismissButton = { TextButton(onClick = { confirmClose = false }) { Text(stringResource(Res.string.cancel)) } },
        )
    }
}

@Composable
private fun MemberRow(
    user: TogetherUser,
    isHost: Boolean,
    isMe: Boolean,
    canManage: Boolean,
) {
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(avatarColors[(user.name.hashCode().and(0x7fffffff)) % avatarColors.size]),
            contentAlignment = Alignment.Center,
        ) {
            Text(user.name.firstOrNull()?.uppercase().orEmpty(), color = Color.White, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.size(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                (if (isHost) "👑 " else "") + user.name + if (isMe) " (${stringResource(Res.string.together_you)})" else "",
                color = Color.White,
                style = LocalAppTypography.current.bodyMedium,
            )
            if (isHost) Text(stringResource(Res.string.together_host_label), style = LocalAppTypography.current.bodySmall, color = Color(0xFFFFD54F))
        }
        if (canManage) {
            Box {
                TextButton(onClick = { menu = true }) { Text("⋮", color = Color.White, fontSize = 20.sp) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text(stringResource(Res.string.together_make_host)) }, onClick = {
                        menu = false
                        TogetherSession.transferHost(user.id)
                    })
                    DropdownMenuItem(text = { Text(stringResource(Res.string.together_kick)) }, onClick = {
                        menu = false
                        TogetherSession.kick(user.id)
                    })
                }
            }
        }
    }
    Spacer(Modifier.height(2.dp))
}
