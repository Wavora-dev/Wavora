package com.wavora.app.extension

/**
 * Romanización aproximada de letras, sin librerías: coreano (hangul), japonés
 * escrito en kana, ruso/ucraniano (cirílico) y griego. Devuelve null si la
 * línea no tiene nada de eso, o si mezcla kanji/hanzi (no se pueden leer sin
 * diccionario y el resultado quedaría a medias).
 */
object Romanizer {
    private val initials = "g,kk,n,d,tt,r,m,b,pp,s,ss,,j,jj,ch,k,t,p,h".split(',')
    private val vowels = "a,ae,ya,yae,eo,e,yeo,ye,o,wa,wae,oe,yo,u,wo,we,wi,yu,eu,ui,i".split(',')
    private val finals = ",k,k,k,n,n,n,t,l,k,m,l,l,l,p,l,m,p,p,t,t,ng,t,t,k,t,p,t".split(',')

    // Hiragana U+3041..U+3096, en orden.
    private val kana =
        ("a,a,i,i,u,u,e,e,o,o,ka,ga,ki,gi,ku,gu,ke,ge,ko,go,sa,za,shi,ji,su,zu,se,ze,so,zo," +
            "ta,da,chi,ji,,tsu,zu,te,de,to,do,na,ni,nu,ne,no,ha,ba,pa,hi,bi,pi,fu,bu,pu,he,be,pe,ho,bo,po," +
            "ma,mi,mu,me,mo,ya,ya,yu,yu,yo,yo,ra,ri,ru,re,ro,wa,wa,i,e,o,n,vu,ka,ke").split(',')

    private val cyrillic =
        mapOf(
            'а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'д' to "d", 'е' to "e", 'ё' to "yo", 'ж' to "zh",
            'з' to "z", 'и' to "i", 'й' to "y", 'к' to "k", 'л' to "l", 'м' to "m", 'н' to "n", 'о' to "o",
            'п' to "p", 'р' to "r", 'с' to "s", 'т' to "t", 'у' to "u", 'ф' to "f", 'х' to "kh", 'ц' to "ts",
            'ч' to "ch", 'ш' to "sh", 'щ' to "shch", 'ъ' to "", 'ы' to "y", 'ь' to "", 'э' to "e", 'ю' to "yu",
            'я' to "ya", 'є' to "ye", 'і' to "i", 'ї' to "yi", 'ґ' to "g",
        )

    private val greek =
        "αάβγδεέζηήθιίϊΐκλμνξοόπρσςτυύϋΰφχψωώ".toList()
            .zip("a,a,v,g,d,e,e,z,i,i,th,i,i,i,i,k,l,m,n,x,o,o,p,r,s,s,t,y,y,y,y,f,ch,ps,o,o".split(','))
            .toMap()

    fun romanize(line: String): String? {
        if (line.any { it.code in 0x4E00..0x9FFF || it.code in 0x3400..0x4DBF }) return null
        val out = StringBuilder()
        var changed = false
        var doubleNext = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            // Katakana -> hiragana para usar una sola tabla.
            val h = if (c.code in 0x30A1..0x30F6) c.code - 0x60 else c.code
            val lower = c.lowercaseChar()
            val piece: String? =
                when {
                    c.code in 0xAC00..0xD7A3 -> {
                        val s = c.code - 0xAC00
                        initials[s / 588] + vowels[(s % 588) / 28] + finals[s % 28]
                    }
                    h == 0x3063 -> { // っ: duplica la consonante siguiente
                        doubleNext = true
                        ""
                    }
                    c == 'ー' -> out.lastOrNull()?.takeIf { it in "aiueo" }?.toString().orEmpty()
                    h in 0x3041..0x3096 -> {
                        var syllable = kana[h - 0x3041]
                        val next = line.getOrNull(i + 1)?.code?.let { if (it in 0x30A1..0x30F6) it - 0x60 else it }
                        // きゃ, しゅ, ちょ...
                        val small = when (next) { 0x3083 -> "a"; 0x3085 -> "u"; 0x3087 -> "o"; else -> null }
                        if (small != null && syllable.length > 1 && syllable.endsWith("i")) {
                            val base = syllable.dropLast(1)
                            syllable = base + (if (base == "sh" || base == "ch" || base == "j") "" else "y") + small
                            i++
                        }
                        syllable
                    }
                    else -> (cyrillic[lower] ?: greek[lower])?.let { r ->
                        if (c != lower) r.replaceFirstChar { it.uppercaseChar() } else r
                    }
                }
            if (piece == null) {
                out.append(c)
                doubleNext = false
            } else {
                changed = true
                if (doubleNext && piece.isNotEmpty()) {
                    out.append(if (piece.startsWith("ch")) 't' else piece.first())
                    doubleNext = false
                }
                out.append(piece)
            }
            i++
        }
        return out.toString().takeIf { changed }
    }
}
