package com.wavora.app.together

/**
 * Mensajes del servidor de "Escuchar juntos" (protocolo metroproto de Metrolist, GPL-3.0),
 * codificados en protobuf a mano para no sumar un plugin ni una librería.
 */
class ProtoWriter {
    private val out = ArrayList<Byte>()

    private fun varint(value: Long) {
        var v = value
        while (v and 0x7FL.inv() != 0L) {
            out.add(((v and 0x7F) or 0x80).toByte())
            v = v ushr 7
        }
        out.add(v.toByte())
    }

    fun bytes(field: Int, value: ByteArray) {
        if (value.isEmpty()) return
        varint((field shl 3 or 2).toLong())
        varint(value.size.toLong())
        value.forEach { out.add(it) }
    }

    fun string(field: Int, value: String) = bytes(field, value.encodeToByteArray())

    fun number(field: Int, value: Long) {
        if (value == 0L) return
        varint((field shl 3).toLong())
        varint(value)
    }

    fun build(): ByteArray = out.toByteArray()
}

fun proto(block: ProtoWriter.() -> Unit): ByteArray = ProtoWriter().apply(block).build()

class ProtoMessage private constructor(private val fields: Map<Int, List<Any>>) {
    fun number(field: Int): Long = fields[field]?.lastOrNull() as? Long ?: 0L

    fun flag(field: Int): Boolean = number(field) != 0L

    fun bytes(field: Int): ByteArray = fields[field]?.lastOrNull() as? ByteArray ?: ByteArray(0)

    fun string(field: Int): String = bytes(field).decodeToString()

    fun message(field: Int): ProtoMessage? = (fields[field]?.lastOrNull() as? ByteArray)?.let { parse(it) }

    fun messages(field: Int): List<ProtoMessage> = fields[field].orEmpty().filterIsInstance<ByteArray>().map { parse(it) }

    companion object {
        fun parse(data: ByteArray): ProtoMessage {
            val fields = HashMap<Int, MutableList<Any>>()
            var i = 0

            fun varint(): Long {
                var shift = 0
                var result = 0L
                while (true) {
                    val b = data[i++].toInt()
                    result = result or ((b and 0x7F).toLong() shl shift)
                    if (b and 0x80 == 0) return result
                    shift += 7
                }
            }
            while (i < data.size) {
                val tag = varint().toInt()
                val value: Any =
                    when (tag and 7) {
                        0 -> varint()
                        2 -> {
                            val size = varint().toInt()
                            data.copyOfRange(i, i + size).also { i += size }
                        }
                        5 -> ByteArray(0).also { i += 4 }
                        1 -> ByteArray(0).also { i += 8 }
                        else -> error("wire type no soportado")
                    }
                fields.getOrPut(tag ushr 3) { mutableListOf() }.add(value)
            }
            return ProtoMessage(fields)
        }
    }
}

data class SharedTrack(
    val id: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val thumbnail: String,
) {
    fun encode(): ByteArray =
        proto {
            string(1, id)
            string(2, title)
            string(3, artist)
            number(5, durationMs)
            string(6, thumbnail)
        }

    companion object {
        fun decode(m: ProtoMessage) = SharedTrack(m.string(1), m.string(2), m.string(3), m.number(5), m.string(6))
    }
}

data class Envelope(val type: String, val payload: ProtoMessage)

object Wire {
    fun encode(type: String, payload: ByteArray = ByteArray(0)): ByteArray =
        proto {
            string(1, type)
            bytes(2, payload)
        }

    /** Devuelve null para envoltorios comprimidos: se anuncia al servidor que no los admitimos. */
    fun decode(data: ByteArray): Envelope? {
        val m = ProtoMessage.parse(data)
        if (m.flag(3)) return null
        return Envelope(m.string(1), ProtoMessage.parse(m.bytes(2)))
    }

    fun capabilities(version: String) =
        encode(
            "client_capabilities",
            proto {
                number(1, 1)
                string(3, version)
            },
        )
}
