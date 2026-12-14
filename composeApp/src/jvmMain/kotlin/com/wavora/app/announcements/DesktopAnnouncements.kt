package com.wavora.app.announcements

import kotlinx.coroutines.flow.first
import com.wavora.domain.manager.DataStoreManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.awt.Color
import java.awt.SystemTray
import java.awt.TrayIcon
import java.awt.image.BufferedImage

/** Revisa al abrir y cada 30 minutos mientras Wavora siga abierta (también en la bandeja). */
suspend fun runDesktopAnnouncements(dataStore: DataStoreManager) =
    withContext(Dispatchers.IO) {
        while (true) {
            AnnouncementCenter.refresh("windows")
            if (SystemTray.isSupported()) {
                val language = dataStore.language.first()
                AnnouncementCenter.claimNew(dataStore).forEach {
                    showBalloon(it.title.forLanguage(language), it.message.forLanguage(language))
                }
            }
            delay(30 * 60 * 1000L)
        }
    }

/** Ícono temporal en la bandeja: es la forma de AWT de mostrar una notificación de Windows. */
private suspend fun showBalloon(
    title: String,
    message: String,
) {
    val image = BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB)
    image.createGraphics().apply {
        color = Color(0x7C4DFF)
        fillOval(0, 0, 16, 16)
        dispose()
    }
    val icon = TrayIcon(image, "Wavora")
    runCatching {
        SystemTray.getSystemTray().add(icon)
        icon.displayMessage(title, message, TrayIcon.MessageType.NONE)
    }
    delay(10_000)
    SystemTray.getSystemTray().remove(icon)
}
