package com.wavora.app.report

/**
 * Removes anything private from a diagnostic log before the user attaches it to a PUBLIC GitHub issue.
 *
 * This is a best-effort safety net, not a guarantee: the privacy note in the report dialog still asks the
 * user to read the file before posting it.
 */
object LogSanitizer {
    private class Rule(
        val regex: Regex,
        val replacement: (MatchResult) -> String,
    )

    private val rules: List<Rule> =
        listOf(
            // Header-style lines that carry credentials.
            Rule(Regex("""(?i)\b(authorization|proxy-authorization|cookie|set-cookie)\s*[:=]\s*[^\r\n]+""")) {
                "${it.groupValues[1]}: <redacted>"
            },
            Rule(Regex("""(?i)\bbearer\s+[A-Za-z0-9._~+/=-]{8,}""")) { "Bearer <redacted>" },
            // key=value / key: value credentials and identifiers.
            Rule(
                Regex(
                    """(?i)\b(SAPISID|APISID|HSID|SSID|SIDCC|SID|LOGIN_INFO|VISITOR_INFO1_LIVE|__Secure-[A-Z0-9_]+|""" +
                        """po_?token|visitor_?data|client_?secret|access_?token|refresh_?token|id_?token|api_?key|password)""" +
                        """\b\s*[=:]\s*"?[^\s;&",}]+""",
                ),
            ) { "${it.groupValues[1]}=<redacted>" },
            // Signed stream URLs embed the user's IP and short-lived tokens.
            Rule(Regex("""https?://[^\s"'<>]*googlevideo\.com[^\s"'<>]*""")) { "<googlevideo-url-redacted>" },
            Rule(Regex("""(?i)([?&](?:sig|lsig|signature|sp|n|ip|ipbits|expire|key|token|pot|visitor_?data)=)[^&\s"']+""")) {
                "${it.groupValues[1]}<redacted>"
            },
            Rule(Regex("""\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}\b""")) { "<email>" },
            Rule(Regex("""\b(?:\d{1,3}\.){3}\d{1,3}\b""")) { "<ip>" },
            // Home folders reveal the OS user name.
            Rule(Regex("""(?i)([A-Za-z]:\\Users\\)[^\\\s"']+""")) { "${it.groupValues[1]}<user>" },
            Rule(Regex("""(/(?:Users|home)/)[^/\s"']+""")) { "${it.groupValues[1]}<user>" },
        )

    fun sanitize(text: String): String = rules.fold(text) { acc, rule -> rule.regex.replace(acc, rule.replacement) }

    /** [sanitize] plus a one-line header telling the reader what was done to the file. */
    fun sanitizeForSharing(raw: String): String =
        "# Wavora diagnostic log - cookies, tokens, stream links, emails, IPs and user names were removed automatically.\n" +
            sanitize(raw)
}
