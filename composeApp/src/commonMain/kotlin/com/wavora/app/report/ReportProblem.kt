package com.wavora.app.report

/** Builds the pre-filled GitHub "new issue" link used by the in-app "Report a problem" flow. */
object ReportProblem {
    const val ISSUES_NEW_URL = "https://github.com/Wavora-dev/Wavora/issues/new"

    fun buildBody(
        appVersion: String,
        environment: String,
    ): String =
        listOf(
            "**What happened?**",
            "<!-- Describe the problem and what you expected to happen. -->",
            "",
            "",
            "**Steps to reproduce**",
            "1.",
            "2.",
            "",
            "**Environment**",
            "- Wavora: $appVersion",
            environment,
            "",
            "**Log**",
            "<!-- Attach the log file the app prepared for you: use the paperclip icon, or drag and drop it here. -->",
        ).joinToString("\n")

    fun buildIssueUrl(
        appVersion: String,
        environment: String,
    ): String =
        ISSUES_NEW_URL +
            "?title=" + percentEncode("[Bug] ") +
            "&labels=" + percentEncode("bug") +
            "&body=" + percentEncode(buildBody(appVersion, environment))

    private const val HEX = "0123456789ABCDEF"

    /** RFC 3986 percent-encoding of the UTF-8 bytes; kept dependency-free so it works in commonMain. */
    internal fun percentEncode(value: String): String =
        buildString {
            for (byte in value.encodeToByteArray()) {
                val v = byte.toInt() and 0xFF
                val c = v.toChar()
                if (c in 'A'..'Z' || c in 'a'..'z' || c in '0'..'9' || c == '-' || c == '_' || c == '.' || c == '~') {
                    append(c)
                } else {
                    append('%')
                    append(HEX[v ushr 4])
                    append(HEX[v and 0x0F])
                }
            }
        }
}
