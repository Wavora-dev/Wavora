package com.wavora.app.announcements

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

data class Announcement(
    val id: String,
    // idioma ("es", "en", "pt-BR"...) -> texto. Un texto suelto se guarda con la clave "".
    val title: Map<String, String>,
    val message: Map<String, String>,
    val url: String = "",
    val platforms: List<String> = emptyList(),
    val expires: String = "",
    val maxVersion: String = "",
)

/** Texto en el idioma de la app: exacto, luego el idioma sin país, inglés, español o el primero. */
fun Map<String, String>.forLanguage(code: String): String {
    val wanted = code.lowercase().replace('_', '-')
    val base = wanted.substringBefore('-')
    return this[wanted]
        ?: this[base]
        ?: entries.firstOrNull { it.key.substringBefore('-') == base }?.value
        ?: this["en"]
        ?: this["es"]
        ?: values.firstOrNull().orEmpty()
}

object AnnouncementParser {
    /** Lanza excepción si el archivo entero está mal escrito; un aviso incompleto solo se saltea. */
    fun parse(text: String): List<Announcement> =
        (Json.parseToJsonElement(text.removePrefix("\uFEFF")) as JsonArray).mapNotNull { element ->
            val item = element as? JsonObject ?: return@mapNotNull null

            fun field(name: String) = (item[name] as? JsonPrimitive)?.content?.trim().orEmpty()
            fun texts(name: String): Map<String, String> {
                val value = item[name]
                val all =
                    if (value is JsonObject) {
                        value.entries.associate { (language, text) ->
                            language.lowercase() to (text as? JsonPrimitive)?.content?.trim().orEmpty()
                        }
                    } else {
                        mapOf("" to field(name))
                    }
                return all.filterValues { it.isNotEmpty() }
            }
            Announcement(
                id = field("id"),
                title = texts("title"),
                message = texts("message"),
                url = field("url").takeIf { it.startsWith("https://") }.orEmpty(),
                platforms =
                    (item["platforms"] as? JsonArray)
                        .orEmpty()
                        .mapNotNull { (it as? JsonPrimitive)?.content?.lowercase() },
                expires = field("expires"),
                maxVersion = field("maxVersion"),
            ).takeIf { it.id.isNotEmpty() && ',' !in it.id && it.title.isNotEmpty() }
        }.distinctBy { it.id }

    /** [today] en formato AAAA-MM-DD. */
    fun visible(
        all: List<Announcement>,
        platform: String,
        version: String,
        today: String,
    ): List<Announcement> =
        all.filter {
            (it.platforms.isEmpty() || platform in it.platforms) &&
                (it.expires.isEmpty() || today <= it.expires) &&
                (it.maxVersion.isEmpty() || compareVersions(version, it.maxVersion) <= 0)
        }

    fun compareVersions(
        a: String,
        b: String,
    ): Int {
        fun parts(v: String) = v.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        val x = parts(a)
        val y = parts(b)
        for (i in 0 until maxOf(x.size, y.size)) {
            val diff = x.getOrElse(i) { 0 }.compareTo(y.getOrElse(i) { 0 })
            if (diff != 0) return diff
        }
        return 0
    }
}
