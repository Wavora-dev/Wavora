package com.wavora.scraper.cipher

internal actual fun unicodeEscape(code: Int): String = "\\u%04x".format(code)
