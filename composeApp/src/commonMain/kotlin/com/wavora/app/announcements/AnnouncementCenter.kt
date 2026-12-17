package com.wavora.app.announcements

import com.wavora.app.utils.VersionManager
import com.wavora.domain.manager.DataStoreManager
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/** Avisos que se editan en un archivo JSON del repositorio público (sin servidor propio). */
object AnnouncementCenter {
    private const val URL = "https://raw.githubusercontent.com/Wavora-dev/Wavora/main/notifications.json"
    private const val NOTIFIED = "announcements_notified"
    private const val READ = "announcements_read"
    private const val CLEARED = "announcements_cleared"

    private val mutex = Mutex()
    private val mutableItems = MutableStateFlow<List<Announcement>>(emptyList())
    val items: StateFlow<List<Announcement>> = mutableItems

    /** [platform]: "android", "tv" o "windows". Si falla la red o el archivo, no cambia nada. */
    @OptIn(ExperimentalTime::class)
    suspend fun refresh(platform: String) {
        val client = HttpClient(CIO)
        try {
            runCatching {
                val response = client.get(URL)
                if (response.status.isSuccess()) {
                    mutableItems.value =
                        AnnouncementParser.visible(
                            AnnouncementParser.parse(response.bodyAsText()),
                            platform,
                            VersionManager.getVersionName(),
                            Clock.System.now().toString().take(10),
                        )
                }
            }
        } finally {
            client.close()
        }
    }

    /**
     * Devuelve los avisos que nunca se notificaron y los anota ANTES de mostrarlos,
     * para que cada uno salga una sola vez.
     */
    suspend fun claimNew(dataStore: DataStoreManager): List<Announcement> =
        mutex.withLock {
            val done = ids(dataStore, NOTIFIED)
            val fresh = items.value.filterNot { it.id in done }
            if (fresh.isNotEmpty()) dataStore.putString(NOTIFIED, (done + fresh.map { it.id }).joinToString(","))
            fresh
        }

    suspend fun markRead(dataStore: DataStoreManager) {
        val read = ids(dataStore, READ)
        val all = read + items.value.map { it.id }
        if (all != read) dataStore.putString(READ, all.joinToString(","))
    }

    fun readKey() = READ

    fun clearedKey() = CLEARED

    /** "Limpiar": oculta de la lista los avisos de ahora (y los marca como leídos). */
    suspend fun clearAll(dataStore: DataStoreManager) {
        val cleared = ids(dataStore, CLEARED) + items.value.map { it.id }
        dataStore.putString(CLEARED, cleared.joinToString(","))
        markRead(dataStore)
    }

    private suspend fun ids(
        dataStore: DataStoreManager,
        key: String,
    ): Set<String> = dataStore.getString(key).first().orEmpty().split(',').filter { it.isNotEmpty() }.toSet()
}
